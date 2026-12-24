import Shared
import SwiftUI
import UIKit

/// The year recap (`RecapRoutes.Recap`, docs/features/recap.md) over the shared `RecapViewModel`: it owns the web view
/// of each load, keeps the screen on while it is open and hands the page's files to the share sheet.
struct RecapScreen: View {
    @Environment(\.dismiss) private var dismiss
    @State private var model = ObservableViewModel(RecapViewModel.self, state: \.uiState)
    @State private var browser: RecapBrowser?

    var body: some View {
        RecapContent(
            state: model.state,
            close: { dismiss() },
            retry: { model.viewModel.retry() },
            bars: { model.viewModel.onBars(top: Int32($0), bottom: Int32($1)) }
        ) {
            if let browser { RecapPageView(browser: browser).id(ObjectIdentifier(browser)) }
        }
        .observing(model)
        .onEvents(of: model, \.events) { event in
            switch onEnum(of: event) {
            case let .send(send): browser?.send(send.text)
            case let .share(share): self.share(share.path)
            }
        }
        .onChange(of: model.state.load?.attempt, initial: true) { open(model.state.load) }
        .onAppear { UIApplication.shared.isIdleTimerDisabled = true }
        .onDisappear {
            UIApplication.shared.isIdleTimerDisabled = false
            open(nil)
        }
    }

    private func open(_ load: RecapLoad?) {
        browser?.close()
        guard let load else {
            browser = nil
            return
        }
        let recap = model.viewModel
        browser = RecapBrowser(address: load.url, events: RecapBrowserEvents(
            message: { recap.onMessage(text: $0) },
            address: { recap.onAddress(url: $0) },
            failed: { recap.onLoadFailed(error: $0) },
            gone: { recap.onPageGone() }
        ))
    }

    private func share(_ path: String) {
        guard let presenter = AppPlatform().topViewController() else {
            model.viewModel.onShareClosed(done: false)
            return
        }
        let recap = model.viewModel
        let sheet = UIActivityViewController(activityItems: [URL(fileURLWithPath: path)], applicationActivities: nil)
        // Called once per choice. A choice that came to nothing leaves the sheet open for another or, like a refused
        // access to Photos, closes it a moment later.
        sheet.completionWithItemsHandler = { [weak sheet] activity, completed, _, _ in
            if completed || activity == nil { return recap.onShareClosed(done: completed) }
            Task { @MainActor in
                try? await Task.sleep(for: .seconds(1))
                if sheet?.presentingViewController == nil { recap.onShareClosed(done: false) }
            }
        }
        presenter.present(sheet, animated: true)
    }
}

/// The recap without its view model: the page under a cover of its own night colour until it is drawn, and the close
/// button in the gap the page leaves between its progress line and its title. `bars` gets the heights of the system
/// bars, which the page goes under.
struct RecapContent<Page: View>: View {
    let state: RecapUiState
    var close: () -> Void = {}
    var retry: () -> Void = {}
    var bars: (CGFloat, CGFloat) -> Void = { _, _ in }
    @ViewBuilder let page: () -> Page

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    /// The page's progress line ends 15 points under the status bar and its title starts 54 to 64 points under it.
    private static var closeTop: CGFloat { 14 }

    var body: some View {
        GeometryReader { proxy in
            ZStack(alignment: .topTrailing) {
                Color(uiColor: .recapNight)
                page()
                // Over the page and not instead of it: a web view that is not drawn does not draw its first page either.
                if state.phase != .shown {
                    ZStack {
                        Color(uiColor: .recapNight)
                        cover
                    }
                    .transition(.opacity)
                    .accessibilityIdentifier("recap.cover")
                }
                Button(action: close) {
                    Image(systemName: "xmark")
                        .font(.system(size: 18, weight: .medium))
                        .foregroundStyle(.white.opacity(0.8))
                        .frame(width: ItmoMetrics.touchTarget, height: ItmoMetrics.touchTarget)
                        .contentShape(.rect)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(AppStrings.string("common_close"))
                .accessibilityIdentifier("recap.close")
                .padding(.top, proxy.safeAreaInsets.top + Self.closeTop)
                .padding(.trailing, ItmoSpacing.content)
            }
            .animation(ItmoMotion.animation(0.45, reduceMotion: reduceMotion), value: state.phase == .shown)
            .ignoresSafeArea()
            .onChange(of: proxy.safeAreaInsets, initial: true) { _, insets in bars(insets.top, insets.bottom) }
        }
        .background(Color(uiColor: .recapNight))
        // The page is dark in both appearances of the app.
        .preferredColorScheme(.dark)
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("recap.screen")
    }

    @ViewBuilder private var cover: some View {
        switch state.phase {
        case .opening, .shown: EmptyView()
        case .loading: ItmoLoadingView()
        case .slow: error(AppStrings.string("recap_slow"))
        case .offline: error(AppErrorTextsKt.toUiText(AppErrorNetwork.shared).resolved)
        case .failed: error(AppStrings.string("common_load_error_title"))
        case .outdated: error(AppStrings.string("recap_outdated"))
        }
    }

    private func error(_ title: String) -> some View {
        ItmoErrorView(title: title, retry: retry)
    }
}

extension UIColor {
    /// The night of the page (`RecapParticles.NIGHT`).
    static let recapNight = UIColor(rgb: UInt32(RecapParticles.companion.NIGHT))
}
