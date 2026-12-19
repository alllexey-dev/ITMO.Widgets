import Foundation

/// A push's custom keys (Backend `docs/contracts/notifications.md`): `data`, the JSON envelope `{type, payload}` as a
/// string, `recipient_isu`, the ISU of the account it is for, and on a sport queue push `attempt`, the key of the
/// attempt it is, which the attempt report sends back (nil from an older Backend: nothing is reported).
struct PushMessage {
    let type: String
    let payload: [String: Any]
    let recipientIsu: Int?
    let attempt: String?

    static let friendship = "FRIENDSHIP_EVENT_PAYLOAD"
    static let agentBooked = "SPORT_AGENT_BOOKED_PAYLOAD"
    static let agentRejected = "SPORT_AGENT_REJECTED_PAYLOAD"
    static let deviceConnected = "DEVICE_CONNECTED_PAYLOAD"
    static let moderationNotice = "MODERATION_NOTICE_PAYLOAD"

    /// The category of the push, Android's channel id (`AppNotificationChannels`); the user's switch is stored by it.
    var channel: String? {
        switch type {
        case Self.friendship: "friends"
        case Self.deviceConnected: "connections"
        case Self.moderationNotice: "moderation"
        case Self.agentBooked, Self.agentRejected: "sport"
        default: SportQueue(pushType: type) == nil ? nil : "sport"
        }
    }

    init?(userInfo: [AnyHashable: Any]) {
        guard let text = userInfo["data"] as? String,
              let envelope = (try? JSONSerialization.jsonObject(with: Data(text.utf8))) as? [String: Any],
              let type = envelope["type"] as? String
        else { return nil }
        self.type = type
        payload = envelope["payload"] as? [String: Any] ?? [:]
        switch userInfo["recipient_isu"] {
        case let isu as String: recipientIsu = Int(isu)
        case let isu as NSNumber: recipientIsu = isu.intValue
        default: recipientIsu = nil
        }
        attempt = (userInfo["attempt"] as? String).flatMap { (1...64).contains($0.count) ? $0 : nil }
    }
}

/// The sport queue a push belongs to; its Backend path segment.
enum SportQueue: String {
    case free = "free-sign"
    case auto = "auto-sign"

    init?(pushType: String) {
        switch pushType {
        case "SPORT_FREE_SIGN_LESSONS_PAYLOAD": self = .free
        case "SPORT_AUTO_SIGN_LESSONS_PAYLOAD": self = .auto
        default: return nil
        }
    }
}

/// The part of a pushed `SportLessonDto` the booking needs.
struct PushedLesson: Equatable {
    let id: Int64
    let sectionName: String
    let start: Date
    let end: Date

    /// The id of an entry `init` refuses, when it still has a usable one: its malformed lesson is reported.
    static func rawId(_ value: Any) -> Int64? {
        guard let id = ((value as? [String: Any])?["id"] as? NSNumber)?.int64Value, id > 0 else { return nil }
        return id
    }

    /// Nil for a malformed entry, which costs only itself.
    init?(_ value: Any) {
        guard let entry = value as? [String: Any], let id = (entry["id"] as? NSNumber)?.int64Value,
              let section = entry["sectionName"] as? String,
              let start = (entry["start"] as? String).flatMap(Self.parseOffsetDateTime),
              let end = (entry["end"] as? String).flatMap(Self.parseOffsetDateTime)
        else { return nil }
        self.id = id
        sectionName = section
        self.start = start
        self.end = end
    }

    /// ISO 8601 with an offset where seconds and the fraction are optional: Java writes `2026-10-05T17:00+03:00`
    /// for a lesson on the minute.
    static func parseOffsetDateTime(_ text: String) -> Date? {
        guard let match = offsetDateTime.firstMatch(in: text, range: NSRange(text.startIndex..., in: text)) else {
            return nil
        }
        func group(_ index: Int) -> String? { Range(match.range(at: index), in: text).map { String(text[$0]) } }
        guard let minutes = group(1), let offset = group(4),
              let date = ISO8601DateFormatter().date(from: minutes + (group(2) ?? ":00") + offset)
        else { return nil }
        return date.addingTimeInterval(group(3).flatMap { Double("0" + $0) } ?? 0)
    }

    private static let offsetDateTime = try! NSRegularExpression(
        pattern: #"^(\d{4}-\d{2}-\d{2}T\d{2}:\d{2})(:\d{2})?(\.\d+)?(Z|[+-]\d{2}:\d{2})$"#
    )
}

/// What MyITMO answered to a sign-up: MyItmoApi's `SportSignResult`, golden `sign-outcomes.txt`.
enum SportSignOutcome: String {
    case signedIn = "SIGNED_IN"
    case noCapacity = "NO_CAPACITY"
    case rejected = "REJECTED"
    case retryLater = "RETRY_LATER"

    /// What every MyITMO enrollment refusal starts with; the reasons follow, separated by commas.
    static let refusalPrefix = "\u{43d}\u{435}\u{43b}\u{44c}\u{437}\u{44f} \u{437}\u{430}\u{43f}\u{438}\u{441}\u{430}"
        + "\u{442}\u{44c} \u{441}\u{442}\u{443}\u{434}\u{435}\u{43d}\u{442}\u{430}: "

    /// The capacity reason.
    static let noCapacityReason = "\u{43d}\u{435}\u{442} \u{441}\u{432}\u{43e}\u{431}\u{43e}\u{434}\u{43d}\u{44b}"
        + "\u{445} \u{43c}\u{435}\u{441}\u{442} \u{43d}\u{430} \u{437}\u{430}\u{43d}"
        + "\u{44f}\u{442}\u{438}\u{438}"

    /// The envelope code of an enrollment refusal.
    static let refusalCode = 137

    /// MyItmoApi's rule: MyITMO's refusal decides about the lesson, code 137 on HTTP 400 as the server answers, or an
    /// error envelope on a 2xx whose code is not about the session (401, 403, 404). It is `noCapacity` when "no free
    /// places" is the only reason (a comma after it starts another reason, any other tail is context), else
    /// `rejected`. Another status, an unreadable answer or a success without `result` is retried by Backend later.
    init(status: Int, body: Data) {
        guard (200..<300).contains(status) || status == 400,
              let envelope = (try? JSONSerialization.jsonObject(with: body)) as? [String: Any]
        else { self = .retryLater; return }
        let code = (envelope["error_code"] as? NSNumber)?.intValue ?? 0
        guard status != 400 else {
            self = code == Self.refusalCode ? Self.refusal(envelope) : .retryLater
            return
        }
        guard code != 0 else {
            self = envelope["result"].map { $0 is NSNull ? SportSignOutcome.retryLater : .signedIn } ?? .retryLater
            return
        }
        self = [401, 403, 404].contains(code) ? .retryLater : Self.refusal(envelope)
    }

    private static func refusal(_ envelope: [String: Any]) -> SportSignOutcome {
        let message = envelope["error_message"] as? String ?? ""
        guard let prefix = message.range(of: refusalPrefix) else { return .rejected }
        let reasons = message[prefix.upperBound...].trimmingCharacters(in: .whitespaces)
        guard reasons.hasPrefix(noCapacityReason) else { return .rejected }
        let tail = reasons.dropFirst(noCapacityReason.count).drop { $0 == " " }
        return tail.hasPrefix(",") ? .rejected : .noCapacity
    }
}

/// MyITMO's answer to one sign-up and, without an answer, why (`network`, `timeout`, `auth`, `myitmo_error`): the
/// outcome and reason of the attempt report.
struct SportSignAnswer: Equatable {
    let outcome: SportSignOutcome
    var reason: String? = nil

    /// A transport failure: `timeout` when the request timed out, else `network`.
    static func noAnswer(_ error: Error) -> SportSignAnswer {
        SportSignAnswer(outcome: .retryLater, reason: (error as? URLError)?.code == .timedOut ? "timeout" : "network")
    }

    /// An answer that decides nothing: MyITMO refused the session on HTTP 401 (`auth`), anything else is `myitmo_error`.
    init(status: Int, body: Data) {
        outcome = SportSignOutcome(status: status, body: body)
        if outcome == .retryLater { reason = status == 401 ? "auth" : "myitmo_error" }
    }

    init(outcome: SportSignOutcome, reason: String? = nil) {
        self.outcome = outcome
        self.reason = reason
    }

    /// The attempt report's `outcome`.
    var reported: String {
        switch outcome {
        case .signedIn: "BOOKED"
        case .rejected: "REJECTED"
        case .noCapacity: "FULL"
        case .retryLater: "FAILED"
        }
    }
}

/// One attempt report (Backend's "Attempt reports", `POST /api/sport/attempts/report`), Android's
/// `SportAttemptReportRequest` without the FCM priorities, which iOS does not have.
struct SportAttemptReport: Equatable {
    let attempt: String
    let lessonId: Int64
    let outcome: String
    let reason: String?
    let receivedAt: Date
    let startedAt: Date
    let finishedAt: Date

    /// The JSON body: the instants in UTC with milliseconds, a nil reason left out.
    var body: Data {
        var json: [String: Any] = [
            "attempt": attempt,
            "lessonId": lessonId,
            "outcome": outcome,
            "receivedAt": Self.instant(receivedAt),
            "startedAt": Self.instant(startedAt),
            "finishedAt": Self.instant(finishedAt),
        ]
        if let reason { json["reason"] = reason }
        return (try? JSONSerialization.data(withJSONObject: json, options: [.sortedKeys])) ?? Data()
    }

    private static func instant(_ date: Date) -> String {
        let formatter = ISO8601DateFormatter()
        formatter.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        return formatter.string(from: date)
    }
}

/// A booked or refused lesson: what the notification tells.
struct SportSignNotice: Equatable {
    let lessonId: Int64
    let sectionName: String
    let start: Date
    let booked: Bool
}

/// Whether the personal calendar has a lesson MyITMO refused: it refuses a repeated sign-up like any other, so a
/// lesson already there was booked by another device of the account or by the student. `unread` carries the attempt
/// report's reason (`network`, `timeout`, `auth`, `myitmo_error`).
enum SportCalendarCheck: Equatable {
    case booked
    case absent
    case unread(String)
}

/// The calls of a sport push: MyITMO's sign-up, its calendar and Backend's settle, all with the ITMO.ID access token.
struct SportPushCalls {
    let transport: PushTransport
    let backend: URL?
    let appVersion: String
    /// The `X-Client` value, read per call: the install id is the session's.
    let client: () -> String

    static let myItmo = URL(string: "https://my.itmo.ru")!

    /// POST `/api/sport/sign/schedule/lessons` with `[id]`; a transport failure is `retryLater`.
    func signIn(_ lesson: Int64, token: String) async -> SportSignAnswer {
        var request = URLRequest.push(
            "POST", Self.myItmo.appendingPathComponent("api/sport/sign/schedule/lessons"),
            body: Data("[\(lesson)]".utf8), contentType: "application/json"
        )
        request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        do {
            let answer = try await transport.send(request)
            return SportSignAnswer(status: answer.status, body: answer.body)
        } catch {
            return .noAnswer(error)
        }
    }

    /// GET `/api/sport/personal/calendar` for the lesson's UTC date and its neighbours, which covers its date in
    /// Moscow: whether the calendar has the lesson. Android's `SportSignPushBooker.isInCalendar`.
    func calendarCheck(_ lesson: Int64, start: Date, token: String) async -> SportCalendarCheck {
        let day = 86_400.0
        var components = URLComponents(
            url: Self.myItmo.appendingPathComponent("api/sport/personal/calendar"), resolvingAgainstBaseURL: false
        )!
        components.queryItems = [
            URLQueryItem(name: "date_start", value: Self.date.string(from: start.addingTimeInterval(-day))),
            URLQueryItem(name: "date_end", value: Self.date.string(from: start.addingTimeInterval(day)))
        ]
        var request = URLRequest.push("GET", components.url!)
        request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        do {
            let answer = try await transport.send(request)
            guard (200..<300).contains(answer.status),
                  let envelope = (try? JSONSerialization.jsonObject(with: answer.body)) as? [String: Any],
                  (envelope["error_code"] as? NSNumber)?.intValue ?? 0 == 0,
                  let days = envelope["result"] as? [[String: Any]]
            else { return .unread(answer.status == 401 ? "auth" : "myitmo_error") }
            let booked = days.contains { day in
                (day["lessons"] as? [[String: Any]] ?? []).contains { ($0["id"] as? NSNumber)?.int64Value == lesson }
            }
            return booked ? .booked : .absent
        } catch {
            return .unread(SportSignAnswer.noAnswer(error).reason ?? "network")
        }
    }

    /// `yyyy-MM-dd` in UTC, as MyITMO's date parameters.
    private static let date: DateFormatter = {
        let formatter = DateFormatter()
        formatter.calendar = Calendar(identifier: .gregorian)
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.timeZone = TimeZone(identifier: "UTC")
        formatter.dateFormat = "yyyy-MM-dd"
        return formatter
    }()

    /// POST `/api/sport/attempts/report` on Backend; best effort: whatever the answer or a failure, the report is
    /// done, never retried or kept.
    func report(_ report: SportAttemptReport, token: String) async {
        guard let backend else { return }
        var request = URLRequest.push(
            "POST", backend.appendingPathComponent("api/sport/attempts/report"), body: report.body,
            contentType: "application/json"
        )
        authorize(&request, token: token)
        _ = try? await transport.send(request)
    }

    private func authorize(_ request: inout URLRequest, token: String) {
        request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        request.setValue(appVersion, forHTTPHeaderField: "X-App-Version")
        request.setValue(client(), forHTTPHeaderField: "X-Client")
    }

    /// POST `/api/sport/<queue>/lesson/<id>/<action>` on Backend (`mark-satisfied` or `cancel`); best effort, as
    /// Android's booker: a failure is left to Backend's next attempt.
    func settle(_ queue: SportQueue, lesson: Int64, action: String, token: String) async {
        guard let backend else { return }
        var request = URLRequest.push(
            "POST", backend.appendingPathComponent("api/sport/\(queue.rawValue)/lesson/\(lesson)/\(action)")
        )
        authorize(&request, token: token)
        _ = try? await transport.send(request)
    }
}

/// Android's `SportSignPushBooker` in the notification service: each lesson decoded on its own and skipped
/// when malformed, unnamed, repeated or already ended, then booked on MyITMO. A booking is reported and marked
/// satisfied on Backend, MyITMO's refusal is reported and cancels the queue entry, a full lesson stays queued, any
/// other failure is retried by Backend. A refused lesson that the personal calendar already has is marked satisfied
/// without a notice; when the calendar cannot be read the refusal decides nothing and Backend retries. Bookings,
/// pending queues and widgets refresh when the app runs next.
///
/// With Backend's `attempt` key each lesson also gets its attempt report, as Android's: BOOKED, REJECTED, FULL,
/// FAILED with the reason of a missing answer, SKIPPED for an ended (`lesson_ended`) or malformed (`malformed`) lesson
/// and for a refused one that is booked already (`already_booked`).
/// It goes out with the lesson's settle, concurrently, or alone, best effort inside the extension's time: no token,
/// a failed request or the time limit drop it, nothing is kept for later.
struct SportPushBooker {
    let access: MyItmoAccess
    let calls: SportPushCalls
    let now: () -> Date

    struct Booking: Equatable {
        var notices: [SportSignNotice] = []
        var retryLater = false
    }

    /// The push's attempt key and when it was handed to the extension; without a key nothing is reported.
    struct Attempt {
        let key: String?
        let receivedAt: Date
    }

    /// `decided` hears each notice as soon as MyITMO's answer makes it, before the lesson's Backend calls, so the
    /// time limit can still show it.
    func book(
        _ queue: SportQueue, payload: [String: Any], attempt: Attempt? = nil,
        decided: (SportSignNotice) -> Void = { _ in }
    ) async -> Booking {
        var result = Booking()
        guard let lessons = payload["sportLessons"] as? [Any] else { return result }
        let startedAt = now()
        func report(_ lesson: Int64, _ outcome: String, _ reason: String?) -> SportAttemptReport? {
            guard let attempt, let key = attempt.key else { return nil }
            return SportAttemptReport(
                attempt: key, lessonId: lesson, outcome: outcome, reason: reason,
                receivedAt: attempt.receivedAt, startedAt: startedAt, finishedAt: now()
            )
        }
        func skipped(_ lesson: Int64, _ reason: String) async {
            await send(report(lesson, "SKIPPED", reason), token: nil)
        }
        var seen = Set<Int64>()
        for value in lessons.prefix(100) {
            guard !Task.isCancelled else { break }
            guard let lesson = PushedLesson(value) else {
                if let id = PushedLesson.rawId(value) { await skipped(id, "malformed") }
                continue
            }
            guard lesson.id > 0, seen.insert(lesson.id).inserted else { continue }
            guard lesson.end > now() else {
                await skipped(lesson.id, "lesson_ended")
                continue
            }
            let section = lesson.sectionName.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !section.isEmpty else {
                await skipped(lesson.id, "malformed")
                continue
            }
            // Without a token neither MyITMO nor Backend can be asked: the attempt goes unreported.
            guard let token = try? await access.validAccessToken() else {
                result.retryLater = true
                continue
            }
            func notice(booked: Bool) -> SportSignNotice {
                SportSignNotice(lessonId: lesson.id, sectionName: section, start: lesson.start, booked: booked)
            }
            let answer = await calls.signIn(lesson.id, token: token)
            switch answer.outcome {
            case .signedIn:
                result.notices.append(notice(booked: true))
                decided(notice(booked: true))
                async let settled: Void = calls.settle(queue, lesson: lesson.id, action: "mark-satisfied", token: token)
                await send(report(lesson.id, answer.reported, answer.reason), token: token)
                await settled
            case .rejected:
                // MyITMO refuses a repeated sign-up like any other: what is in the calendar already is no refusal.
                switch await calls.calendarCheck(lesson.id, start: lesson.start, token: token) {
                case .booked:
                    async let settled: Void = calls.settle(
                        queue, lesson: lesson.id, action: "mark-satisfied", token: token
                    )
                    await send(report(lesson.id, "SKIPPED", "already_booked"), token: token)
                    await settled
                case .absent:
                    result.notices.append(notice(booked: false))
                    decided(notice(booked: false))
                    async let settled: Void = calls.settle(queue, lesson: lesson.id, action: "cancel", token: token)
                    await send(report(lesson.id, answer.reported, answer.reason), token: token)
                    await settled
                case let .unread(reason):
                    result.retryLater = true
                    await send(report(lesson.id, "FAILED", reason), token: token)
                }
            case .noCapacity:
                await send(report(lesson.id, answer.reported, answer.reason), token: token)
            case .retryLater:
                result.retryLater = true
                await send(report(lesson.id, answer.reported, answer.reason), token: token)
            }
        }
        return result
    }

    /// Sends `report` with `token`, or with a fresh one when nil; nothing once the time limit cancelled the push.
    private func send(_ report: SportAttemptReport?, token: String?) async {
        guard let report, !Task.isCancelled else { return }
        let bearer: String? = if let token { token } else { try? await access.validAccessToken() }
        guard let bearer else { return }
        await calls.report(report, token: bearer)
    }
}
