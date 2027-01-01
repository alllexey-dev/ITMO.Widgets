import Foundation
import Shared
import WebKit

/// WebKit's cookie store as the Kotlin BARS session reads it (`WebKitCookieSource`) and puts the ITMO.ID sign-in back
/// into it (`WebKitCookieTarget`): every cookie of
/// `WKWebsiteDataStore.default()`, the store of the sign-in pages and the hidden BARS view, copied field by field.
/// `ItmoIdCookieExport` keeps only the `id.itmo.ru` ones in the Keychain; nothing here logs a value. Kotlin calls it on
/// the main thread, and WebKit answers there.
enum WebKitCookies {
    // The hosted BARS tests supply a private, in-memory store.
    static var dataStore: () -> WKWebsiteDataStore = { .default() }

    static func all(completion: @escaping ([WebKitCookie]) -> Void) {
        dataStore().httpCookieStore.getAllCookies { cookies in
            completion(cookies.map(copy))
        }
    }

    static func set(_ cookie: WebKitCookie, completion: @escaping () -> Void) {
        guard let restored = httpCookie(cookie) else {
            completion()
            return
        }
        dataStore().httpCookieStore.setCookie(restored, completionHandler: completion)
    }

    /// Built from a `Set-Cookie` line: `HTTPCookie`'s documented properties cannot say `HttpOnly`.
    static func httpCookie(_ cookie: WebKitCookie) -> HTTPCookie? {
        let host = cookie.domain.trimmingCharacters(in: CharacterSet(charactersIn: "."))
        guard let url = URL(string: "https://\(host)/") else { return nil }
        var line = "\(cookie.name)=\(cookie.value); Path=\(cookie.path); HttpOnly; SameSite=None"
        if cookie.secure { line += "; Secure" }
        if cookie.domain.hasPrefix(".") { line += "; Domain=\(host)" }
        if let expires = cookie.expiresAtEpochMillis?.doubleValue {
            line += "; Max-Age=\(max(0, Int(expires / 1000 - Date().timeIntervalSince1970)))"
        }
        return HTTPCookie.cookies(withResponseHeaderFields: ["Set-Cookie": line], for: url).first
    }

    /// Kotlin's `ItmoIdCookieRestore`, before a page that signs in with ITMO.ID's session loads in the default store.
    /// False when the cookies could not be read: the Keychain copy must stay as it is then.
    static func restoreItmoIdSession() async -> Bool {
        guard let restore = IosKoin.shared.get(type: ItmoIdCookieRestore.self) as? ItmoIdCookieRestore else {
            return false
        }
        return (try? await restore.run().boolValue) ?? false
    }

    static func copy(_ cookie: HTTPCookie) -> WebKitCookie {
        WebKitCookie(
            name: cookie.name,
            value: cookie.value,
            domain: cookie.domain,
            path: cookie.path,
            secure: cookie.isSecure,
            expiresAtEpochMillis: cookie.expiresDate.map { KotlinLong(value: Int64($0.timeIntervalSince1970 * 1000)) }
        )
    }
}
