import Shared
import UIKit

/// Only the silent APNs lane. Alerts belong to the notification service extension, never this delegate.
struct BackgroundCheckPush {
    let data: String
    let owner: Int32
    let received: Int64
    let sent: Int64

    init?(_ info: [AnyHashable: Any], at now: Date = Date()) {
        guard let aps = info["aps"] as? [String: Any], aps.count == 1,
              let flag = aps["content-available"] as? NSNumber,
              CFGetTypeID(flag) != CFBooleanGetTypeID(), flag == 1,
              let data = info["data"] as? String, (1...4096).contains(data.utf8.count),
              let recipient = info["recipient_isu"] as? String,
              let owner = Int32(recipient), owner > 0, String(owner) == recipient
        else { return nil }
        self.data = data
        self.owner = owner
        received = Int64(now.timeIntervalSince1970 * 1000)
        // APNs enforces apns-expiration and normally carries no send timestamp. Never replace
        // an explicitly malformed timestamp with receipt time and thereby extend its lifetime.
        let stamps = ["google.sent_time", "gcm.sent_time", "sent_time"].compactMap { info[$0] }
        if let value = stamps.first {
            guard stamps.count == 1, let stamp = Int64(String(describing: value)), stamp > 0,
                  stamp <= received else { return nil }
            sent = stamp
        } else {
            sent = received
        }
    }

    @MainActor
    func refresh() async -> UIBackgroundFetchResult {
        guard let report = try? await IosBackgroundRefresh.shared.runCheckPush(
            data: data, recipientIsu: owner, receivedAtMillis: received, sentAtMillis: sent
        ) else { return .failed }
        if report.steps.contains(where: { $0.result == .done }) { return .newData }
        if report.steps.contains(where: { $0.result == .retry || $0.result == .cut }) { return .failed }
        return .noData
    }
}

/// The Kotlin runner budgets 25 seconds, including its queue. Finish on main within UIKit's 30 seconds
/// even if a cancelled step takes longer to unwind. A late result cannot complete the callback twice.
@MainActor
final class BackgroundCheckFetch {
    private var completion: ((UIBackgroundFetchResult) -> Void)?
    private var watchdog: Task<Void, Never>?

    static func start(
        timeout: Duration = .seconds(27),
        completion: @escaping (UIBackgroundFetchResult) -> Void,
        refresh: @escaping @MainActor () async -> UIBackgroundFetchResult
    ) {
        let fetch = BackgroundCheckFetch()
        fetch.completion = completion
        let work = Task {
            let result = await refresh()
            fetch.finish(result)
        }
        fetch.watchdog = Task {
            do { try await Task.sleep(for: timeout) } catch { return }
            work.cancel()
            fetch.finish(.failed)
        }
    }

    private func finish(_ result: UIBackgroundFetchResult) {
        guard let completion else { return }
        self.completion = nil
        watchdog?.cancel()
        watchdog = nil
        completion(result)
    }
}
