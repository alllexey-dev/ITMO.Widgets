@testable import ITMOWidgets
import Security
import Shared
import WebKit
import XCTest

/// The BARS session on iOS inside the app's entitlements and its started graph: WebKit's ITMO.ID
/// cookies copied to the Keychain and replayed as the `Cookie` header of the authorization URL, a callback with
/// another `state` rejected, one `BarsClient` in the graph, and sign-out emptying the BARS item and the cookie copy.
/// Every value is synthetic; no test reaches the network.
@MainActor
final class BarsSessionTests: XCTestCase {
    private let service = "dev.alllexey.itmowidgets"
    private let barsItem = "bars_tokens.enc"
    private let cookieItem = KeychainItmoIdCookies.companion.ITEM

    override func tearDown() async throws {
        IosSecureStore.shared.keychain().delete(name: cookieItem)
        IosSecureStore.shared.keychain().delete(name: barsItem)
        try await super.tearDown()
    }

    func testTheWebKitCookiesReachTheKeychainAndTheReplayHeader() async throws {
        // Keep real sign-in cookies out of the test and avoid WebKit's disk flush on a busy CI simulator.
        let websiteData = WKWebsiteDataStore.nonPersistent()
        let previous = WebKitCookies.dataStore
        defer { WebKitCookies.dataStore = previous }
        WebKitCookies.dataStore = { websiteData }
        let store = websiteData.httpCookieStore
        await store.setCookie(try cookie("KEYCLOAK_IDENTITY", "synthetic-identity", domain: "id.itmo.ru",
                                         path: "/auth/realms/itmo/"))
        await store.setCookie(try cookie("KEYCLOAK_SESSION", "synthetic-session", domain: ".id.itmo.ru",
                                         path: "/auth/realms/itmo/"))
        await store.setCookie(try cookie("_ym_uid", "synthetic-metrica", domain: ".itmo.ru", path: "/"))

        try await graph(ItmoIdCookieExport.self).run()

        let item = try XCTUnwrap(itemValue(account: cookieItem), "no Keychain item \(cookieItem)")
        XCTAssertTrue(item.contains("KEYCLOAK_IDENTITY"))
        XCTAssertTrue(item.contains("KEYCLOAK_SESSION"))
        XCTAssertFalse(item.contains("_ym_uid"), "only id.itmo.ru cookies are copied")

        let url = repository().loginUrl(state: "synthetic-state")
        XCTAssertTrue(url.hasPrefix("https://id.itmo.ru/"))
        let header = try await graph(KeychainItmoIdCookies.self).cookieHeader(url: url)
        XCTAssertEqual(
            Set(try XCTUnwrap(header).components(separatedBy: "; ")),
            ["KEYCLOAK_IDENTITY=synthetic-identity", "KEYCLOAK_SESSION=synthetic-session"]
        )
        let elsewhere = try await graph(KeychainItmoIdCookies.self).cookieHeader(url: "https://bars.itmo.ru/rest/login")
        XCTAssertNil(elsewhere, "the copy goes to ITMO.ID only")
    }

    /// WebKit forgets the session cookie of a sign-in without `Запомнить меня` with the app's process; a new store
    /// stands for the next launch.
    func testTheSignInWebKitForgotIsRestoredFromTheKeychain() async throws {
        let relaunched = WKWebsiteDataStore.nonPersistent()
        let previous = WebKitCookies.dataStore
        defer { WebKitCookies.dataStore = previous }
        WebKitCookies.dataStore = { relaunched }
        try await graph(KeychainItmoIdCookies.self).replaceFromWebKit(cookies: [
            WebKitCookie(name: "KEYCLOAK_IDENTITY", value: "synthetic-identity", domain: "id.itmo.ru",
                         path: "/auth/realms/itmo/", secure: true, expiresAtEpochMillis: nil),
        ])

        let restored = await WebKitCookies.restoreItmoIdSession()

        XCTAssertTrue(restored)
        let cookies = await relaunched.httpCookieStore.allCookies()
        let cookie = try XCTUnwrap(cookies.first)
        XCTAssertEqual(cookies.count, 1)
        XCTAssertEqual(cookie.name, "KEYCLOAK_IDENTITY")
        XCTAssertEqual(cookie.value, "synthetic-identity")
        XCTAssertEqual(cookie.domain, "id.itmo.ru")
        XCTAssertEqual(cookie.path, "/auth/realms/itmo/")
        XCTAssertTrue(cookie.isSecure)
        XCTAssertTrue(cookie.isHTTPOnly)
        XCTAssertTrue(cookie.isSessionOnly)
    }

    func testACallbackWithAnotherStateIsRejected() async throws {
        let callback = "https://bars.itmo.ru/rest/login?state=another-state&code=synthetic-code"

        let result = try await repository().completeLogin(callbackUrl: callback, expectedState: "synthetic-state")
        let failure = try XCTUnwrap(result as? AppResultFailure)
        XCTAssertTrue(failure.error is AppErrorUnauthorized)

        // The sheet's ViewModel, as BarsLoginSheet resolves it: a fresh state per sheet, the callback accepted only
        // with it.
        let model = ObservableViewModel<BarsLoginViewModel, BarsLoginUiState>(state: \.uiState) { store in
            store.resolve(type: BarsLoginViewModel.self, parameters: BarsLoginParameters.shared.fresh())
                as! BarsLoginViewModel
        }
        let other = ObservableViewModel<BarsLoginViewModel, BarsLoginUiState>(state: \.uiState) { store in
            store.resolve(type: BarsLoginViewModel.self, parameters: BarsLoginParameters.shared.fresh())
                as! BarsLoginViewModel
        }
        XCTAssertNotEqual(model.viewModel.loginUrl, other.viewModel.loginUrl)
        XCTAssertTrue(model.viewModel.isCallback(url: callback))
        model.viewModel.complete(url: callback)
        await waitUntil { model.viewModel.uiState.value.error != nil }
        XCTAssertTrue(model.viewModel.uiState.value.error is AppErrorUnauthorized)
        XCTAssertFalse(model.viewModel.uiState.value.completing)
    }

    func testARetryAfterAPageThatDidNotOpenKeepsTheItmoIdSession() async throws {
        let store = try await signedInStore()
        let page = BarsLoginPage()
        page.mainFrameFailed()

        page.retry(loginModel().viewModel)
        await waitUntil { page.generation == 1 }

        XCTAssertFalse(page.failed)
        let cookies = await store.httpCookieStore.allCookies()
        XCTAssertEqual(cookies.map(\.name), ["KEYCLOAK_IDENTITY"])
    }

    func testARetryAfterARefusedSignInForgetsTheItmoIdSession() async throws {
        let store = try await signedInStore()
        let page = BarsLoginPage()
        let model = loginModel()
        model.viewModel.complete(url: "https://bars.itmo.ru/rest/login?state=another-state&code=synthetic-code")
        await waitUntil { model.viewModel.uiState.value.error != nil }

        page.retry(model.viewModel)
        await waitUntil { page.generation == 1 }

        XCTAssertNil(model.viewModel.uiState.value.error)
        let cookies = await store.httpCookieStore.allCookies()
        XCTAssertTrue(cookies.isEmpty)
    }

    func testAFormEndsTheHiddenRenewalAsASignIn() {
        let answer = hiddenAnswer { browser, web in browser.webView(web, didFinish: nil) }

        XCTAssertTrue(answer is BarsWebAnswerSignInRequired)
    }

    func testAFailedLoadOfTheHiddenRenewalIsANetworkFailure() {
        for code in [NSURLErrorNotConnectedToInternet, NSURLErrorTimedOut, NSURLErrorServerCertificateUntrusted] {
            let answer = hiddenAnswer { browser, web in
                browser.webView(web, didFailProvisionalNavigation: nil, withError: NSError(domain: NSURLErrorDomain, code: code))
            }

            XCTAssertTrue((answer as? BarsWebAnswerFailed)?.error is AppErrorNetwork, "\(code)")
        }
    }

    func testAnHttpErrorOfTheHiddenRenewalIsNotTheForm() throws {
        let unavailable = try response(status: 503)
        var policy: WKNavigationResponsePolicy?
        let answer = hiddenAnswer { browser, web in
            policy = browser.policy(for: unavailable, isMainFrame: true)
            browser.webView(web, didFinish: nil)
        }

        XCTAssertEqual(policy, .cancel)
        XCTAssertTrue((answer as? BarsWebAnswerFailed)?.error is AppErrorUnknown)
    }

    func testAPageOfTheHiddenRenewalLoadsWithABrokenFrame() throws {
        let page = try response(status: 200)
        let missing = try response(status: 404)
        let answer = hiddenAnswer { browser, _ in
            XCTAssertEqual(browser.policy(for: page, isMainFrame: true), .allow)
            XCTAssertEqual(browser.policy(for: missing, isMainFrame: false), .allow)
        }

        XCTAssertNil(answer)
    }

    func testTheGraphHoldsOneBarsClientAndTheIosPorts() throws {
        XCTAssertTrue(try graph(BarsClient.self) === graph(BarsClient.self))
        XCTAssertTrue(try graph(OwnerBoundBarsStorage.self) === graph(OwnerBoundBarsStorage.self))
        XCTAssertTrue(try graph(BarsTokenStore.self) === graph(BarsTokenStore.self))
        XCTAssertTrue(IosKoin.shared.get(protocol: BarsSilentLogin.self) is WebViewBarsSilentLogin)
        let cookies = try graph(KeychainItmoIdCookies.self)
        XCTAssertTrue(IosKoin.shared.get(protocol: ItmoIdCookies.self) as AnyObject === cookies)
    }

    func testSignOutEmptiesTheBarsItemAndTheCookieCopy() async throws {
        try await graph(BarsTokenStore.self).install(owner: 123456, header: "Bearer synthetic-bars-header")
        try await graph(KeychainItmoIdCookies.self).replaceFromWebKit(cookies: [
            WebKitCookie(name: "KEYCLOAK_IDENTITY", value: "synthetic-identity", domain: "id.itmo.ru", path: "/",
                         secure: true, expiresAtEpochMillis: nil),
        ])
        XCTAssertNotNil(itemValue(account: barsItem))
        XCTAssertNotNil(itemValue(account: cookieItem))

        // The app graph's BARS cleaner, then the core's (the Keychain, the App Group, WebKit), as sign-out runs them.
        // WebKit's removal is counted only (FakeCoreHost).
        try await graph(BarsPreferenceRepositoryImpl.self).clearSessionData()
        XCTAssertNil(itemValue(account: barsItem))
        let host = FakeCoreHost()
        let core = IosCoreGraph(host: host)
        defer { core.close() }
        for cleaner in core.sessionDataCleaners {
            try await cleaner.clearSessionData()
        }

        XCTAssertNil(itemValue(account: barsItem))
        XCTAssertNil(itemValue(account: cookieItem))
        XCTAssertEqual(host.websiteDataClears, 1)
    }

    // MARK: Helpers

    /// What a hidden load answers to `events`; the load itself is an empty page, cancelled before it opens.
    private func hiddenAnswer(_ events: (HiddenBarsBrowser, WKWebView) -> Void) -> (any BarsWebAnswer)? {
        var answer: (any BarsWebAnswer)?
        let browser = HiddenBarsBrowser.load(url: "about:blank", step: { _ in .allow }, completion: { answer = $0 })
        events(browser, WKWebView())
        browser.cancel()
        return answer
    }

    private func response(status: Int) throws -> HTTPURLResponse {
        let url = try XCTUnwrap(URL(string: "https://id.itmo.ru/"))
        return try XCTUnwrap(HTTPURLResponse(url: url, statusCode: status, httpVersion: nil, headerFields: nil))
    }

    private func loginModel() -> ObservableViewModel<BarsLoginViewModel, BarsLoginUiState> {
        ObservableViewModel(state: \.uiState) { store in
            store.resolve(type: BarsLoginViewModel.self, parameters: BarsLoginParameters.shared.fresh())
                as! BarsLoginViewModel
        }
    }

    /// An in-memory WebKit store with a synthetic ITMO.ID sign-in, in place of the default one until the test ends.
    private func signedInStore() async throws -> WKWebsiteDataStore {
        let store = WKWebsiteDataStore.nonPersistent()
        let previous = WebKitCookies.dataStore
        addTeardownBlock { @MainActor in WebKitCookies.dataStore = previous }
        WebKitCookies.dataStore = { store }
        await store.httpCookieStore.setCookie(try cookie("KEYCLOAK_IDENTITY", "synthetic-identity",
                                                         domain: "id.itmo.ru", path: "/auth/realms/itmo/"))
        return store
    }

    private func graph<T: AnyObject>(_ type: T.Type) throws -> T {
        try XCTUnwrap(IosKoin.shared.get(type: type) as? T, "Koin resolved no \(T.self)")
    }

    private func repository() -> BarsSessionRepository {
        IosKoin.shared.get(protocol: BarsSessionRepository.self) as! BarsSessionRepository
    }

    private func cookie(_ name: String, _ value: String, domain: String, path: String) throws -> HTTPCookie {
        try XCTUnwrap(HTTPCookie(properties: [
            .domain: domain,
            .path: path,
            .name: name,
            .value: value,
            .secure: "TRUE",
            .expires: Date().addingTimeInterval(86_400),
        ]))
    }

    private func itemValue(account: String) -> String? {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne,
        ]
        var result: CFTypeRef?
        guard SecItemCopyMatching(query as CFDictionary, &result) == errSecSuccess,
              let data = result as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }

    private func waitUntil(timeout: TimeInterval = 5, _ condition: () -> Bool) async {
        let deadline = Date().addingTimeInterval(timeout)
        while !condition(), Date() < deadline {
            try? await Task.sleep(for: .milliseconds(10))
        }
        XCTAssertTrue(condition(), "the condition did not hold within \(timeout) s")
    }
}
