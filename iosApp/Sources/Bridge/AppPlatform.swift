import Shared
import UIKit
import WebKit
import WidgetKit

/// The app's `IosPlatform`: what the Kotlin graph needs from UIKit, WidgetKit (reloads, the placed widgets) and
/// WebKit, the BARS session's cookies and hidden view included, pairing's CryptoKit HPKE and LocalAuthentication, and
/// the catalog text from the bundle's string tables. `App.init` passes it to `startKoinIos`; Kotlin calls it on the main thread,
/// except `resolveText`, which any thread may call.
final class AppPlatform: NSObject, IosPlatform {
    func reload(kind: String) {
        WidgetCenter.shared.reloadTimelines(ofKind: kind)
    }

    /// The kind of every placed widget, any family, for the background QR step; nil when WidgetKit gives no list.
    func placedWidgetKinds(completion: @escaping ([String]?) -> Void) {
        WidgetCenter.shared.getCurrentConfigurations { result in
            completion(try? result.get().map(\.kind))
        }
    }

    func topViewController() -> UIViewController? {
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        let scene = scenes.first { $0.activationState == .foregroundActive } ?? scenes.first
        var top = scene?.keyWindow?.rootViewController
        while let presented = top?.presentedViewController {
            top = presented
        }
        return top
    }

    /// WebKit's removal of every website record, on sign-out and before each ITMO.ID sign-in page. Unit tests that
    /// sign out through the app's graph or load that page replace it, and UI tests launch with
    /// `ITMOWidgetsApp.uiTestsArgument`: on a CI simulator the real call also deletes Screen Time web history, which
    /// hangs for minutes.
    static var removeWebsiteData: (@escaping () -> Void) -> Void = { completion in
        WKWebsiteDataStore.default().removeData(
            ofTypes: WKWebsiteDataStore.allWebsiteDataTypes(),
            modifiedSince: .distantPast,
            completionHandler: completion
        )
    }

    func clearWebsiteData(completion: @escaping () -> Void) {
        // The browser's last downloaded file goes with the sites' data.
        ItmoWebFiles.clear()
        Self.removeWebsiteData(completion)
    }

    func webKitCookies(completion: @escaping ([WebKitCookie]) -> Void) {
        WebKitCookies.all(completion: completion)
    }

    func setWebKitCookie(cookie: WebKitCookie, completion: @escaping () -> Void) {
        WebKitCookies.set(cookie, completion: completion)
    }

    func loadHiddenBarsPage(
        url: String,
        navigation: BarsWebNavigation,
        completion: @escaping (any BarsWebAnswer) -> Void
    ) -> any BarsWebLoad {
        HiddenBarsBrowser.load(url: url, step: navigation.step(url:), completion: completion)
    }

    func hpkeSeal(recipientPublicKey: Data, info: Data, plaintext: Data) -> Data? {
        try? PairingHpke.seal(recipientPublicKey: recipientPublicKey, info: info, plaintext: plaintext)
    }

    func canUnlockDevice() -> Bool {
        DeviceUnlocker.canUnlock()
    }

    func unlockDevice(reason: String, completion: @escaping (KotlinBoolean) -> Void) {
        DeviceUnlocker.unlock(reason: reason) { completion(KotlinBoolean(bool: $0)) }
    }

    func resolveText(text: UiText) -> String {
        text.resolved
    }
}
