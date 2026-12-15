import Foundation
import WidgetKit

/// What the QR widget shows at one moment.
enum QrWidgetContent: Equatable {
    /// No session file: signed out, or a build without an App Group container.
    case signedOut
    /// The pass behind the spoiler; a tap reveals it (`RevealQrIntent`).
    case spoiler
    /// The pass itself: `matrix` rows from the top, `true` dark; `demo` marks the demo session's code.
    case revealed(matrix: [[Bool]], demo: Bool)
    /// Signed in, but the app has loaded no pass yet; a tap opens the QR pass in the app.
    case noPass
}

struct QrWidgetEntry: TimelineEntry, Equatable {
    let date: Date
    let content: QrWidgetContent
    /// The options the pass was written with: the colours, and how the code appears after the spoiler.
    var appearance: QrWidgetAppearance = .standard
    var themeMode: WidgetThemeMode = .system
    /// The user's own spoiler image (`QrSpoilerImage`), drawn instead of the noise in full colour; nil draws the noise.
    var spoilerImage: QrSpoilerImage?
}

/// The QR widget's timeline from its App Group files. The last pass shows at any age, as on Android: the app keeps the
/// file on its last pass, and the pass's own validity is ITMO's, unknown here. Swift computes no time of its own: the
/// reveal's end comes from `QrWidgetReveal`; WidgetKit only switches between the entries.
enum QrWidgetTimeline {
    /// The widget asks for a new timeline at least this often, Android's widget update period. Every new pass
    /// reloads it sooner (`QrPassSnapshotWriter`).
    static let refreshInterval: TimeInterval = 60 * 60

    /// The entries from `now`: the current state, then the moment the reveal ends.
    static func entries(
        now: Date, session: SessionFile?, pass: QrPassSnapshot?, reveal: QrWidgetReveal?,
        themeMode: WidgetThemeMode = .system, spoilerImage: QrSpoilerImage? = nil
    ) -> [QrWidgetEntry] {
        guard session != nil else { return [QrWidgetEntry(date: now, content: .signedOut, themeMode: themeMode)] }
        guard let pass else { return [QrWidgetEntry(date: now, content: .noPass, themeMode: themeMode)] }

        func entry(_ date: Date, _ content: QrWidgetContent) -> QrWidgetEntry {
            QrWidgetEntry(
                date: date, content: content, appearance: pass.appearance, themeMode: themeMode,
                spoilerImage: pass.appearance.spoiler ? spoilerImage : nil
            )
        }
        let code = QrWidgetContent.revealed(matrix: pass.matrix, demo: pass.demo)
        if !pass.appearance.spoiler {
            return [entry(now, code)]
        }
        if let revealedUntil = reveal?.revealedUntil, revealedUntil > now {
            return [entry(now, code), entry(revealedUntil, .spoiler)]
        }
        return [entry(now, .spoiler)]
    }

    static func timeline(
        now: Date, session: SessionFile?, pass: QrPassSnapshot?, reveal: QrWidgetReveal?,
        themeMode: WidgetThemeMode = .system, spoilerImage: QrSpoilerImage? = nil
    ) -> Timeline<QrWidgetEntry> {
        Timeline(
            entries: entries(
                now: now, session: session, pass: pass, reveal: reveal, themeMode: themeMode, spoilerImage: spoilerImage
            ),
            policy: .after(now.addingTimeInterval(refreshInterval))
        )
    }
}
