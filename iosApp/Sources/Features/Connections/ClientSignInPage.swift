import Shared
import SwiftUI
import WebKit

/// The official ITMO.ID page for a client (UX spec section 5, step 3), full screen: the inline title
/// (`pair_sign_in_title`) over id.itmo.ru with the close button. The page runs on its own
/// `WKWebsiteDataStore.nonPersistent()`, so the client's sign-in never touches the app's cookies and leaves nothing
/// behind, with the User-Agent the ViewModel chose (nil keeps WebKit's own: the account deletion's sign-in, which is
/// this phone's). Every main-frame navigation goes to `isCallback` first: the callback is the ViewModel's and never
/// loads, it goes to `callback` with the store's `KEYCLOAK_IDENTITY` when asked (`readIdentity`, an `itmo:sso`
/// grant); anything else loads only over https. A new `url` loads in the same page and store: the silent authorize for
/// a further ITMO OIDC client; `busy` covers the page with a spinner between those steps. `identifier` prefixes the
/// accessibility identifiers (`pairing.signIn` for pairing).
struct ClientSignInPage: View {
    let url: String
    let userAgent: String?
    let title: String
    var readIdentity = false
    var busy = false
    var identifier = "pairing.signIn"
    let isCallback: (String) -> Bool
    let callback: (String, String?) -> Void
    let close: () -> Void

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                ClientSignInWebView(
                    url: url,
                    userAgent: userAgent,
                    readIdentity: readIdentity,
                    identifier: identifier,
                    isCallback: isCallback,
                    callback: callback
                )
                    .ignoresSafeArea(edges: .bottom)
                    .overlay {
                        if busy {
                            ItmoLoadingView()
                                .frame(maxWidth: .infinity, maxHeight: .infinity)
                                .background(Color(.systemBackground))
                                .accessibilityIdentifier("\(identifier).progress")
                        }
                    }
            }
            .navigationTitle(Text(verbatim: title))
            .navigationSubtitle(Text(verbatim: AppStrings.string("pair_sign_in_host")))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button(role: .close, action: close)
                        .accessibilityLabel(Text(verbatim: AppStrings.string("common_close")))
                        .accessibilityIdentifier("\(identifier).close")
                }
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier(identifier)
    }
}

extension ClientSignInPage {
    /// The pairing sheet's page for its `SigningIn` state.
    init(
        state: PairingUiStateSigningIn,
        isCallback: @escaping (String) -> Bool,
        callback: @escaping (String, String?) -> Void,
        close: @escaping () -> Void
    ) {
        self.init(
            url: state.url,
            userAgent: state.userAgent,
            title: state.title.resolved,
            readIdentity: state.readIdentity,
            busy: state.busy,
            isCallback: isCallback,
            callback: callback,
            close: close
        )
    }
}

/// The isolated page in SwiftUI: made once, loaded once per step's URL, emptied when it leaves.
private struct ClientSignInWebView: UIViewRepresentable {
    let url: String
    let userAgent: String?
    let readIdentity: Bool
    let identifier: String
    let isCallback: (String) -> Bool
    let callback: (String, String?) -> Void

    func makeCoordinator() -> Coordinator {
        Coordinator(readIdentity: readIdentity, isCallback: isCallback, callback: callback)
    }

    func makeUIView(context: Context) -> WKWebView {
        let configuration = WKWebViewConfiguration()
        configuration.websiteDataStore = .nonPersistent()
        configuration.preferences.javaScriptCanOpenWindowsAutomatically = false
        let page = WKWebView(frame: .zero, configuration: configuration)
        page.customUserAgent = userAgent
        page.navigationDelegate = context.coordinator
        page.accessibilityIdentifier = "\(identifier).web"
        load(url, in: page, coordinator: context.coordinator)
        return page
    }

    func updateUIView(_ page: WKWebView, context: Context) {
        context.coordinator.readIdentity = readIdentity
        context.coordinator.isCallback = isCallback
        context.coordinator.callback = callback
        // The next step of the same sign-in: its silent authorize runs in the same store.
        if context.coordinator.loaded != url { load(url, in: page, coordinator: context.coordinator) }
    }

    private func load(_ url: String, in page: WKWebView, coordinator: Coordinator) {
        coordinator.loaded = url
        if HttpsNavigationPolicy.shared.isNavigable(url: url), let target = URL(string: url) {
            page.load(URLRequest(url: target, cachePolicy: .reloadIgnoringLocalCacheData))
        }
    }

    static func dismantleUIView(_ page: WKWebView, coordinator: Coordinator) {
        page.stopLoading()
        page.navigationDelegate = nil
    }

    @MainActor
    final class Coordinator: NSObject, WKNavigationDelegate {
        var loaded: String?
        var readIdentity: Bool
        var isCallback: (String) -> Bool
        var callback: (String, String?) -> Void

        init(readIdentity: Bool, isCallback: @escaping (String) -> Bool, callback: @escaping (String, String?) -> Void) {
            self.readIdentity = readIdentity
            self.isCallback = isCallback
            self.callback = callback
        }

        /// The callback never loads. `KEYCLOAK_IDENTITY` of id.itmo.ru is read from the page's own store first when
        /// asked; the closure keeps the store alive until it answers. The value is never logged.
        private func catchCallback(_ target: String, in page: WKWebView) {
            guard readIdentity else { return callback(target, nil) }
            let store = page.configuration.websiteDataStore.httpCookieStore
            store.getAllCookies { [callback] cookies in
                let identity = ItmoIdentityCookie.value(in: cookies)
                DispatchQueue.main.async { callback(target, identity) }
            }
        }

        func webView(
            _ webView: WKWebView,
            decidePolicyFor action: WKNavigationAction,
            decisionHandler: @escaping @MainActor (WKNavigationActionPolicy) -> Void
        ) {
            guard let frame = action.targetFrame else {
                // A new window: the page opens none.
                decisionHandler(.cancel)
                return
            }
            guard frame.isMainFrame else {
                decisionHandler(.allow)
                return
            }
            let target = action.request.url?.absoluteString ?? ""
            if isCallback(target) {
                decisionHandler(.cancel)
                catchCallback(target, in: webView)
            } else if !HttpsNavigationPolicy.shared.isNavigable(url: target) {
                decisionHandler(.cancel)
            } else {
                decisionHandler(.allow)
            }
        }
    }
}

/// `KEYCLOAK_IDENTITY` of id.itmo.ru among a store's cookies (`KeycloakIdentityCookie` of the shared code): the exact
/// name on the realm's host, with or without the leading dot of a domain cookie. Never logged.
enum ItmoIdentityCookie {
    static func value(in cookies: [HTTPCookie]) -> String? {
        cookies.first { cookie in
            cookie.name == KeycloakIdentityCookie.shared.NAME
                && cookie.domain.trimmingCharacters(in: CharacterSet(charactersIn: ".")) == KeycloakIdentityCookie.shared.DOMAIN
        }?.value
    }
}
