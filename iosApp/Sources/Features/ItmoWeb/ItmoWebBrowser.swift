import Foundation
import Observation
import Shared
import UIKit
import WebKit

/// What the browser page shows around its web view, Android's `ItmoWebState`.
enum ItmoWebLoad: Equatable {
    /// A page loads: the progress line runs over the visible page.
    case loading
    /// The page is loaded: the browser alone.
    case shown
    /// A main frame failed or left the official origins: the error covers the browser.
    case failed
}

/// What the browser does with one navigation, from the shared `ItmoWebPolicy`.
enum ItmoWebDecision: Equatable {
    /// An official HTTPS page (a host of `ItmoSites`, `id.itmo.ru`) loads inside.
    case load
    /// Another HTTPS page the user tapped opens outside the app.
    case openExternally(URL)
    /// Anything else, redirects and frames that try to leave included; a blocked main frame shows the error.
    case block(showsError: Bool)

    /// `targetFrame` nil (a new window) counts as the main frame: the page stays in this one browser.
    static func of(url: URL?, isMainFrame: Bool, userGesture: Bool) -> ItmoWebDecision {
        guard let url else { return .block(showsError: isMainFrame) }
        let navigation = ItmoWebPolicy.shared.navigation(
            url: url.absoluteString,
            mainFrame: isMainFrame,
            userGesture: userGesture
        )
        switch navigation {
        case .internal: return .load
        case .external: return .openExternally(url)
        case .blocked: return .block(showsError: isMainFrame)
        }
    }

    /// Whether `url` is an official page (`ItmoWebPolicy.isInternal`).
    static func isInternal(_ url: URL?) -> Bool {
        guard let url else { return false }
        return ItmoWebPolicy.shared.isInternal(url: url.absoluteString)
    }
}

/// The browser's bar: the page's own title; while it has none, the name of the site the page belongs to
/// (`ItmoSites.of`), else its host.
enum ItmoWebTitle {
    static func of(pageTitle: String?, host: String?) -> String {
        let title = pageTitle?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        if !title.isEmpty { return title }
        if let site = ItmoSites.shared.of(host: host) { return AppStrings.string(site.titleKey) }
        return host ?? ""
    }
}

/// Which responses become a file instead of a page: what WebKit cannot show, or what the server sends as an attachment.
enum ItmoWebDownload {
    static func isDownload(canShowMIMEType: Bool, contentDisposition: String?) -> Bool {
        if !canShowMIMEType { return true }
        guard let disposition = contentDisposition?.trimmingCharacters(in: .whitespaces).lowercased() else {
            return false
        }
        return disposition == "attachment" || disposition.hasPrefix("attachment;")
    }
}

/// The browser's downloads in `tmp/web-files/`: only the last file stays, sign-out deletes it
/// (`AppPlatform.clearWebsiteData`).
enum ItmoWebFiles {
    static var directory: URL {
        FileManager.default.temporaryDirectory.appendingPathComponent("web-files", isDirectory: true)
    }

    /// A file name from the server's suggestion that cannot leave the directory or hide itself.
    static func fileName(suggested: String) -> String {
        let last = suggested.split(whereSeparator: { $0 == "/" || $0 == "\\" }).last.map(String.init) ?? ""
        var name = last.replacingOccurrences(of: ":", with: "_").trimmingCharacters(in: .whitespacesAndNewlines)
        while name.hasPrefix(".") { name.removeFirst() }
        return name.isEmpty ? "file" : name
    }

    /// Empties the directory and returns the place of the next file.
    static func destination(suggested: String, in directory: URL = directory) throws -> URL {
        let manager = FileManager.default
        try? manager.removeItem(at: directory)
        try manager.createDirectory(at: directory, withIntermediateDirectories: true)
        return directory.appendingPathComponent(fileName(suggested: suggested), isDirectory: false)
    }

    static func clear(_ directory: URL = directory) {
        try? FileManager.default.removeItem(at: directory)
    }
}

/// The answer to one JavaScript panel, sent exactly once: the first `send` wins; a reply dropped unanswered (its
/// alert never shown, or gone) sends `fallback` on the main queue.
final class ItmoWebReply<Value> {
    private var completion: ((Value) -> Void)?
    private let fallback: Value

    init(fallback: Value, completion: @escaping (Value) -> Void) {
        self.fallback = fallback
        self.completion = completion
    }

    func send(_ value: Value) {
        guard let completion else { return }
        self.completion = nil
        completion(value)
    }

    deinit {
        guard let completion else { return }
        let fallback = fallback
        DispatchQueue.main.async { completion(fallback) }
    }
}

/// The `WKWebView` of the app's browser on `WKWebsiteDataStore.default()`, the store the ITMO.ID sign-in uses and that
/// sign-out clears (`IosCoreHost.clearWebsiteData`): each site keeps its own session, the app injects no token,
/// adds no script bridge and logs no console. Every navigation goes through `ItmoWebDecision`; the last trusted
/// page is what a reload or a retry loads; the first is `ItmoWebPolicy.startUrl` of the route's address.
/// JavaScript panels are native alerts, pages get no camera or microphone, files of official pages download to
/// `ItmoWebFiles` and open in Quick Look (`file`).
@MainActor
@Observable
final class ItmoWebBrowser: NSObject, WKNavigationDelegate, WKUIDelegate, WKDownloadDelegate {
    private(set) var load: ItmoWebLoad = .loading
    /// The page's load progress, 0 to 1, while `load` is `.loading`.
    private(set) var progress: Double = 0
    /// The page's `<title>`.
    private(set) var pageTitle: String?
    /// The address of the official page on screen, what the menu opens, copies and shares.
    private(set) var pageURL: URL?
    private(set) var canGoBack = false
    private(set) var canGoForward = false
    /// The page shows its site's desktop version (`itmo_web_desktop`), remembered per site.
    private(set) var desktop = false
    /// The downloaded file Quick Look shows; the screen clears it when the preview closes.
    var file: URL?

    @ObservationIgnored let webView: WKWebView
    @ObservationIgnored private var lastTrustedURL: URL
    @ObservationIgnored private var observations: [NSKeyValueObservation] = []
    @ObservationIgnored private var started = false
    @ObservationIgnored private var destinations: [ObjectIdentifier: URL] = [:]
    /// Opens a page outside the app; the screen sets it to SwiftUI's `openURL`.
    @ObservationIgnored var openExternally: (URL) -> Void = { UIApplication.shared.open($0) }
    /// Says a short message at the bottom of the screen; the screen sets it.
    @ObservationIgnored var say: (String) -> Void = { _ in }

    /// `url` is the address of `AppRoutes.ItmoWeb`; `ItmoWebPolicy.startUrl` keeps it on the official hosts.
    init(url: String = ItmoWebPolicy.shared.HOME_URL) {
        let policy = ItmoWebPolicy.shared
        let start = URL(string: policy.startUrl(url: url)) ?? URL(string: policy.HOME_URL)!
        lastTrustedURL = start
        pageURL = start
        let configuration = WKWebViewConfiguration()
        configuration.websiteDataStore = .default()
        configuration.preferences.javaScriptCanOpenWindowsAutomatically = false
        webView = WKWebView(frame: .zero, configuration: configuration)
        super.init()
        desktop = ItmoWebDesktopSites.contains(ItmoSites.shared.of(host: start.host())?.id)
        installScripts()
        webView.navigationDelegate = self
        webView.uiDelegate = self
        webView.allowsBackForwardNavigationGestures = true
        webView.accessibilityIdentifier = "itmoWeb.page"
        // A page that paints no background of its own is white, as in Safari: the theme's dark background under a
        // short page looked like a broken page.
        webView.isOpaque = false
        webView.backgroundColor = .white
        observations = [
            webView.observe(\.estimatedProgress, options: [.new]) { [weak self] view, _ in
                let value = view.estimatedProgress
                Task { @MainActor in self?.progress = value }
            },
            webView.observe(\.title, options: [.new]) { [weak self] view, _ in
                let value = view.title
                Task { @MainActor in self?.pageTitle = value }
            },
            // The address also changes without a navigation (`history.pushState` of my.itmo.ru).
            webView.observe(\.url, options: [.new]) { [weak self] view, _ in
                let value = view.url
                Task { @MainActor in
                    if ItmoWebDecision.isInternal(value) { self?.pageURL = value }
                }
            },
            webView.observe(\.canGoBack, options: [.new]) { [weak self] view, _ in
                let value = view.canGoBack
                Task { @MainActor in self?.canGoBack = value }
            },
            webView.observe(\.canGoForward, options: [.new]) { [weak self] view, _ in
                let value = view.canGoForward
                Task { @MainActor in self?.canGoForward = value }
            },
        ]
    }

    /// The bar's title (`ItmoWebTitle`).
    var title: String {
        ItmoWebTitle.of(pageTitle: pageTitle, host: pageURL?.host())
    }

    /// Loads the start page the first time the screen shows, once the ITMO.ID sign-in is back in WebKit's store.
    func start() {
        guard !started else { return }
        started = true
        Task {
            _ = await WebKitCookies.restoreItmoIdSession()
            reload()
        }
    }

    /// `itmo_web_reload` and `common_retry`: the last trusted page again.
    func reload() {
        load = .loading
        if webView.url == lastTrustedURL {
            webView.reload()
        } else {
            webView.load(URLRequest(url: lastTrustedURL))
        }
    }

    /// The site of the shown page in its desktop version or back; remembered for the site, then the page reloads.
    func setDesktop(_ on: Bool) {
        guard let site = ItmoSites.shared.of(host: (pageURL ?? lastTrustedURL).host()) else { return }
        ItmoWebDesktopSites.set(site.id, on)
        desktop = on
        installScripts()
        webView.reload()
    }

    /// Whether the shown page belongs to a listed site, which the desktop version is remembered for.
    var canSwitchDesktop: Bool { ItmoSites.shared.of(host: (pageURL ?? lastTrustedURL).host()) != nil }

    /// The app's own page scripts (ADR 0044) and the desktop layout. WebKit adds a script to every page, so each one
    /// checks its host itself (`ItmoWebScripts.guarded`).
    private func installScripts() {
        let content = webView.configuration.userContentController
        content.removeAllUserScripts()
        var scripts = ItmoWebScripts.shared.autoSignIn.map { ItmoWebScripts.shared.guarded(script: $0) }
        let site = ItmoSites.shared.of(host: (pageURL ?? lastTrustedURL).host())
        if desktop, let site {
            scripts.append(ItmoWebScripts.shared.desktopViewport(hosts: site.hosts).source)
        }
        for source in scripts {
            content.addUserScript(WKUserScript(source: source, injectionTime: .atDocumentStart, forMainFrameOnly: true))
        }
        webView.configuration.defaultWebpagePreferences.preferredContentMode = desktop ? .desktop : .mobile
    }

    func goBack() {
        webView.goBack()
    }

    func goForward() {
        webView.goForward()
    }

    // MARK: WKNavigationDelegate

    func webView(
        _ webView: WKWebView,
        decidePolicyFor action: WKNavigationAction,
        decisionHandler: @escaping @MainActor (WKNavigationActionPolicy) -> Void
    ) {
        let isMainFrame = action.targetFrame?.isMainFrame ?? true
        let decision = ItmoWebDecision.of(
            url: action.request.url,
            isMainFrame: isMainFrame,
            userGesture: action.navigationType == .linkActivated
        )
        switch decision {
        case .load where action.shouldPerformDownload:
            // `<a download>`: a file, only from an official page.
            decisionHandler(ItmoWebDecision.isInternal(webView.url) ? .download : .cancel)
        case .load where action.targetFrame == nil:
            // A new window: the page opens here instead.
            decisionHandler(.cancel)
            webView.load(action.request)
        case .load:
            decisionHandler(.allow)
        case let .openExternally(url):
            decisionHandler(.cancel)
            openExternally(url)
        case let .block(showsError):
            decisionHandler(.cancel)
            if showsError { load = .failed }
        }
    }

    func webView(
        _ webView: WKWebView,
        decidePolicyFor response: WKNavigationResponse,
        decisionHandler: @escaping @MainActor (WKNavigationResponsePolicy) -> Void
    ) {
        let http = response.response as? HTTPURLResponse
        // As Android's onReceivedHttpError: a failed official page shows the error, not the server's page.
        if response.isForMainFrame, let http, http.statusCode >= 400 {
            decisionHandler(.cancel)
            load = .failed
            return
        }
        let isDownload = ItmoWebDownload.isDownload(
            canShowMIMEType: response.canShowMIMEType,
            contentDisposition: http?.value(forHTTPHeaderField: "Content-Disposition")
        )
        if isDownload {
            let official = ItmoWebDecision.isInternal(response.response.url)
                && (ItmoWebDecision.isInternal(webView.url) || response.isForMainFrame)
            decisionHandler(official ? .download : .cancel)
            return
        }
        decisionHandler(.allow)
    }

    func webView(_ webView: WKWebView, navigationAction: WKNavigationAction, didBecome download: WKDownload) {
        downloadStarted(download)
    }

    func webView(_ webView: WKWebView, navigationResponse: WKNavigationResponse, didBecome download: WKDownload) {
        downloadStarted(download)
    }

    func webView(_ webView: WKWebView, didStartProvisionalNavigation navigation: WKNavigation!) {
        guard let url = webView.url, ItmoWebDecision.isInternal(url) else {
            webView.stopLoading()
            load = .failed
            return
        }
        lastTrustedURL = url
        // A failure stays until a reload: a late callback must not hide the error.
        if load != .failed { load = .loading }
    }

    func webView(_ webView: WKWebView, didCommit navigation: WKNavigation!) {
        if let url = webView.url, ItmoWebDecision.isInternal(url) {
            lastTrustedURL = url
            pageURL = url
        }
    }

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        if load != .failed { load = .shown }
    }

    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
        mainFrameFailed(error)
    }

    func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
        mainFrameFailed(error)
    }

    func webViewWebContentProcessDidTerminate(_ webView: WKWebView) {
        reload()
    }

    // MARK: WKUIDelegate

    /// No second window: a `target="_blank"` page already loads here (`decidePolicyFor`).
    func webView(
        _ webView: WKWebView,
        createWebViewWith configuration: WKWebViewConfiguration,
        for navigationAction: WKNavigationAction,
        windowFeatures: WKWindowFeatures
    ) -> WKWebView? {
        nil
    }

    func webView(
        _ webView: WKWebView,
        runJavaScriptAlertPanelWithMessage message: String,
        initiatedByFrame frame: WKFrameInfo,
        completionHandler: @escaping @MainActor () -> Void
    ) {
        let reply = ItmoWebReply<Void>(fallback: ()) { completionHandler() }
        let alert = panel(message, frame: frame)
        alert.addAction(UIAlertAction(title: AppStrings.string("itmo_web_dialog_ok"), style: .default) { _ in
            reply.send(())
        })
        present(alert)
    }

    /// ISU's APEX pages ask before they delete or send something.
    func webView(
        _ webView: WKWebView,
        runJavaScriptConfirmPanelWithMessage message: String,
        initiatedByFrame frame: WKFrameInfo,
        completionHandler: @escaping @MainActor (Bool) -> Void
    ) {
        let reply = ItmoWebReply(fallback: false) { completionHandler($0) }
        let alert = panel(message, frame: frame)
        alert.addAction(UIAlertAction(title: AppStrings.string("common_cancel"), style: .cancel) { _ in
            reply.send(false)
        })
        alert.addAction(UIAlertAction(title: AppStrings.string("itmo_web_dialog_ok"), style: .default) { _ in
            reply.send(true)
        })
        present(alert)
    }

    func webView(
        _ webView: WKWebView,
        runJavaScriptTextInputPanelWithPrompt prompt: String,
        defaultText: String?,
        initiatedByFrame frame: WKFrameInfo,
        completionHandler: @escaping @MainActor (String?) -> Void
    ) {
        let reply = ItmoWebReply<String?>(fallback: nil) { completionHandler($0) }
        let alert = panel(prompt, frame: frame)
        alert.addTextField { $0.text = defaultText }
        alert.addAction(UIAlertAction(title: AppStrings.string("common_cancel"), style: .cancel) { _ in
            reply.send(nil)
        })
        alert.addAction(UIAlertAction(title: AppStrings.string("itmo_web_dialog_ok"), style: .default) { [weak alert] _ in
            reply.send(alert?.textFields?.first?.text ?? "")
        })
        present(alert)
    }

    /// Pages get no camera and no microphone.
    func webView(
        _ webView: WKWebView,
        requestMediaCapturePermissionFor origin: WKSecurityOrigin,
        initiatedByFrame frame: WKFrameInfo,
        type: WKMediaCaptureType,
        decisionHandler: @escaping @MainActor (WKPermissionDecision) -> Void
    ) {
        decisionHandler(.deny)
    }

    // MARK: WKDownloadDelegate

    func download(
        _ download: WKDownload,
        decideDestinationUsing response: URLResponse,
        suggestedFilename: String,
        completionHandler: @escaping @MainActor (URL?) -> Void
    ) {
        guard let destination = try? ItmoWebFiles.destination(suggested: suggestedFilename) else {
            completionHandler(nil)
            say(AppStrings.string("itmo_web_download_failed"))
            return
        }
        destinations[ObjectIdentifier(download)] = destination
        completionHandler(destination)
    }

    func downloadDidFinish(_ download: WKDownload) {
        guard let destination = destinations.removeValue(forKey: ObjectIdentifier(download)) else { return }
        file = destination
    }

    func download(_ download: WKDownload, didFailWithError error: Error, resumeData: Data?) {
        destinations.removeValue(forKey: ObjectIdentifier(download))
        say(AppStrings.string("itmo_web_download_failed"))
    }

    // MARK: Helpers

    private func downloadStarted(_ download: WKDownload) {
        download.delegate = self
        // The navigation that became a file ends without `didFinish`.
        if load == .loading { load = .shown }
        say(AppStrings.string("itmo_web_download_started"))
    }

    /// An alert for a page's panel, titled with the host that asks.
    private func panel(_ message: String, frame: WKFrameInfo) -> UIAlertController {
        let host = frame.securityOrigin.host
        return UIAlertController(title: host.isEmpty ? nil : host, message: message, preferredStyle: .alert)
    }

    /// Shows a panel over the top view controller of the browser's window. Without one the alert is dropped, and
    /// its reply answers the page with its fallback.
    private func present(_ alert: UIAlertController) {
        guard var top = webView.window?.rootViewController else { return }
        while let next = top.presentedViewController, !next.isBeingDismissed { top = next }
        guard !(top is UIAlertController), !top.isBeingDismissed else { return }
        top.present(alert, animated: true)
    }

    /// A cancelled load (a newer navigation, a policy decision, a page that became a file) is not a failed page.
    private func mainFrameFailed(_ error: Error) {
        let error = error as NSError
        if error.domain == NSURLErrorDomain, error.code == NSURLErrorCancelled { return }
        if error.domain == WKError.errorDomain, error.code == Self.frameLoadInterruptedByPolicyChange { return }
        load = .failed
    }

    /// `WebKitErrorFrameLoadInterruptedByPolicyChange`, which WebKit reports for a navigation the policy cancelled.
    private static let frameLoadInterruptedByPolicyChange = 102
}

/// The ids of the sites (`ItmoSite.id`) the browser shows in their desktop version, on this device only. Android keeps
/// the same set in `DeviceHintPreferences`.
enum ItmoWebDesktopSites {
    static let key = "itmoWeb.desktopSites"

    static func contains(_ siteId: String?, in defaults: UserDefaults = .standard) -> Bool {
        guard let siteId else { return false }
        return (defaults.stringArray(forKey: key) ?? []).contains(siteId)
    }

    static func set(_ siteId: String, _ on: Bool, in defaults: UserDefaults = .standard) {
        var sites = Set(defaults.stringArray(forKey: key) ?? [])
        if on { sites.insert(siteId) } else { sites.remove(siteId) }
        defaults.set(sites.sorted(), forKey: key)
    }
}
