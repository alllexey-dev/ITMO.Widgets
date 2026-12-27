import Foundation
import Shared
import WebKit

/// The hidden `WKWebView` of the BARS renewal: Android's headless `BarsWebSilentLogin` on
/// `WKWebsiteDataStore.default()`, so ITMO.ID's SSO cookies of the sign-in pages sign it in. Never shown. Kotlin's
/// `BarsWebNavigation` decides each main-frame URL: an ITMO.ID page loads, the exact BARS callback is cancelled and
/// handed over, anything else stops the flow; other frames load only over https, no window opens. A page that
/// finishes loading is a sign-in form, so ITMO.ID wants the user; a failed load or an HTTP error says nothing about the
/// session and is reported as a failure. Kotlin's `WebViewBarsSilentLogin` holds the timeout and checks the callback's
/// `state`; nothing here logs a URL.
final class HiddenBarsBrowser: NSObject, BarsWebLoad, WKNavigationDelegate {
    /// Loads in flight: WebKit holds its navigation delegate weakly.
    private static var active: Set<HiddenBarsBrowser> = []

    private let step: (String) -> BarsWebStep
    private var completion: ((any BarsWebAnswer) -> Void)?
    private var webView: WKWebView?

    private init(step: @escaping (String) -> BarsWebStep, completion: @escaping (any BarsWebAnswer) -> Void) {
        self.step = step
        self.completion = completion
        super.init()
    }

    /// Starts one hidden load on the main thread; see `HiddenBarsWebView.loadHiddenBarsPage`.
    /// `step` is `BarsWebNavigation.step`.
    static func load(
        url: String,
        step: @escaping (String) -> BarsWebStep,
        completion: @escaping (any BarsWebAnswer) -> Void
    ) -> HiddenBarsBrowser {
        let browser = HiddenBarsBrowser(step: step, completion: completion)
        guard let target = URL(string: url) else {
            browser.finish(BarsWebAnswerFailed(error: AppErrorUnknown(cause: nil)))
            return browser
        }
        let configuration = WKWebViewConfiguration()
        configuration.websiteDataStore = .default()
        configuration.preferences.javaScriptCanOpenWindowsAutomatically = false
        let webView = WKWebView(frame: .zero, configuration: configuration)
        webView.navigationDelegate = browser
        browser.webView = webView
        active.insert(browser)
        webView.load(URLRequest(url: target, cachePolicy: .reloadIgnoringLocalCacheData))
        return browser
    }

    func cancel() {
        guard Thread.isMainThread else {
            DispatchQueue.main.async { self.cancel() }
            return
        }
        completion = nil
        tearDown()
    }

    private func finish(_ answer: any BarsWebAnswer) {
        let completion = self.completion
        self.completion = nil
        tearDown()
        completion?(answer)
    }

    private func tearDown() {
        webView?.stopLoading()
        webView?.navigationDelegate = nil
        webView = nil
        Self.active.remove(self)
    }

    // MARK: WKNavigationDelegate

    func webView(
        _ webView: WKWebView,
        decidePolicyFor action: WKNavigationAction,
        decisionHandler: @escaping @MainActor (WKNavigationActionPolicy) -> Void
    ) {
        guard let frame = action.targetFrame, let url = action.request.url?.absoluteString else {
            decisionHandler(.cancel)
            return
        }
        guard frame.isMainFrame else {
            decisionHandler(HttpsNavigationPolicy.shared.isNavigable(url: url) ? .allow : .cancel)
            return
        }
        switch step(url) {
        case .allow:
            decisionHandler(.allow)
        case .callback:
            decisionHandler(.cancel)
            finish(BarsWebAnswerCallback(url: url))
        case .stop:
            decisionHandler(.cancel)
            finish(BarsWebAnswerSignInRequired.shared)
        }
    }

    func webView(
        _ webView: WKWebView,
        decidePolicyFor response: WKNavigationResponse,
        decisionHandler: @escaping @MainActor (WKNavigationResponsePolicy) -> Void
    ) {
        decisionHandler(policy(for: response.response, isMainFrame: response.isForMainFrame))
    }

    /// WebKit shows the page of an HTTP error as any other, so it would look like the form: it ends the flow here.
    func policy(for response: URLResponse, isMainFrame: Bool) -> WKNavigationResponsePolicy {
        guard isMainFrame, let status = (response as? HTTPURLResponse)?.statusCode, status >= 400 else {
            return .allow
        }
        finish(BarsWebAnswerFailed(error: AppErrorUnknown(cause: nil)))
        return .cancel
    }

    /// A fallback: `decidePolicyFor` already catches the callback redirect.
    func webView(_ webView: WKWebView, didReceiveServerRedirectForProvisionalNavigation navigation: WKNavigation!) {
        guard let url = webView.url?.absoluteString else { return }
        switch step(url) {
        case .allow: break
        case .callback: finish(BarsWebAnswerCallback(url: url))
        case .stop: finish(BarsWebAnswerSignInRequired.shared)
        }
    }

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        // A rendered ITMO.ID page is a sign-in form: only the user can continue from here.
        finish(BarsWebAnswerSignInRequired.shared)
    }

    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
        failed(error)
    }

    func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
        failed(error)
    }

    func webViewWebContentProcessDidTerminate(_ webView: WKWebView) {
        finish(BarsWebAnswerFailed(error: AppErrorUnknown(cause: nil)))
    }

    /// A navigation the policy cancelled is not a failed page: the decision already finished the flow or let a
    /// newer navigation run.
    private func failed(_ error: Error) {
        let error = error as NSError
        if error.domain == NSURLErrorDomain, error.code == NSURLErrorCancelled { return }
        if error.domain == WKError.errorDomain, error.code == Self.frameLoadInterruptedByPolicyChange { return }
        finish(BarsWebAnswerFailed(error: AppErrorNetwork.shared))
    }

    /// `WebKitErrorFrameLoadInterruptedByPolicyChange`.
    private static let frameLoadInterruptedByPolicyChange = 102
}
