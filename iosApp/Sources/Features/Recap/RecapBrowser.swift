import Shared
import SwiftUI
import WebKit

/// What happens to the recap's page.
struct RecapBrowserEvents {
    var message: @MainActor (String) -> Void = { _ in }
    /// The page's own address changed: the student turned a page.
    var address: @MainActor (String) -> Void = { _ in }
    var failed: @MainActor (RecapLoadError) -> Void = { _ in }
    var gone: @MainActor () -> Void = {}
}

/// The web view of the recap's page (docs/features/recap.md), Android's `RecapBrowser`: it opens nothing but the page's
/// own origin, hears messages only from it and keeps no cookies; its cache is a data store apart from the app's other
/// web views. `close()` lets it go.
@MainActor
final class RecapBrowser: NSObject, WKNavigationDelegate {
    /// The one data store of the page: its files stay between openings.
    private static let store = UUID(uuidString: "6E1B5E0C-2026-4C3A-9C1D-0A7E5F3B2026")!

    let view: WKWebView
    private let events: RecapBrowserEvents
    private let page: URL
    private var address: NSKeyValueObservation?

    init?(address text: String, events: RecapBrowserEvents) {
        guard let page = URL(string: text) else { return nil }
        self.page = page
        self.events = events
        let configuration = WKWebViewConfiguration()
        configuration.websiteDataStore = WKWebsiteDataStore(forIdentifier: Self.store)
        configuration.websiteDataStore.httpCookieStore.setCookiePolicy(.disallow)
        // The page plays the video it has just recorded.
        configuration.allowsInlineMediaPlayback = true
        configuration.mediaTypesRequiringUserActionForPlayback = []
        configuration.preferences.javaScriptCanOpenWindowsAutomatically = false
        view = WKWebView(frame: .zero, configuration: configuration)
        super.init()
        configuration.userContentController.add(RecapMessageHandler(browser: self), name: RecapMessages.shared.BRIDGE)
        view.navigationDelegate = self
        view.allowsBackForwardNavigationGestures = false
        view.allowsLinkPreview = false
        let night = UIColor(rgb: UInt32(RecapParticles.companion.NIGHT))
        view.isOpaque = false
        view.backgroundColor = night
        view.underPageBackgroundColor = night
        view.scrollView.backgroundColor = night
        view.scrollView.contentInsetAdjustmentBehavior = .never
        view.scrollView.isScrollEnabled = false
        #if DEBUG
        view.isInspectable = true
        #endif
        self.address = view.observe(\.url) { [weak self] view, _ in
            MainActor.assumeIsolated {
                guard let self, let url = view.url, self.isOwn(url) else { return }
                self.events.address(url.absoluteString)
            }
        }
        view.load(URLRequest(url: page))
    }

    func send(_ text: String) {
        view.callAsyncJavaScript(
            "window.\(RecapMessages.shared.HEAR)(text)",
            arguments: ["text": text],
            in: nil,
            in: .page
        )
    }

    func close() {
        address = nil
        view.navigationDelegate = nil
        view.configuration.userContentController.removeAllScriptMessageHandlers()
        view.stopLoading()
        view.removeFromSuperview()
    }

    fileprivate func hear(_ message: WKScriptMessage) {
        let origin = message.frameInfo.securityOrigin
        guard message.frameInfo.isMainFrame, origin.protocol == page.scheme, origin.host == page.host,
              origin.port == page.port ?? 0, let text = message.body as? String else { return }
        events.message(text)
    }

    private func isOwn(_ url: URL) -> Bool {
        url.scheme == page.scheme && url.host == page.host && url.port == page.port
    }

    // MARK: WKNavigationDelegate

    func webView(_: WKWebView, decidePolicyFor action: WKNavigationAction) async -> WKNavigationActionPolicy {
        guard let url = action.request.url else { return .cancel }
        return isOwn(url) && action.targetFrame?.isMainFrame == true ? .allow : .cancel
    }

    func webView(_: WKWebView, decidePolicyFor response: WKNavigationResponse) async -> WKNavigationResponsePolicy {
        guard let http = response.response as? HTTPURLResponse, http.statusCode >= 400 else { return .allow }
        events.failed(.broken)
        return .cancel
    }

    func webView(_: WKWebView, didFailProvisionalNavigation _: WKNavigation!, withError error: Error) {
        failed(error)
    }

    func webView(_: WKWebView, didFail _: WKNavigation!, withError error: Error) {
        failed(error)
    }

    func webViewWebContentProcessDidTerminate(_: WKWebView) {
        events.gone()
    }

    private func failed(_ error: Error) {
        if let reason = Self.reason(error as NSError) { events.failed(reason) }
    }

    /// Why a page did not open; nil for a load that another one replaced or that this class refused itself.
    static func reason(_ error: NSError) -> RecapLoadError? {
        guard error.domain == NSURLErrorDomain, error.code != NSURLErrorCancelled else { return nil }
        let refused = [NSURLErrorServerCertificateUntrusted, NSURLErrorSecureConnectionFailed, NSURLErrorBadServerResponse,
                       NSURLErrorAppTransportSecurityRequiresSecureConnection]
        return refused.contains(error.code) ? .broken : .offline
    }
}

/// WebKit holds its handlers strongly; this one does not hold the browser.
private final class RecapMessageHandler: NSObject, WKScriptMessageHandler {
    private weak var browser: RecapBrowser?

    init(browser: RecapBrowser) {
        self.browser = browser
    }

    func userContentController(_: WKUserContentController, didReceive message: WKScriptMessage) {
        browser?.hear(message)
    }
}

extension RecapBrowser {
    /// Fetches the page's files into its data store: a web view without a window opens `address`, a part of the page
    /// that only loads, and goes away when it says so.
    static func fetchAhead(_ address: String) async {
        let (over, finish) = AsyncStream.makeStream(of: Void.self)
        let events = RecapBrowserEvents(
            message: { if RecapMessages.shared.parse(text: $0) is RecapMessageAhead { finish.finish() } },
            failed: { _ in finish.finish() },
            gone: { finish.finish() }
        )
        guard let browser = RecapBrowser(address: address, events: events) else { return }
        let limit = Task {
            try? await Task.sleep(for: .seconds(60))
            finish.finish()
        }
        for await _ in over {}
        limit.cancel()
        browser.close()
    }
}

/// The page on the screen.
struct RecapPageView: UIViewRepresentable {
    let browser: RecapBrowser

    func makeUIView(context _: Context) -> WKWebView { browser.view }

    func updateUIView(_: WKWebView, context _: Context) {}
}
