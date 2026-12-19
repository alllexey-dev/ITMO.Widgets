@testable import ITMOWidgets
import Shared
import UserNotifications
import XCTest

/// The notification service's push handling on the Kotlin golden fixtures, read by path: Backend's FCM
/// envelopes, MyITMO's sign-up answers and the golden sign-up outcomes and push traces, which Android's
/// `SportSignPushBooker` produces. `simctl push` never runs an extension, so the extension's sources are
/// compiled into the app and driven here. Every ISU, token and lesson is synthetic.
final class NotificationServiceTests: XCTestCase {
    private static let now = ISO8601DateFormatter().date(from: "2026-10-06T00:00:00Z")!
    private static let recipient = 100_001
    private static let placeFree = "Освободилось место на занятии"
    private static let backend = URL(string: "https://backend.test")!

    private let bundle = Bundle(for: NotificationServiceTests.self)
    private var transport: FakeTransport!
    private var tokens: FakeTokenItem!
    private var container: URL!

    override func setUpWithError() throws {
        transport = FakeTransport()
        tokens = FakeTokenItem(Self.tokenValue(access: "synthetic-access", expiresIn: 3600))
        container = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: container, withIntermediateDirectories: true)
    }

    override func tearDownWithError() throws {
        try? FileManager.default.removeItem(at: container)
    }

    // MARK: Golden sign-up outcomes

    func testSignUpOutcomesMatchTheKotlinGolden() async throws {
        let refusal = try fixture("sign-in-error", "json")
        let answers: [String: FakeTransport.Answer] = [
            "signed in": .reply(200, try fixture("lessons", "json")),
            "rejected with reasons (137)": .reply(400, refusal),
            "no capacity": .reply(400, Self.refusal(Self.noCapacity)),
            "no capacity with context": .reply(400, Self.refusal("\(Self.noCapacity) (student 100001, lesson 500001)")),
            "no capacity among other reasons": .reply(
                400, Self.refusal("Выбрано 2 занятия на неделе: 2026-10-05, \(Self.noCapacity)")
            ),
            "refusal on HTTP 200": .reply(200, refusal),
            "session code on HTTP 200": .reply(200, Self.envelope(code: 401)),
            "HTTP 400 with another code": .reply(400, Self.envelope(code: 94)),
            "HTTP 500 envelope": .reply(500, Self.envelope(code: 1)),
            "HTTP 502": .reply(502, Data("<html>Bad Gateway</html>".utf8)),
            "missing result": .reply(200, Data(#"{"error_code":0,"error_message":null,"result":null}"#.utf8)),
            "network": .network
        ]
        let golden = try goldenSections("sign-outcomes")["outcomes"] ?? []
        XCTAssertEqual(golden.count, answers.count, "every golden case is replayed")

        for line in golden {
            let parts = line.components(separatedBy: ": ")
            let answer = try XCTUnwrap(answers[parts[0]], "no Swift case for \(parts[0])")
            transport.answers[Self.signUp] = answer
            let signIn = await calls().signIn(9001, token: "synthetic-access")
            XCTAssertEqual(signIn.outcome.rawValue, parts[1], parts[0])
        }
    }

    func testTheRefusalWordingIsAndroids() {
        XCTAssertEqual(SportSignOutcome.refusalPrefix, "нельзя записать студента: ")
        XCTAssertEqual(SportSignOutcome.noCapacityReason, Self.noCapacity)
    }

    // MARK: Golden pushes

    /// Signed in, rejected (with the calendar empty, holding the lesson and unread), no places and a network failure,
    /// for both queues: the same MyITMO and Backend calls as the golden trace and Android's notice text. The app
    /// refreshes bookings, queues and widgets itself.
    func testPushesReplayTheKotlinGolden() async throws {
        let golden = try goldenSections("push")
        let refusal = FakeTransport.Answer.reply(400, try fixture("sign-in-error", "json"))
        let unanswered = ["network", "rejected, calendar unread"]
        for kind in ["free", "auto"] {
            for (name, answer) in [
                ("signed in", FakeTransport.Answer.reply(200, try fixture("lessons", "json"))),
                ("rejected", refusal),
                ("rejected, booked already", refusal),
                ("rejected, calendar unread", refusal),
                ("no capacity", .reply(400, Self.refusal(Self.noCapacity))),
                ("network", .network)
            ] {
                let trace = try XCTUnwrap(golden["\(kind) \(name)"], "golden case \(kind) \(name)")
                transport = FakeTransport()
                transport.answers[Self.signUp] = answer
                if name == "rejected, booked already" {
                    transport.answers[FakeTransport.calendar] = .reply(200, try fixture("calendar-booked", "json"))
                } else if name == "rejected, calendar unread" {
                    transport.answers[FakeTransport.calendar] = .reply(502, Data("<html>Bad Gateway</html>".utf8))
                }
                let content = try push("SPORT_\(kind.uppercased())_SIGN_LESSONS_PAYLOAD")

                let shown = await handler().handle(content)

                let calls = trace.filter {
                    $0.hasPrefix(Self.signUp) || $0.hasPrefix(FakeTransport.calendar)
                        || $0.hasPrefix("backend POST /api/sport/\(kind)-sign/")
                }
                XCTAssertEqual(transport.requests.filter { $0 != Self.attemptReport }, calls, "\(kind) \(name)")
                let reports = try trace.filter { $0.hasPrefix("report ") }.map {
                    try XCTUnwrap(JSONSerialization.jsonObject(with: Data($0.dropFirst(7).utf8)) as? [String: Any])
                }
                XCTAssertEqual(transport.reports.map(Self.comparable), reports.map(Self.comparable), "\(kind) \(name)")
                let notices = trace.filter { $0.hasPrefix("success [") || $0.hasPrefix("failure [") }
                if let first = notices.first {
                    let text = first[first.index(after: first.firstIndex(of: "[")!)..<first.firstIndex(of: "]")!]
                    let title = first.hasPrefix("success") ? "Вы записаны на спорт" : "Не удалось записать на спорт"
                    XCTAssertEqual(shown.title, title, "\(kind) \(name)")
                    XCTAssertEqual(shown.body, String(text), "\(kind) \(name)")
                    XCTAssertEqual(shown.userInfo["data"] as? String, content.userInfo["data"] as? String)
                } else if unanswered.contains(name) {
                    XCTAssertEqual(shown.title, Self.placeFree, "Backend's alert when MyITMO never answered")
                } else {
                    XCTAssertTrue(
                        shown.title.isEmpty && shown.body.isEmpty,
                        "a full lesson and one booked already show nothing, as Android"
                    )
                }
            }
        }
    }

    /// A booking and a refusal are left for the bell; a full lesson and a refused one that is booked already leave
    /// nothing.
    func testEveryBookingAndRefusalIsLeftForTheBell() async throws {
        let refusal = FakeTransport.Answer.reply(400, try fixture("sign-in-error", "json"))
        let booked = FakeTransport.Answer.reply(200, try fixture("calendar-booked", "json"))
        for (answer, calendar, expected) in [
            (FakeTransport.Answer.reply(200, try fixture("lessons", "json")), nil, [true]),
            (refusal, nil, [false]),
            (refusal, booked, []),
            (.reply(400, Self.refusal(Self.noCapacity)), nil, []),
        ] as [(FakeTransport.Answer, FakeTransport.Answer?, [Bool])] {
            transport = FakeTransport()
            transport.answers[Self.signUp] = answer
            if let calendar { transport.answers[FakeTransport.calendar] = calendar }
            var recorded: [ITMOWidgets.SportSignNotice] = []
            var handler = handler()
            handler.record = { recorded.append($0) }

            _ = await handler.handle(try push("SPORT_FREE_SIGN_LESSONS_PAYLOAD"))

            XCTAssertEqual(recorded.map(\.booked), expected)
        }
    }

    /// ADR 0034: Backend's settle names the client in `X-Client` next to `X-App-Version`; MyITMO gets neither.
    func testBackendCallsCarryTheClientHeader() async throws {
        transport.answers[Self.signUp] = .reply(200, try fixture("lessons", "json"))

        _ = await handler().handle(try push("SPORT_FREE_SIGN_LESSONS_PAYLOAD"))

        XCTAssertFalse(transport.clients.isEmpty)
        // The settle and the attempt report.
        XCTAssertEqual(transport.clients.filter { $0.service == "backend" }.map { $0.value }, [Self.client, Self.client])
        XCTAssertTrue(transport.clients.filter { $0.service != "backend" }.allSatisfy { $0.value == nil })
    }

    /// `ClientHeader.format` of the shared client: order, sanitizing, omission and the 512 cap.
    func testTheClientHeaderIsFormattedAsKotlinFormatsIt() {
        let install = "0b6c3c2e-5f1a-4d8e-9a7b-2c4d6e8f0a1b"
        XCTAssertEqual(
            PushHandler.formatClientHeader([
                ("kind", "ios"), ("version", "2.3.0 \u{3b2};"), ("build", ""), ("channel", "testflight"),
                ("source", nil), ("commit", String(repeating: "a", count: 100)), ("os", "26"), ("install", install),
            ]),
            "kind=ios; version=2.3.0; channel=testflight; commit=\(String(repeating: "a", count: 64)); os=26; "
                + "install=\(install)"
        )

        let long = String(repeating: "x", count: 64)
        var pairs: [(String, String?)] = [("kind", "ios"), ("version", "2.3.0")]
        pairs += (1...6).map { index -> (String, String?) in ("k\(index)", long) }
        // 437 characters so far; this pair would make 515, the install id after it still fits (483).
        pairs += [("overflowing", long), ("install", install)]
        let header = PushHandler.formatClientHeader(pairs)
        XCTAssertLessThanOrEqual(header.utf8.count, 512)
        XCTAssertFalse(header.contains("overflowing"))
        XCTAssertTrue(header.hasSuffix("; k6=\(long); install=\(install)"))

        let live = PushHandler.clientHeader(.main, installId: install)
        XCTAssertTrue(live.hasPrefix("kind=ios; version="), live)
        XCTAssertTrue(live.hasSuffix("; install=\(install)"), live)
    }

    /// The file the app's `AppGroupSportResultInbox` reads: the shared `SportResult`, moved in place whole.
    func testTheInboxLeavesTheSharedSportResult() throws {
        let container = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: container) }
        let notice = SportSignNotice(lessonId: 42, sectionName: "Волейбол", start: Date(timeIntervalSince1970: 2), booked: true)

        SportResultInbox(container: container).record(notice, at: Date(timeIntervalSince1970: 1))

        let directory = container.appendingPathComponent("sport-results")
        XCTAssertEqual(try FileManager.default.contentsOfDirectory(atPath: directory.path), ["42-1000.json"])
        let data = try Data(contentsOf: directory.appendingPathComponent("42-1000.json"))
        let result = try XCTUnwrap(JSONSerialization.jsonObject(with: data) as? [String: Any])
        XCTAssertEqual(result["lessonId"] as? Int, 42)
        XCTAssertEqual(result["sectionName"] as? String, "Волейбол")
        XCTAssertEqual(result["start"] as? Int, 2000)
        XCTAssertEqual(result["at"] as? Int, 1000)
        XCTAssertEqual(result["booked"] as? Bool, true)
    }

    // MARK: Gates

    func testAFriendshipPushPassesThrough() async throws {
        let content = try push("FRIENDSHIP_EVENT_PAYLOAD")
        let shown = await handler().handle(content)
        XCTAssertTrue(shown === content)
        XCTAssertTrue(transport.requests.isEmpty)
    }

    func testAWomansAcceptanceTakesTheFeminineForm() async throws {
        let accepted = try friendship(event: "REQUEST_ACCEPTED", gender: "female")
        let shown = await handler().handle(accepted)
        XCTAssertEqual(shown.body, "Друг Первый приняла вашу заявку")
        XCTAssertEqual(shown.title, accepted.title)
        XCTAssertEqual(shown.threadIdentifier, accepted.threadIdentifier)
        XCTAssertTrue(transport.requests.isEmpty)
    }

    func testAMansAcceptanceAndAnUnknownGenderKeepBackendsAlert() async throws {
        for gender in ["male", "other", nil] {
            let accepted = try friendship(event: "REQUEST_ACCEPTED", gender: gender)
            let shown = await handler().handle(accepted)
            XCTAssertTrue(shown === accepted, gender ?? "no gender")
        }
    }

    func testANewConnectionPassesThroughWithBackendsLocKeys() async throws {
        let content = try push("DEVICE_CONNECTED_PAYLOAD")
        let shown = await handler().handle(content)
        XCTAssertTrue(shown === content)
        XCTAssertEqual(
            Bundle.main.localizedString(forKey: "notification_device_connected_title", value: nil, table: nil),
            "Подключено новое устройство"
        )
        XCTAssertTrue(transport.requests.isEmpty)
    }

    func testAnAgentsBookingNamesTheAgentAndBooksNothing() async throws {
        let shown = await handler().handle(try push("SPORT_AGENT_BOOKED_PAYLOAD"))
        XCTAssertEqual(shown.title, "Вы записаны на спорт")
        XCTAssertEqual(shown.body, "Плавание, 7 окт., 10:00 — записал «nas»")
        XCTAssertEqual(shown.threadIdentifier, "sport")
        XCTAssertTrue(transport.requests.isEmpty)
    }

    func testAnAgentRejectionIsOnlyOneAlertNotAnotherBookingOrReport() async throws {
        let content = UNMutableNotificationContent()
        content.userInfo = [
            "recipient_isu": "100001", "attempt": "sport-free:42:1",
            "data": """
            {"type":"SPORT_AGENT_REJECTED_PAYLOAD","payload":{"sportLessons":[
                {"id":42,"sectionName":"Плавание","start":"2026-10-07T10:00+03:00","end":"2026-10-07T11:30+03:00"}
            ]}}
            """
        ]
        let shown = await handler().handle(content)
        XCTAssertEqual(shown.title, "Не удалось записать на спорт")
        XCTAssertEqual(shown.body, "Плавание, 7 окт., 10:00")
        var muted = Self.signedIn
        muted.disabledPushes = ["sport"]
        let expired = handler(now: Self.now.addingTimeInterval(48 * 3600))
        let off = SessionFile(isu: Self.recipient, demo: false, alertsAllowed: true, servicesEnabled: false)
        for ignored in [handler(session: muted, honorsDisabledPushes: true), handler(session: off), expired] {
            let result = await ignored.handle(content)
            XCTAssertTrue(result === PushHandler.dropped)
        }
        XCTAssertTrue(transport.requests.isEmpty)
    }

    func testAPushForAnotherAccountIsDropped() async throws {
        let other = SessionFile(isu: 100_002, demo: false, alertsAllowed: true, servicesEnabled: true)
        let shown = await handler(session: other)
            .handle(try push("SPORT_FREE_SIGN_LESSONS_PAYLOAD"))
        XCTAssertTrue(shown.title.isEmpty && shown.body.isEmpty)
        XCTAssertTrue(transport.requests.isEmpty)
    }

    func testTheDemoAndASignedOutDeviceDropEveryPush() async throws {
        let demo = SessionFile(isu: Self.recipient, demo: true, alertsAllowed: true, servicesEnabled: true)
        for session in [demo, nil] {
            for name in ["SPORT_AUTO_SIGN_LESSONS_PAYLOAD", "FRIENDSHIP_EVENT_PAYLOAD"] {
                let shown = await handler(session: session).handle(try push(name))
                XCTAssertTrue(shown.title.isEmpty && shown.body.isEmpty, name)
            }
        }
        XCTAssertTrue(transport.requests.isEmpty, "nothing reaches MyITMO or Backend")
    }

    func testWithoutTheServicesOptInNothingIsBooked() async throws {
        let session = SessionFile(isu: Self.recipient, demo: false, alertsAllowed: true, servicesEnabled: false)
        let shown = await handler(session: session).handle(try push("SPORT_FREE_SIGN_LESSONS_PAYLOAD"))
        XCTAssertTrue(shown.title.isEmpty && shown.body.isEmpty)
        XCTAssertTrue(transport.requests.isEmpty)
    }

    /// With the filtering entitlement, a type turned off in the app shows nothing; a sport push still books and
    /// leaves its result for the bell.
    func testATypeTurnedOffInTheAppIsDroppedButSportStillBooks() async throws {
        var session = Self.signedIn
        session.disabledPushes = ["sport", "friends", "connections", "moderation"]
        for name in ["FRIENDSHIP_EVENT_PAYLOAD", "DEVICE_CONNECTED_PAYLOAD", "SPORT_AGENT_BOOKED_PAYLOAD", "MODERATION_NOTICE_PAYLOAD"] {
            let shown = await handler(session: session, honorsDisabledPushes: true).handle(try push(name))
            XCTAssertTrue(shown.title.isEmpty && shown.body.isEmpty, name)
        }
        transport.answers[Self.signUp] = .reply(200, try fixture("lessons", "json"))
        var recorded: [ITMOWidgets.SportSignNotice] = []
        var sport = handler(session: session, honorsDisabledPushes: true)
        sport.record = { recorded.append($0) }

        let shown = await sport.handle(try push("SPORT_FREE_SIGN_LESSONS_PAYLOAD"))

        XCTAssertTrue(shown.title.isEmpty && shown.body.isEmpty)
        XCTAssertEqual(recorded.map(\.booked), [true])
    }

    /// A moderation notice is shown as Backend wrote it (`notification_moderation_*`); the switch `Модерация` gates it.
    func testAModerationNoticeIsShownAsBackendWroteIt() async throws {
        let notice = try push("MODERATION_NOTICE_PAYLOAD")
        let shown = await handler().handle(notice)
        XCTAssertTrue(shown === notice)
        XCTAssertEqual(PushMessage(userInfo: notice.userInfo)?.channel, "moderation")
    }

    /// Without the filtering entitlement the switches are hidden, so a type stored as off is shown as any other.
    func testATypeStoredAsOffIsShownWithoutTheFilteringEntitlement() async throws {
        var session = Self.signedIn
        session.disabledPushes = ["sport", "friends", "connections"]
        let friendship = try push("FRIENDSHIP_EVENT_PAYLOAD")
        let shownFriendship = await handler(session: session).handle(friendship)
        XCTAssertTrue(shownFriendship === friendship)
        transport.answers[Self.signUp] = .reply(200, try fixture("lessons", "json"))

        let sport = await handler(session: session).handle(try push("SPORT_FREE_SIGN_LESSONS_PAYLOAD"))

        XCTAssertEqual(sport.title, "Вы записаны на спорт")
    }

    func testAnEndedLessonIsNotBookedButReportedSkipped() async throws {
        let later = Self.now.addingTimeInterval(7 * 86_400)
        tokens.value = MyItmoTokens(
            accessToken: "synthetic-access", accessExpiresAt: later.addingTimeInterval(3600),
            refreshToken: "synthetic-refresh", refreshExpiresAt: later.addingTimeInterval(86_400), idToken: "synthetic-id"
        ).serialized
        let shown = await handler(now: later).handle(try push("SPORT_AUTO_SIGN_LESSONS_PAYLOAD"))
        XCTAssertTrue(shown.title.isEmpty && shown.body.isEmpty)
        XCTAssertEqual(transport.requests, [Self.attemptReport, Self.attemptReport], "no MyITMO call, one report per lesson")
        XCTAssertEqual(transport.reports.map { $0["lessonId"] as? Int }, [9001, 9002])
        XCTAssertTrue(transport.reports.allSatisfy { $0["outcome"] as? String == "SKIPPED" })
        XCTAssertTrue(transport.reports.allSatisfy { $0["reason"] as? String == "lesson_ended" })
    }

    // MARK: Attempt reports

    /// Each missing answer is FAILED with what tells it apart: no connection, a timeout, a refused session, any other.
    func testAFailedSignUpIsReportedWithItsReason() async throws {
        for (answer, reason) in [
            (FakeTransport.Answer.network, "network"),
            (.timeout, "timeout"),
            (.reply(401, Data()), "auth"),
            (.reply(502, Data("<html>Bad Gateway</html>".utf8)), "myitmo_error"),
            (.reply(200, Data(#"{"error_code":0,"error_message":null,"result":null}"#.utf8)), "myitmo_error"),
        ] {
            transport = FakeTransport()
            transport.answers[Self.signUp] = answer

            _ = await handler().handle(try push("SPORT_FREE_SIGN_LESSONS_PAYLOAD"))

            XCTAssertEqual(transport.reports.map { $0["outcome"] as? String }, ["FAILED"], reason)
            XCTAssertEqual(transport.reports.map { $0["reason"] as? String }, [reason], reason)
        }
    }

    /// `receivedAt` is when the extension got the push; iOS has no FCM priority, so neither field is sent.
    func testAReportCarriesTheReceiveTimeAndNoPriority() async throws {
        transport.answers[Self.signUp] = .reply(200, try fixture("lessons", "json"))
        let received = Self.now.addingTimeInterval(-2.5)

        _ = await handler().handle(try push("SPORT_FREE_SIGN_LESSONS_PAYLOAD"), receivedAt: received)

        let report = try XCTUnwrap(transport.reports.first)
        XCTAssertEqual(report["receivedAt"] as? String, "2026-10-05T23:59:57.500Z")
        XCTAssertEqual(report["startedAt"] as? String, "2026-10-06T00:00:00.000Z")
        XCTAssertNil(report["priority"])
        XCTAssertNil(report["originalPriority"])
        XCTAssertNil(report["reason"])
    }

    /// A push from an older Backend has no attempt key: it books as before and reports nothing.
    func testAPushWithoutAnAttemptKeyReportsNothing() async throws {
        transport.answers[Self.signUp] = .reply(200, try fixture("lessons", "json"))
        let content = try push("SPORT_FREE_SIGN_LESSONS_PAYLOAD")
        content.userInfo["attempt"] = nil

        let shown = await handler().handle(content)

        XCTAssertEqual(shown.title, "Вы записаны на спорт")
        XCTAssertFalse(transport.requests.contains(Self.attemptReport))
    }

    // MARK: Session

    func testAnExpiredTokenIsRefreshedUnderTheLockAndStored() async throws {
        tokens.value = Self.tokenValue(access: "expired-access", expiresIn: -60)
        transport.answers[Self.tokenRefresh] = .reply(200, Data("""
            {"access_token":"fresh-access","expires_in":300,"refresh_token":"fresh-refresh",\
            "refresh_expires_in":1800,"id_token":"fresh-id","session_state":"synthetic"}
            """.utf8))

        let token = try await access().validAccessToken()

        XCTAssertEqual(token, "fresh-access")
        XCTAssertEqual(transport.requests, [Self.tokenRefresh])
        let form = try XCTUnwrap(transport.bodies.first)
        let fields = [
            "refresh_token=synthetic-refresh", "scopes=openid%20profile", "client_id=student-personal-cabinet",
            "grant_type=refresh_token"
        ]
        for field in fields {
            XCTAssertTrue(form.components(separatedBy: "&").contains(field), field)
        }
        let stored = try XCTUnwrap(tokens.value.flatMap(MyItmoTokens.init(serialized:)))
        XCTAssertEqual(stored.refreshToken, "fresh-refresh")
        XCTAssertEqual(stored.accessExpiresAt, Self.now.addingTimeInterval(300))
        XCTAssertTrue(FileManager.default.fileExists(atPath: lockFile.path))

        _ = try await access().validAccessToken()
        XCTAssertEqual(transport.requests.count, 1, "the stored token is valid now")
    }

    /// The app holds the lock and refreshes; the extension waits, re-reads and uses the app's token.
    func testARefreshTheAppFinishedWhileWaitingIsReused() async throws {
        tokens.value = Self.tokenValue(access: "expired-access", expiresIn: -60)
        let appHolds = expectation(description: "the app holds the lock")
        let app = Task { [self] in
            try await FileLock(file: lockFile).withLock {
                appHolds.fulfill()
                try await Task.sleep(nanoseconds: 300_000_000)
                tokens.value = Self.tokenValue(access: "app-access", expiresIn: 3600)
            }
        }
        await fulfillment(of: [appHolds], timeout: 5)

        let token = try await access().validAccessToken()

        try await app.value
        XCTAssertEqual(token, "app-access")
        XCTAssertTrue(transport.requests.isEmpty, "no second refresh")
    }

    func testAFailedRefreshKeepsBackendsAlertAndTheSession() async throws {
        let expired = Self.tokenValue(access: "expired-access", expiresIn: -60)
        tokens.value = expired
        transport.answers[Self.tokenRefresh] = .reply(400, Data(#"{"error":"invalid_grant"}"#.utf8))

        let content = try push("SPORT_FREE_SIGN_LESSONS_PAYLOAD")
        let shown = await handler().handle(content)

        XCTAssertEqual(shown.title, Self.placeFree)
        XCTAssertEqual(tokens.value, expired, "only the app signs out")
        XCTAssertFalse(transport.requests.contains { $0.hasPrefix("my ") })
    }

    func testTheSessionValueIsKotlinsFiveLines() throws {
        // `KeychainTokenStorage`: base64url without padding, `~` for none, expiries in epoch milliseconds.
        let value = "YWNjZXNz\n1790000000000\ncmVmcmVzaA\n1790000600000\naWQ"
        let tokens = try XCTUnwrap(MyItmoTokens(serialized: value))
        XCTAssertEqual(tokens.accessToken, "access")
        XCTAssertEqual(tokens.refreshToken, "refresh")
        XCTAssertEqual(tokens.idToken, "id")
        XCTAssertEqual(tokens.accessExpiresAt, Date(timeIntervalSince1970: 1_790_000_000))
        XCTAssertEqual(tokens.serialized, value)

        XCTAssertNil(MyItmoTokens(serialized: "~\n0\ncmVmcmVzaA\n1790000600000\n~"), "refresh token only")
        XCTAssertNil(MyItmoTokens(serialized: "YWNjZXNz\n1790000000000"))
    }

    /// The Kotlin `KeychainSecureStore` and the extension's reader share one item in the same access group.
    func testTheKeychainItemIsTheKotlinStoresItem() throws {
        let store = IosSecureStore.shared.keychain()
        let name = "notification-service-tests-item"
        let item = KeychainTokenItem(account: name)
        defer { store.delete(name: name) }

        store.write(name: name, value: "synthetic-value")
        XCTAssertEqual(try item.read(), "synthetic-value")

        try item.write("synthetic-rotated")
        XCTAssertEqual(store.read(name: name), "synthetic-rotated")
    }

    // MARK: Interruption level

    /// What the user gets of an attempt: a booking or MyITMO's refusal alerts (`active`, the default sound)
    /// whatever level Backend sent; an attempt that decided nothing keeps Backend's level, so a passive one stays a
    /// quiet card without a sound and a time-sensitive one from today's Backend stays loud; a full lesson, one booked
    /// already and an ended one are dropped, which iOS shows as Backend sent it until the filtering entitlement.
    func testOnlyABookingOrARefusalRaisesTheLevel() async throws {
        enum Shown { case raised, backends, dropped }
        let refusal = FakeTransport.Answer.reply(400, try fixture("sign-in-error", "json"))
        let later = Self.now.addingTimeInterval(7 * 86_400)
        let cases: [(String, Shown, (NotificationServiceTests) throws -> Void)] = [
            ("booked", .raised, { $0.transport.answers[Self.signUp] = .reply(200, try $0.fixture("lessons", "json")) }),
            ("rejected", .raised, { $0.transport.answers[Self.signUp] = refusal }),
            ("rejected, booked already", .dropped, {
                $0.transport.answers[Self.signUp] = refusal
                $0.transport.answers[FakeTransport.calendar] = .reply(200, try $0.fixture("calendar-booked", "json"))
            }),
            ("rejected, calendar unread", .backends, {
                $0.transport.answers[Self.signUp] = refusal
                $0.transport.answers[FakeTransport.calendar] = .reply(502, Data("<html>Bad Gateway</html>".utf8))
            }),
            ("full", .dropped, { $0.transport.answers[Self.signUp] = .reply(400, Self.refusal(Self.noCapacity)) }),
            ("network", .backends, { $0.transport.answers[Self.signUp] = .network }),
            ("timeout", .backends, { $0.transport.answers[Self.signUp] = .timeout }),
            ("auth", .backends, { $0.transport.answers[Self.signUp] = .reply(401, Data()) }),
            ("myitmo_error", .backends, {
                $0.transport.answers[Self.signUp] = .reply(502, Data("<html>Bad Gateway</html>".utf8))
            }),
            ("no token", .backends, {
                $0.tokens.value = Self.tokenValue(access: "expired-access", expiresIn: -60)
                $0.transport.answers[Self.tokenRefresh] = .reply(400, Data(#"{"error":"invalid_grant"}"#.utf8))
            }),
            ("lesson ended", .dropped, {
                $0.tokens.value = MyItmoTokens(
                    accessToken: "synthetic-access", accessExpiresAt: later.addingTimeInterval(3600),
                    refreshToken: "synthetic-refresh", refreshExpiresAt: later.addingTimeInterval(86_400),
                    idToken: "synthetic-id"
                ).serialized
            }),
        ]
        for (name, expected, setUp) in cases {
            for level in [UNNotificationInterruptionLevel.passive, .timeSensitive] {
                let label = "\(name), \(level == .passive ? "passive" : "time-sensitive")"
                transport = FakeTransport()
                tokens = FakeTokenItem(Self.tokenValue(access: "synthetic-access", expiresIn: 3600))
                try setUp(self)
                let content = try push("SPORT_FREE_SIGN_LESSONS_PAYLOAD", level: level, sound: .default)

                let shown = await handler(now: name == "lesson ended" ? later : Self.now).handle(content)

                switch expected {
                case .raised:
                    XCTAssertEqual(shown.interruptionLevel, .active, label)
                    XCTAssertEqual(shown.sound, .default, label)
                    XCTAssertEqual(shown.threadIdentifier, content.threadIdentifier, label)
                case .backends:
                    XCTAssertEqual(shown.title, Self.placeFree, label)
                    XCTAssertEqual(shown.interruptionLevel, level, label)
                    XCTAssertEqual(shown.sound, level == .passive ? nil : UNNotificationSound.default, label)
                case .dropped:
                    XCTAssertTrue(shown.title.isEmpty && shown.body.isEmpty, label)
                }
            }
        }
    }

    /// The agent's booking and the other types are not attempts: Backend's level stays as sent.
    func testOtherPushesKeepBackendsLevel() async throws {
        for name in ["SPORT_AGENT_BOOKED_PAYLOAD", "FRIENDSHIP_EVENT_PAYLOAD", "DEVICE_CONNECTED_PAYLOAD"] {
            let shown = await handler().handle(try push(name, level: .passive, sound: nil))
            XCTAssertEqual(shown.interruptionLevel, .passive, name)
            XCTAssertNil(shown.sound, name)
        }
    }

    // MARK: Time limit

    /// Before MyITMO answers, the time limit delivers Backend's alert at Backend's level: the outcome is unknown and
    /// Backend's next attempt retries.
    func testTheTimeLimitDeliversBackendsAlertOnce() async throws {
        for level in [UNNotificationInterruptionLevel.passive, .timeSensitive] {
            transport = FakeTransport()
            transport.answers[Self.signUp] = .hang
            let content = try push("SPORT_FREE_SIGN_LESSONS_PAYLOAD", level: level, sound: nil)

            let shown = try await deliveredAtTheTimeLimit(content) { !$0.isEmpty }

            XCTAssertEqual(shown.count, 1, "one delivery, whichever comes first")
            XCTAssertEqual(shown.first?.title, Self.placeFree)
            XCTAssertEqual(shown.first?.interruptionLevel, level)
        }
    }

    /// A booking MyITMO confirmed is what the time limit delivers, raised, though Backend's settle and the report
    /// still hang: a passive attempt that booked never stays quiet.
    func testTheTimeLimitAfterABookingDeliversTheBooking() async throws {
        let settle = "backend POST /api/sport/free-sign/lesson/9001/mark-satisfied"
        transport.answers[Self.signUp] = .reply(200, try fixture("lessons", "json"))
        transport.answers[settle] = .hang
        transport.answers[Self.attemptReport] = .hang
        let content = try push("SPORT_FREE_SIGN_LESSONS_PAYLOAD", level: .passive, sound: nil)

        let shown = try await deliveredAtTheTimeLimit(content) { $0.contains(settle) }

        XCTAssertEqual(shown.count, 1)
        XCTAssertEqual(shown.first?.title, "Вы записаны на спорт")
        XCTAssertEqual(shown.first?.interruptionLevel, .active)
        XCTAssertEqual(shown.first?.sound, .default)
    }

    /// Runs the extension on `content` and ends its time once `reached` holds for the requests sent.
    private func deliveredAtTheTimeLimit(
        _ content: UNNotificationContent, reached: ([String]) -> Bool
    ) async throws -> [UNNotificationContent] {
        let service = NotificationService()
        service.makeHandler = { [self] in handler() }
        let delivered = expectation(description: "delivered")
        var shown: [UNNotificationContent] = []

        service.didReceive(UNNotificationRequest(identifier: "synthetic", content: content, trigger: nil)) {
            shown.append($0)
            delivered.fulfill()
        }
        for _ in 0..<200 where !reached(transport.requests) {
            try await Task.sleep(nanoseconds: 10_000_000)
        }
        service.serviceExtensionTimeWillExpire()
        await fulfillment(of: [delivered], timeout: 5)
        try await Task.sleep(nanoseconds: 300_000_000)
        return shown
    }

    // MARK: Fixtures

    private static let signUp = "my POST /api/sport/sign/schedule/lessons"
    fileprivate static let attemptReport = "backend POST /api/sport/attempts/report"

    /// A report with its instants as dates: Kotlin writes `...:00Z`, the extension `...:00.000Z`.
    private static func comparable(_ report: [String: Any]) -> [String: String] {
        let instant = ISO8601DateFormatter()
        let fractional = ISO8601DateFormatter()
        fractional.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        return report.mapValues { value in
            if let text = value as? String, let date = fractional.date(from: text) ?? instant.date(from: text) {
                return String(date.timeIntervalSince1970)
            }
            return "\(value)"
        }
    }
    private static let tokenRefresh = "itmoid POST /auth/realms/itmo/protocol/openid-connect/token"

    private static let signedIn = SessionFile(isu: recipient, demo: false, alertsAllowed: true, servicesEnabled: true)
    private static let client = "kind=ios; version=2.3.0; build=1; channel=dev; os=26"

    private var lockFile: URL { container.appendingPathComponent("locks/myitmo-refresh.lock") }

    private static let noCapacity = "нет свободных мест на занятии"

    /// MyITMO's enrollment refusal: code 137 with the reasons after the prefix, on HTTP 400 on the live server.
    private static func refusal(_ reasons: String) -> Data {
        Data(#"{"error_code":137,"error_message":"нельзя записать студента: \#(reasons)","result":null}"#.utf8)
    }

    private static func envelope(code: Int) -> Data {
        Data(#"{"error_code":\#(code),"error_message":"synthetic","result":null}"#.utf8)
    }

    private static func tokenValue(access: String, expiresIn: TimeInterval) -> String {
        MyItmoTokens(
            accessToken: access, accessExpiresAt: now.addingTimeInterval(expiresIn),
            refreshToken: "synthetic-refresh", refreshExpiresAt: now.addingTimeInterval(86_400),
            idToken: "synthetic-id"
        ).serialized
    }

    private func access(now: Date = NotificationServiceTests.now) -> MyItmoAccess {
        MyItmoAccess(item: tokens, lock: FileLock(file: lockFile), transport: transport, now: { now })
    }

    private func calls() -> SportPushCalls {
        SportPushCalls(
            transport: transport, backend: Self.backend, appVersion: "2.3.0 (1); ios; dev",
            client: { Self.client }
        )
    }

    private func handler(
        session: SessionFile? = NotificationServiceTests.signedIn,
        now: Date = NotificationServiceTests.now,
        honorsDisabledPushes: Bool = false
    ) -> PushHandler {
        PushHandler(
            session: { session },
            booker: SportPushBooker(access: access(now: now), calls: calls(), now: { now }),
            honorsDisabledPushes: honorsDisabledPushes
        )
    }

    /// Backend's alert for the envelope in `contract/fcm/<name>.json`: `data` as the JSON string FCM passes, at
    /// `level` with `sound` (`interruption-level` and `sound` of the `aps` dictionary).
    private func push(
        _ name: String, level: UNNotificationInterruptionLevel = .active, sound: UNNotificationSound? = nil
    ) throws -> UNMutableNotificationContent {
        let url = try XCTUnwrap(bundle.url(forResource: name, withExtension: "json", subdirectory: "fcm"))
        let fixture = try XCTUnwrap(JSONSerialization.jsonObject(with: Data(contentsOf: url)) as? [String: Any])
        let data = try JSONSerialization.data(withJSONObject: try XCTUnwrap(fixture["data"]))
        let content = UNMutableNotificationContent()
        content.title = Self.placeFree
        content.body = "Плавание, 07.10 10:00"
        content.threadIdentifier = "sport"
        content.interruptionLevel = level
        content.sound = sound
        content.userInfo = [
            "data": String(decoding: data, as: UTF8.self),
            "recipient_isu": fixture["recipient_isu"] ?? ""
        ]
        if let attempt = fixture["attempt"] { content.userInfo["attempt"] = attempt }
        return content
    }

    /// The friendship fixture with another [event] and the actor's [gender]; nil leaves the gender out.
    private func friendship(event: String, gender: String?) throws -> UNMutableNotificationContent {
        let content = try push("FRIENDSHIP_EVENT_PAYLOAD")
        let text = try XCTUnwrap(content.userInfo["data"] as? String)
        var envelope = try XCTUnwrap(JSONSerialization.jsonObject(with: Data(text.utf8)) as? [String: Any])
        var payload = try XCTUnwrap(envelope["payload"] as? [String: Any])
        var user = try XCTUnwrap(payload["user"] as? [String: Any])
        user["gender"] = gender
        payload["user"] = user
        payload["event"] = event
        envelope["payload"] = payload
        let data = try JSONSerialization.data(withJSONObject: envelope)
        content.userInfo["data"] = String(decoding: data, as: UTF8.self)
        return content
    }

    private func fixture(_ name: String, _ type: String) throws -> Data {
        try Data(contentsOf: XCTUnwrap(bundle.url(forResource: name, withExtension: type)))
    }

    /// A golden file of `SportGolden`: `# <case>` headings, each followed by its lines.
    private func goldenSections(_ name: String) throws -> [String: [String]] {
        let text = String(decoding: try fixture(name, "txt"), as: UTF8.self)
        var sections: [String: [String]] = [:]
        var current = ""
        for line in text.components(separatedBy: "\n") where !line.isEmpty {
            if line.hasPrefix("# ") {
                current = String(line.dropFirst(2))
            } else {
                sections[current, default: []].append(line)
            }
        }
        return sections
    }
}

/// Records each request as the golden traces write it (`my POST <path> <body>`, `my GET <path>?<query>`,
/// `backend POST <path>`) and answers from `answers`; a request without an answer gets an empty 200, the personal
/// calendar an empty calendar.
private final class FakeTransport: PushTransport {
    static let calendar = "my GET /api/sport/personal/calendar"

    enum Answer {
        case reply(Int, Data)
        case network
        case timeout
        case hang
    }

    var answers: [String: Answer] = [:]
    // Locked: a settle and an attempt report run concurrently.
    private let lock = NSLock()
    private var log: [(request: String, body: String, client: (service: String, value: String?))] = []
    var requests: [String] { lock.withLock { log.map(\.request) } }
    var bodies: [String] { lock.withLock { log.map(\.body) } }
    var clients: [(service: String, value: String?)] { lock.withLock { log.map(\.client) } }

    /// The attempt reports sent to Backend, as JSON objects.
    var reports: [[String: Any]] {
        lock.withLock {
            log.filter { $0.request == NotificationServiceTests.attemptReport }.compactMap {
                (try? JSONSerialization.jsonObject(with: Data($0.body.utf8))) as? [String: Any]
            }
        }
    }

    func send(_ request: URLRequest) async throws -> (status: Int, body: Data) {
        let service = switch request.url?.host {
        case "my.itmo.ru": "my"
        case "id.itmo.ru": "itmoid"
        default: "backend"
        }
        let key = "\(service) \(request.httpMethod ?? "") \(request.url?.path ?? "")"
        let body = request.httpBody.map { String(decoding: $0, as: UTF8.self) }
        let query = request.url?.query.map { "?\($0)" } ?? ""
        let entry = (service == "my" ? "\(key)\(query)\(body.map { " \($0)" } ?? "")" : key, body ?? "",
                     (service, request.value(forHTTPHeaderField: "X-Client")))
        lock.withLock { log.append(entry) }
        let unanswered = key == Self.calendar ? #"{"error_code":0,"error_message":null,"result":[]}"# : "{}"
        switch answers[key] ?? .reply(200, Data(unanswered.utf8)) {
        case let .reply(status, data): return (status, data)
        case .network: throw URLError(.notConnectedToInternet)
        case .timeout: throw URLError(.timedOut)
        case .hang:
            try await Task.sleep(nanoseconds: 60_000_000_000)
            throw URLError(.timedOut)
        }
    }
}

private final class FakeTokenItem: TokenItem {
    var value: String?

    init(_ value: String?) {
        self.value = value
    }

    func read() throws -> String? { value }

    func write(_ value: String) throws { self.value = value }
}
