import SwiftUI
import WidgetKit

/// The home-screen pass (`settings_widget_pass_title`): small, medium and large, as Android's widget resizes; the
/// square code is centred and scaled to the tile's height in the wide medium tile. One configuration for every placed
/// widget, because Android keeps the widget options global and they reach the extension in the pass snapshot, not
/// through `AppIntentConfiguration`.
struct QrWidget: Widget {
    /// A stable identifier (`StableIdentifiersTests`): placed widgets keep it, and the app reloads it by this name.
    static let kind = "dev.alllexey.itmowidgets.widget.qr"

    /// Where a tap outside the spoiler button goes: the QR pass above home (`RouteURL`, id `qr_pass`).
    static let passURL = URL(string: "itmowidgets://route/qr_pass")!

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: Self.kind, provider: QrWidgetProvider()) { entry in
            QrWidgetView(entry: entry)
        }
        .configurationDisplayName(Text(.StringsSettings.settingsWidgetPassTitle))
        .description(Text(.widgetQrCodeDescription))
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
        .contentMarginsDisabled()
    }
}

/// Reads the family WidgetKit renders in; the entry view takes it as a value, so the gallery and the tests can set it.
private struct QrWidgetView: View {
    let entry: QrWidgetEntry

    @Environment(\.widgetFamily) private var family

    var body: some View {
        QrWidgetEntryView(entry: entry, family: family)
    }
}

/// Reads the App Group files on every request; it links no Kotlin and makes no network call.
struct QrWidgetProvider: TimelineProvider {
    func placeholder(in context: Context) -> QrWidgetEntry {
        QrWidgetEntry(
            date: Date(), content: .spoiler,
            themeMode: WidgetThemeMode.read(fromContainer: AppGroupSnapshot.container())
        )
    }

    /// The gallery shows the spoiler (the user's own image, if one is set), never a real code.
    func getSnapshot(in context: Context, completion: @escaping (QrWidgetEntry) -> Void) {
        if context.isPreview {
            var entry = placeholder(in: context)
            entry.spoilerImage = QrSpoilerImage.read(fromContainer: AppGroupSnapshot.container())
            completion(entry)
        } else {
            completion(timeline(now: Date()).entries.first ?? placeholder(in: context))
        }
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<QrWidgetEntry>) -> Void) {
        completion(timeline(now: Date()))
    }

    private func timeline(now: Date) -> Timeline<QrWidgetEntry> {
        let container = AppGroupSnapshot.container()
        let pass = QrPassSnapshot.read(fromContainer: container)
        return QrWidgetTimeline.timeline(
            now: now,
            session: SessionFile.read(fromContainer: container),
            pass: pass,
            reveal: QrWidgetReveal.read(fromContainer: container),
            themeMode: WidgetThemeMode.read(fromContainer: container),
            // The image is decoded only while the spoiler is on.
            spoilerImage: pass?.appearance.spoiler == true ? QrSpoilerImage.read(fromContainer: container) : nil
        )
    }
}
