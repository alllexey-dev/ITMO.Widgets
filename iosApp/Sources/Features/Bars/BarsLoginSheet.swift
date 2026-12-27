import Observation
import Shared
import SwiftUI
import WebKit

/// The BARS sign-in, Android's `BarsLoginActivity` as a sheet over the shared `BarsLoginViewModel`: the
/// official BARS authorization page in a `WKWebView` on `WKWebsiteDataStore.default()`, where ITMO.ID's SSO session
/// usually signs in at once. Only the exact HTTPS callback is consumed; its `state` is checked in Kotlin.
/// A failed page or sign-in shows an error with a retry. After a refused sign-in it also clears WebKit's cookies, so
/// another ITMO.ID account can sign in; after a network failure the ITMO.ID session stays, as on Android. The first
/// page loads after the Keychain's ITMO.ID sign-in is back in WebKit (`ItmoIdCookieRestore`); leaving the sheet copies
/// the ITMO.ID cookies to the Keychain (`ItmoIdCookieExport`). `onSignedIn` runs once the session is stored and the
/// cookies are copied; the caller dismisses the sheet. ISU's screens open the same sign-in with `title`
/// `auth_web_title` for the ITMO.ID cookies it leaves.
struct BarsLoginSheet: View {
    @State private var model = ObservableViewModel<BarsLoginViewModel, BarsLoginUiState>(state: \.uiState) { store in
        guard let model = store.resolve(
            type: BarsLoginViewModel.self,
            parameters: BarsLoginParameters.shared.fresh()
        ) as? BarsLoginViewModel else {
            preconditionFailure("Koin resolved no BarsLoginViewModel")
        }
        return model
    }
    @State private var page = BarsLoginPage()
    @Environment(\.dismiss) private var dismiss

    var title = AppStrings.string("recordbook_bars_login")
    let onSignedIn: () -> Void

    var body: some View {
        NavigationStack {
            content(model.state)
                .navigationTitle(Text(verbatim: title))
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button(AppStrings.string("common_close")) { dismiss() }
                            .accessibilityIdentifier("bars.login.close")
                    }
                }
        }
        .observing(model)
        .onEvents(of: model, \.events) { _ in
            // The caller may read ISU at once, and the ISU client reads the Keychain copy.
            Task {
                await Self.copyCookies()
                onSignedIn()
            }
        }
        .onDisappear {
            // Before the restore WebKit may lack a sign-in that only the Keychain still has.
            guard page.restored else { return }
            Task { await Self.copyCookies() }
        }
        .accessibilityIdentifier("bars.login")
    }

    @ViewBuilder
    private func content(_ state: BarsLoginUiState) -> some View {
        ZStack {
            BarsLoginWebView(viewModel: model.viewModel, page: page)
                .opacity(showsError(state) || state.completing ? 0 : 1)
                .accessibilityHidden(showsError(state) || state.completing)
            if showsError(state) {
                ItmoErrorView(title: errorTitle(state), retry: retry)
                    .frame(maxHeight: .infinity)
                    .background(Color(uiColor: .systemBackground))
                    .accessibilityIdentifier("bars.login.error")
            } else if state.completing {
                ItmoLoadingView()
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .background(Color(uiColor: .systemBackground))
                    .accessibilityIdentifier("bars.login.completing")
            }
        }
        .background(Color(uiColor: .systemBackground))
    }

    private func showsError(_ state: BarsLoginUiState) -> Bool {
        state.error != nil || page.failed
    }

    /// Android's texts: another BARS account, the error's own text, or the page that did not open.
    private func errorTitle(_ state: BarsLoginUiState) -> String {
        guard let error = state.error else { return AppStrings.string("auth_web_error") }
        switch onEnum(of: error) {
        case .forbidden: return AppStrings.string("recordbook_bars_wrong_account")
        default: return AppErrorTextsKt.toUiText(error).resolved
        }
    }

    private func retry() {
        page.retry(model.viewModel)
    }

    private static func copyCookies() async {
        guard let export = IosKoin.shared.get(type: ItmoIdCookieExport.self) as? ItmoIdCookieExport else { return }
        try? await export.run()
    }
}

/// The page lifecycle the browser reports, apart from the ViewModel's sign-in state.
@MainActor
@Observable
final class BarsLoginPage {
    /// The main frame failed or left the allowed pages; it stays failed until `reload()`.
    private(set) var failed = false
    /// Grows with each `reload()`; the browser loads the sign-in page again when it changes.
    private(set) var generation = 0
    /// WebKit holds the ITMO.ID sign-in the app has, so its cookies may replace the Keychain copy.
    private(set) var restored = false

    func mainFrameFailed() {
        failed = true
    }

    func cookiesRestored() {
        restored = true
    }

    func reload() {
        failed = false
        generation += 1
    }

    /// Starts the sign-in over, on an empty cookie store only if the last account was refused.
    func retry(_ viewModel: BarsLoginViewModel) {
        let clearsCookies = viewModel.uiState.value.retryClearsCookies
        viewModel.retry()
        guard clearsCookies else {
            reload()
            return
        }
        WebKitCookies.dataStore().removeData(
            ofTypes: [WKWebsiteDataTypeCookies],
            modifiedSince: .distantPast
        ) {
            self.reload()
        }
    }
}

/// The sheet's browser, made once per view identity.
private struct BarsLoginWebView: UIViewRepresentable {
    let viewModel: BarsLoginViewModel
    let page: BarsLoginPage

    func makeCoordinator() -> BarsLoginBrowser {
        BarsLoginBrowser(viewModel: viewModel, page: page)
    }

    func makeUIView(context: Context) -> WKWebView {
        context.coordinator.loadIfNeeded()
        return context.coordinator.webView
    }

    func updateUIView(_ webView: WKWebView, context: Context) {
        // Reading the generation here makes SwiftUI call this again on each retry.
        _ = page.generation
        context.coordinator.loadIfNeeded()
    }

    static func dismantleUIView(_ webView: WKWebView, coordinator: BarsLoginBrowser) {
        webView.stopLoading()
        webView.navigationDelegate = nil
    }
}

/// Android's `BarsLoginActivity` browser: https pages only, no new windows, the exact callback handed to the
/// ViewModel and never loaded.
@MainActor
private final class BarsLoginBrowser: NSObject, WKNavigationDelegate {
    let webView: WKWebView
    private let viewModel: BarsLoginViewModel
    private let page: BarsLoginPage
    private var loadedGeneration: Int?

    init(viewModel: BarsLoginViewModel, page: BarsLoginPage) {
        self.viewModel = viewModel
        self.page = page
        let configuration = WKWebViewConfiguration()
        configuration.websiteDataStore = .default()
        configuration.preferences.javaScriptCanOpenWindowsAutomatically = false
        webView = WKWebView(frame: .zero, configuration: configuration)
        super.init()
        webView.navigationDelegate = self
        webView.accessibilityIdentifier = "bars.login.web"
        webView.isOpaque = false
        webView.backgroundColor = .systemBackground
    }

    /// Loads the sign-in page once per `BarsLoginPage.generation`, with the ViewModel's current `state`. The first one
    /// waits for the ITMO.ID sign-in to be restored; a retry finds it still in WebKit or cleared on purpose.
    func loadIfNeeded() {
        guard loadedGeneration != page.generation, !viewModel.uiState.value.completing else { return }
        loadedGeneration = page.generation
        guard let url = URL(string: viewModel.loginUrl) else {
            page.mainFrameFailed()
            return
        }
        guard page.generation == 0 else {
            load(url)
            return
        }
        Task {
            if await WebKitCookies.restoreItmoIdSession() { page.cookiesRestored() }
            guard page.generation == 0 else { return }
            load(url)
        }
    }

    private func load(_ url: URL) {
        webView.stopLoading()
        webView.load(URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData))
    }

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
            decisionHandler(viewModel.isNavigable(url: url) ? .allow : .cancel)
            return
        }
        if viewModel.isCallback(url: url) {
            decisionHandler(.cancel)
            viewModel.complete(url: url)
        } else if viewModel.isNavigable(url: url) {
            decisionHandler(.allow)
        } else {
            decisionHandler(.cancel)
            page.mainFrameFailed()
        }
    }

    func webView(_ webView: WKWebView, didReceiveServerRedirectForProvisionalNavigation navigation: WKNavigation!) {
        guard let url = webView.url?.absoluteString, viewModel.isCallback(url: url) else { return }
        webView.stopLoading()
        viewModel.complete(url: url)
    }

    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
        failed(error)
    }

    func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
        failed(error)
    }

    func webViewWebContentProcessDidTerminate(_ webView: WKWebView) {
        webView.reload()
    }

    private func failed(_ error: Error) {
        let error = error as NSError
        if error.domain == NSURLErrorDomain, error.code == NSURLErrorCancelled { return }
        if error.domain == WKError.errorDomain, error.code == Self.frameLoadInterruptedByPolicyChange { return }
        page.mainFrameFailed()
    }

    /// `WebKitErrorFrameLoadInterruptedByPolicyChange`.
    private static let frameLoadInterruptedByPolicyChange = 102
}
