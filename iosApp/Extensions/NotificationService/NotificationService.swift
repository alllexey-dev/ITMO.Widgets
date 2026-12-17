import UserNotifications

/// The notification service extension (Swift micro-client, no Kotlin). `PushHandler` decides what
/// each push shows; when iOS ends the extension's time first, Backend's own alert is delivered at Backend's level,
/// Backend's next attempt retries the booking, and an attempt report not sent yet is dropped. A booking or refusal
/// MyITMO already answered is delivered instead, raised as `PushHandler` raises it: a passive attempt that booked
/// must not stay quiet because Backend's settle was slow.
final class NotificationService: UNNotificationServiceExtension {
    /// Replaced by tests with a handler on fixtures.
    var makeHandler: () -> PushHandler = { PushHandler.live() }

    private var delivery: Delivery?
    private var work: Task<Void, Never>?

    override func didReceive(
        _ request: UNNotificationRequest,
        withContentHandler contentHandler: @escaping (UNNotificationContent) -> Void
    ) {
        let receivedAt = Date()
        let delivery = Delivery(fallback: request.content, handler: contentHandler)
        let handler = makeHandler()
        self.delivery = delivery
        work = Task {
            delivery.deliver(await handler.handle(request.content, receivedAt: receivedAt) { delivery.decided($0) })
        }
    }

    override func serviceExtensionTimeWillExpire() {
        work?.cancel()
        delivery?.deliverFallback()
    }
}

/// Hands one content to the system, whichever of the handler and the time limit comes first.
private final class Delivery {
    private var fallback: UNNotificationContent
    private var handler: ((UNNotificationContent) -> Void)?
    private let lock = NSLock()

    init(fallback: UNNotificationContent, handler: @escaping (UNNotificationContent) -> Void) {
        self.fallback = fallback
        self.handler = handler
    }

    func deliver(_ content: UNNotificationContent) {
        lock.lock()
        let handler = handler
        self.handler = nil
        lock.unlock()
        handler?(content)
    }

    /// What the time limit delivers from now on: the outcome MyITMO already gave.
    func decided(_ content: UNNotificationContent) {
        lock.lock()
        fallback = content
        lock.unlock()
    }

    func deliverFallback() {
        lock.lock()
        let fallback = fallback
        lock.unlock()
        deliver(fallback)
    }
}
