import Shared
import XCTest
@testable import ITMOWidgets

/// What the recap says when its page did not open. Without WebKit: the first page of a cold simulator is slow
/// (docs/testing.md).
@MainActor
final class RecapBrowserTests: XCTestCase {
    func testNoConnectionAndARefusedServerAreToldApart() {
        let cases: [(Int, RecapLoadError?)] = [
            (NSURLErrorNotConnectedToInternet, .offline),
            (NSURLErrorCannotConnectToHost, .offline),
            (NSURLErrorTimedOut, .offline),
            (NSURLErrorServerCertificateUntrusted, .broken),
            (NSURLErrorAppTransportSecurityRequiresSecureConnection, .broken),
            (NSURLErrorCancelled, nil),
        ]
        for (code, expected) in cases {
            XCTAssertEqual(RecapBrowser.reason(NSError(domain: NSURLErrorDomain, code: code)), expected, "\(code)")
        }
        XCTAssertNil(RecapBrowser.reason(NSError(domain: "WebKitErrorDomain", code: 102)), "the browser refused it itself")
    }
}
