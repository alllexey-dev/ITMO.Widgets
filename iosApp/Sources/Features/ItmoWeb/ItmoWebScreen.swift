import QuickLook
import Shared
import SwiftUI
import UIKit
import WebKit

/// Android's `ItmoWebScreen`: an official university page (`url` of `AppRoutes.ItmoWeb`) in a `WKWebView`
/// (`ItmoWebBrowser`), pushed on the tab's stack under the native bar. The bar shows the page's title (`ItmoWebTitle`)
/// over the host of the page, `itmo_web_reload` and the `itmo_web_more` menu: back, forward, `itmo_web_external` for
/// the page on screen, `itmo_web_copy_link`, `itmo_web_share` and the `itmo_web_desktop` toggle. A downloaded file opens in Quick Look. The system
/// back button replaces Android's close; the edge swipe inside the page goes back in its history. The demo session
/// never opens it (`ShellGate`).
struct ItmoWebScreen: View {
    @State private var browser: ItmoWebBrowser
    @State private var messages = SocialMessages()
    @Environment(\.openURL) private var openURL

    init(url: String = ItmoWebPolicy.shared.HOME_URL) {
        _browser = State(initialValue: ItmoWebBrowser(url: url))
    }

    var body: some View {
        @Bindable var browser = browser
        ItmoWebContent(load: browser.load, progress: browser.progress, retry: browser.reload) {
            ItmoWebView(browser: browser)
        }
        .navigationTitle(Text(verbatim: browser.title))
        .navigationSubtitle(Text(verbatim: browser.pageURL?.host() ?? ""))
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItemGroup(placement: .primaryAction) {
                Button(action: browser.reload) {
                    AppSymbol.refresh.image
                }
                .accessibilityLabel(Text(verbatim: AppStrings.string("itmo_web_reload")))
                .accessibilityIdentifier("itmoWeb.reload")
                menu
            }
        }
        .quickLookPreview($browser.file)
        .socialMessages(messages)
        .onAppear {
            browser.openExternally = { url in openURL(url) }
            browser.say = { [messages] text in messages.show(text) }
            browser.start()
        }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("itmoWeb.screen")
    }

    private var menu: some View {
        Menu {
            Section {
                item("itmo_web_back", .arrowBack, id: "itmoWeb.back", action: browser.goBack)
                    .disabled(!browser.canGoBack)
                item("itmo_web_forward", .arrowForward, id: "itmoWeb.forward", action: browser.goForward)
                    .disabled(!browser.canGoForward)
            }
            Section {
                item("itmo_web_external", .openInNew, id: "itmoWeb.external") {
                    if let page = browser.pageURL { openURL(page) }
                }
                item("itmo_web_copy_link", .contentCopy, id: "itmoWeb.copyLink") {
                    guard let page = browser.pageURL else { return }
                    UIPasteboard.general.url = page
                    messages.show(AppStrings.string("itmo_web_link_copied"))
                }
                if let page = browser.pageURL {
                    ShareLink(item: page) {
                        label("itmo_web_share", .share)
                    }
                    .accessibilityIdentifier("itmoWeb.share")
                }
            }
            if browser.canSwitchDesktop {
                Section {
                    Toggle(isOn: Binding(get: { browser.desktop }, set: { browser.setDesktop($0) })) {
                        label("itmo_web_desktop", .computer)
                    }
                    .accessibilityIdentifier("itmoWeb.desktop")
                }
            }
        } label: {
            AppSymbol.moreVert.image
        }
        .accessibilityLabel(Text(verbatim: AppStrings.string("itmo_web_more")))
        .accessibilityIdentifier("itmoWeb.more")
    }

    private func item(_ key: String, _ symbol: AppSymbol, id: String, action: @escaping () -> Void) -> some View {
        Button(action: action) { label(key, symbol) }
            .accessibilityIdentifier(id)
    }

    private func label(_ key: String, _ symbol: AppSymbol) -> some View {
        Label {
            Text(verbatim: AppStrings.string(key))
        } icon: {
            symbol.image
        }
    }
}

/// The page around its browser for one `ItmoWebLoad`, without WebKit (snapshot tests pass a stand-in). The
/// progress line keeps its 4 pt while hidden, so the page never jumps; the error covers the browser, which then
/// takes no touches and is hidden from VoiceOver.
struct ItmoWebContent<Browser: View>: View {
    let load: ItmoWebLoad
    var progress: Double = 0
    let retry: () -> Void
    @ViewBuilder let browser: Browser

    var body: some View {
        VStack(spacing: 0) {
            ProgressView(value: min(max(progress, 0), 1))
                .progressViewStyle(.linear)
                .itmoTint()
                .frame(height: Self.lineHeight)
                .opacity(load == .loading ? 1 : 0)
                .accessibilityHidden(load != .loading)
                .accessibilityIdentifier("itmoWeb.loading")
            ZStack {
                browser
                    .opacity(load == .failed ? 0 : 1)
                    .allowsHitTesting(load != .failed)
                    .accessibilityHidden(load == .failed)
                if load == .failed {
                    ItmoErrorView(
                        title: AppStrings.string("itmo_web_error_title"),
                        description: AppStrings.string("itmo_web_error_description"),
                        retry: retry
                    )
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .background(Color(uiColor: .systemBackground))
                    .accessibilityIdentifier("itmoWeb.error")
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .background(Color(uiColor: .systemBackground))
    }

    /// Android's `trackThickness`.
    private static var lineHeight: CGFloat { 4 }
}

/// The browser's `WKWebView` in SwiftUI; the browser owns it for the screen's lifetime.
private struct ItmoWebView: UIViewRepresentable {
    let browser: ItmoWebBrowser

    func makeUIView(context: Context) -> WKWebView {
        browser.webView
    }

    func updateUIView(_ webView: WKWebView, context: Context) {}

    static func dismantleUIView(_ webView: WKWebView, coordinator: ()) {
        webView.stopLoading()
    }
}
