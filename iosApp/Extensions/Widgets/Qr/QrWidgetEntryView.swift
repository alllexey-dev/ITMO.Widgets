import SwiftUI
import WidgetKit

/// One entry of the QR widget in `family`. The whole tile is one surface, as Android's widget bitmap is: the code and
/// the spoiler take the QR widget options (`QrWidgetStyle`), dark on light in both themes (turnstile scanners read
/// nothing else); the other states use the selected appearance. A tap outside the spoiler button opens the QR pass in the app
/// (`QrWidget.passURL`).
///
/// Every family draws the same states: the code and the spoiler are a square centred in the tile and scaled to its
/// shorter side, so the wide medium tile keeps the tile's background on both sides, as Android's resized widget
/// does; nothing is added beside it. The large tile draws the symbols and captions bigger.
///
/// The spoiler is the user's own image (`QrSpoilerImage`) when one is set, in full colour only: on the tinted and clear
/// home screens the system keeps only each pixel's alpha, which would turn the opaque photo into a flat plate, so the
/// noise plate is drawn there instead (docs/ios.md, Widgets).
///
/// Degradations against Android: the reveal fades instead of the circle (WidgetKit animates only between entries).
struct QrWidgetEntryView: View {
    let entry: QrWidgetEntry
    let family: WidgetFamily

    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.widgetRenderingMode) private var renderingMode
    @Environment(\.paintsWidgetTile) private var paintsTile

    var body: some View {
        content
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background(paintsTile && style.fullColor ? tile.background : .clear)
            .containerBackground(for: .widget) { tile.background }
            .widgetURL(QrWidget.passURL)
    }

    @ViewBuilder
    private var content: some View {
        switch entry.content {
        case .signedOut:
            message(symbol: .qrCode, text: Text(.scheduleWidgetSignedOut))
        case .spoiler:
            Button(intent: RevealQrIntent()) { spoiler }
                .buttonStyle(.plain)
                .transition(style.revealTransition.transition)
        case let .revealed(matrix, demo):
            code(matrix, demo: demo)
                .transition(style.revealTransition.transition)
        case .noPass:
            message(symbol: .refresh, text: Text(.iosWidgetQrNoPass))
        }
    }

    /// The pass under its spoiler: the user's image or noise in the code's colours and in its place (`QrNoise`), as
    /// Android draws it; a tap reveals the code.
    private var spoiler: some View {
        spoilerCover
            .padding(Layout.codePadding)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .contentShape(Rectangle())
            .accessibilityElement()
            .accessibilityLabel(Text(.StringsSettings.settingsWidgetPassTitle))
            .accessibilityHint(Text(.iosWidgetQrReveal))
    }

    /// The user's image in the code's square (the PNG has its own rounded corners), or random modules drawn as the
    /// code is, seeded with the entry's hour: the same on every render of the entry.
    @ViewBuilder
    private var spoilerCover: some View {
        if style.fullColor, let custom = entry.spoilerImage {
            Image(uiImage: custom.image)
                .resizable()
                .interpolation(.high)
                .aspectRatio(1, contentMode: .fit)
        } else {
            modules(QrNoise.matrix(seed: QrNoise.seed(at: entry.date)))
                .aspectRatio(1, contentMode: .fit)
        }
    }

    private func code(_ matrix: [[Bool]], demo: Bool) -> some View {
        VStack(spacing: Layout.captionPadding / 2) {
            modules(matrix)
                .aspectRatio(1, contentMode: .fit)
                .accessibilityElement()
                .accessibilityLabel(Text(.widgetQrCodeDescription))
            if demo {
                caption(Text(.StringsAuth.demoEntered))
            }
        }
        .padding(Layout.codePadding)
    }

    /// The code or the spoiler's noise; on a tinted or clear home screen the modules are holes in a light plate.
    @ViewBuilder
    private func modules(_ matrix: [[Bool]]) -> some View {
        if style.fullColor {
            QrModulesShape(matrix: matrix).fill(tile.foreground)
        } else {
            QrPlateShape(matrix: matrix).fill(Color.white, style: FillStyle(eoFill: true))
        }
    }

    private func message(symbol: AppSymbol, text: Text) -> some View {
        VStack(spacing: Layout.captionPadding) {
            Image(systemName: symbol.systemName)
                .font(large ? .largeTitle : .title2)
                .foregroundStyle(style.foreground)
                .accessibilityHidden(true)
            caption(text)
        }
        .padding(Layout.codePadding)
        .accessibilityElement(children: .combine)
    }

    private func caption(_ text: Text) -> some View {
        text
            .font((large ? Font.body : .caption).weight(.semibold))
            .foregroundStyle(style.foreground)
            .multilineTextAlignment(.center)
            .lineLimit(3)
            .minimumScaleFactor(0.8)
            .dynamicTypeSize(...DynamicTypeSize.xxxLarge)
    }

    /// The large tile is twice the small one's height: its symbols and captions grow, the code fills it anyway.
    private var large: Bool {
        family == .systemLarge
    }

    private var style: QrWidgetStyle {
        let fullColor = renderingMode == .fullColor
        let scheme = fullColor ? entry.themeMode.colorScheme ?? colorScheme : colorScheme
        return QrWidgetStyle(entry: entry, dark: scheme == .dark, fullColor: fullColor)
    }

    private var tile: QrWidgetTile {
        style.tile
    }

    private enum Layout {
        /// Around the code: Android's 8 dp widget padding plus the code's quiet zone.
        static let codePadding: CGFloat = 14
        static let captionPadding: CGFloat = 8
    }
}
