import SwiftUI
import WidgetKit

extension WidgetThemeMode {
    var colorScheme: ColorScheme? {
        switch self {
        case .system: nil
        case .light: .light
        case .dark: .dark
        }
    }
}

/// A theme override applies to the widget content only. The system owns the picker and its tinted/clear styles.
private struct WidgetTheme: ViewModifier {
    let mode: WidgetThemeMode
    @Environment(\.widgetRenderingMode) private var renderingMode

    func body(content: Content) -> some View {
        if renderingMode == .fullColor, let scheme = mode.colorScheme {
            content.environment(\.colorScheme, scheme)
        } else {
            content
        }
    }
}

extension View {
    func widgetTheme(_ mode: WidgetThemeMode) -> some View {
        modifier(WidgetTheme(mode: mode))
    }
}

/// The surface colours of every widget but the QR code: the brand scheme's roles, or the app's `palette` while the
/// widgets follow its theme (`settings_widgets_theme_title`). Each follows the widget's light or dark appearance; the
/// entry views put them into the environment.
///
/// Outside full colour (`widgetRenderingMode` accented on the tinted and clear home screens, vibrant on the Lock
/// Screen and on a Mac desktop behind another window) the system drops the hues and keeps only how strong each pixel
/// is, so the colours here become `monochrome`: white at different opacities. Text and glyphs stay opaque and every
/// filled shape under them is a faint wash, so no shape turns into a plate as strong as the text drawn on it.
struct WidgetColors {
    let background: Color
    /// A lesson block, a booking row, the ring's track.
    let block: Color
    /// The current lesson and the next-lesson hero.
    let hero: Color
    let onHero: Color
    let primaryText: Color
    let secondaryText: Color
    let accent: Color
    /// The theme's tertiary role: the ring's visits and the second accent.
    let tertiary: Color
    /// The colours no theme changes: a changed room and a queue, a booking and the reached credit, the now line and
    /// a cancelled lesson.
    let warning: Color
    let success: Color
    let error: Color
    /// The now chip of the day widget and its time.
    let nowChip: Color
    let onNowChip: Color
    /// Whether the system shows these colours as they are (`WidgetRenderingMode.fullColor`).
    let fullColor: Bool

    init(palette: WidgetPalette?, renderingMode: WidgetRenderingMode = .fullColor) {
        fullColor = renderingMode == .fullColor
        guard fullColor else {
            // The background stays the theme's: it is the container background, which the system removes or
            // replaces outside full colour.
            background = palette.map { Color(light: $0.light.surface, dark: $0.dark.surface) } ?? ItmoColor.surface
            block = Self.ink.opacity(0.14)
            hero = Self.ink.opacity(0.3)
            onHero = Self.ink
            primaryText = Self.ink
            secondaryText = Self.ink.opacity(0.72)
            accent = Self.ink
            tertiary = Self.ink.opacity(0.55)
            warning = Self.ink
            success = Self.ink
            error = Self.ink
            nowChip = Self.ink.opacity(0.3)
            onNowChip = Self.ink
            return
        }
        warning = ItmoColor.warning
        success = ItmoColor.success
        error = ItmoColor.error
        nowChip = ItmoColor.error
        onNowChip = ItmoColor.onError
        guard let palette else {
            background = ItmoColor.surface
            block = ItmoColor.surfaceContainerHigh
            hero = ItmoColor.primaryContainer
            onHero = ItmoColor.onPrimaryContainer
            primaryText = ItmoColor.onSurface
            secondaryText = ItmoColor.onSurfaceVariant
            accent = ItmoColor.primary
            tertiary = ItmoColor.tertiary
            return
        }
        func color(_ role: KeyPath<WidgetColorRoles, UInt32>) -> Color {
            Color(light: palette.light[keyPath: role], dark: palette.dark[keyPath: role])
        }
        background = color(\.surface)
        block = color(\.surfaceContainerHigh)
        hero = color(\.primaryContainer)
        onHero = color(\.onPrimaryContainer)
        primaryText = color(\.onSurface)
        secondaryText = color(\.onSurfaceVariant)
        accent = color(\.primary)
        tertiary = color(\.tertiary)
    }

    /// The one colour outside full colour. The system replaces it anyway (white on the tinted and clear home screens,
    /// its vibrant tint elsewhere) and reads only the alpha and, in vibrant, the brightness: white is the brightest.
    private static let ink = Color.white

    /// `lessonTypeColorRes` of Android: the type bar of a lesson; outside full colour every type is the text's ink,
    /// as the type's name says it beside the bar.
    func type(_ typeId: Int) -> Color {
        fullColor ? Self.fullColorType(typeId) : primaryText
    }

    /// A type chip's text and wash: the type's colour mixed towards the text in the widget's appearance over a wash
    /// of it, or the text's ink over a faint wash outside full colour.
    func typeChip(_ typeId: Int, dark: Bool) -> (ink: Color, wash: Color) {
        guard fullColor else { return (primaryText, Self.ink.opacity(0.2)) }
        let type = Self.fullColorType(typeId)
        return (dark ? type.mix(with: .white, by: 0.5) : type.mix(with: .black, by: 0.45), type.opacity(0.28))
    }

    private static func fullColorType(_ typeId: Int) -> Color {
        switch typeId {
        case -1: ItmoColor.lessonTypeFree
        case 1: ItmoColor.lessonTypeLecture
        case 2: ItmoColor.lessonTypeLab
        case 3: ItmoColor.lessonTypePractice
        case 4...9: ItmoColor.lessonTypeAssessment
        case 10: ItmoColor.lessonTypeConsultation
        case 11: ItmoColor.lessonTypeSport
        default: ItmoColor.lessonTypeDefault
        }
    }
}

private struct WidgetColorsKey: EnvironmentKey {
    static let defaultValue = WidgetColors(palette: nil)
}

private struct WidgetTextScaleKey: EnvironmentKey {
    static let defaultValue = 1.0
}

extension EnvironmentValues {
    /// The colours of the entry being drawn.
    var widgetColors: WidgetColors {
        get { self[WidgetColorsKey.self] }
        set { self[WidgetColorsKey.self] = newValue }
    }

    /// The widget's text size option (`LessonTextSize.scale`) on top of Dynamic Type.
    var widgetTextScale: Double {
        get { self[WidgetTextScaleKey.self] }
        set { self[WidgetTextScaleKey.self] = newValue }
    }
}

/// A widget font: `size` points at the default text size, grown by Dynamic Type and the widget's text size option.
private struct WidgetFont: ViewModifier {
    let size: CGFloat
    let weight: Font.Weight
    let design: Font.Design
    let monospacedDigits: Bool

    @ScaledMetric(relativeTo: .body) private var unit: CGFloat = 1
    @Environment(\.widgetTextScale) private var scale

    func body(content: Content) -> some View {
        let font = Font.system(size: size * unit * scale, weight: weight, design: design)
        content.font(monospacedDigits ? font.monospacedDigit() : font)
    }
}

extension View {
    func widgetFont(
        _ size: CGFloat, weight: Font.Weight = .regular, design: Font.Design = .default, monospacedDigits: Bool = false
    ) -> some View {
        modifier(WidgetFont(size: size, weight: weight, design: design, monospacedDigits: monospacedDigits))
    }

    /// The widget's own tile: WidgetKit's container background, which the system draws edge to edge (and removes in
    /// StandBy and the tinted and clear styles); painted under the view too only where a host asks for it
    /// (`paintsWidgetTile`) and only in full colour, where the system shows it.
    func widgetTile(_ color: Color) -> some View {
        modifier(WidgetTile(color: color))
    }
}

extension EnvironmentValues {
    /// Whether an entry view paints its tile under its content: only outside WidgetKit (the app's gallery, snapshot
    /// tests), which ignores `containerBackground`. In a widget a second fill would sit inside the content margins
    /// as a rectangle with its own corners on top of the system's background.
    @Entry var paintsWidgetTile = false
}

private struct WidgetTile: ViewModifier {
    let color: Color

    @Environment(\.paintsWidgetTile) private var paintsTile
    @Environment(\.widgetRenderingMode) private var renderingMode

    func body(content: Content) -> some View {
        FiniteProposal { content }
            .background(paintsTile && renderingMode == .fullColor ? color : .clear)
            .containerBackground(for: .widget) { color }
    }
}

/// Passes its content the proposal with every infinite dimension left unspecified, and reports an infinite size of
/// the content as the proposal (or zero). The Mac's widget host measures entry views with infinite widths and its
/// archived live texts report an infinite ideal width; a `GeometryReader` (the day timeline, the cards and their
/// progress) then took that size and SwiftUI aborted the extension ("view origin is invalid"). On the phone, where
/// WidgetKit proposes the family's size and texts are finite, it changes nothing.
struct FiniteProposal: Layout {
    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let finite = Self.finite(proposal)
        guard let size = subviews.first?.sizeThatFits(finite) else { return .zero }
        return CGSize(
            width: size.width.isFinite ? size.width : finite.width ?? 0,
            height: size.height.isFinite ? size.height : finite.height ?? 0
        )
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        subviews.first?.place(
            at: CGPoint(x: bounds.midX, y: bounds.midY), anchor: .center, proposal: Self.finite(proposal)
        )
    }

    static func finite(_ proposal: ProposedViewSize) -> ProposedViewSize {
        ProposedViewSize(
            width: proposal.width.flatMap { $0.isFinite ? $0 : nil },
            height: proposal.height.flatMap { $0.isFinite ? $0 : nil }
        )
    }
}

extension View {
    /// This view inside `FiniteProposal`: never given nor reporting an infinite size.
    func finiteLayout() -> some View {
        FiniteProposal { self }
    }
}

/// The type bar before a lesson.
struct WidgetTypeBar: View {
    let typeId: Int
    var width: CGFloat = 3

    @Environment(\.widgetColors) private var colors

    var body: some View {
        RoundedRectangle(cornerRadius: width / 2)
            .fill(colors.type(typeId))
            .frame(width: width)
            .accessibilityHidden(true)
    }
}

/// A short status in its colour over its wash: a queue, a booking, a cancelled lesson, a gap.
struct WidgetPill: View {
    let text: String
    var color: Color?
    var size: CGFloat = 11

    @Environment(\.widgetColors) private var colors

    var body: some View {
        let tint = color ?? colors.secondaryText
        Text(verbatim: text)
            .widgetFont(size, weight: .semibold)
            .lineLimit(1)
            .foregroundStyle(tint)
            .padding(.horizontal, 7)
            .padding(.vertical, 2)
            .background((color ?? colors.block).opacity(color == nil ? 1 : 0.15), in: .capsule)
    }
}

/// A widget without content: an icon, the message and what a tap does.
struct WidgetMessage: View {
    let state: WidgetPlaceholder

    @Environment(\.widgetColors) private var colors

    var body: some View {
        VStack(spacing: 6) {
            Image(systemName: state.symbol.systemName)
                .widgetFont(18, weight: .semibold)
                .foregroundStyle(colors.accent)
                .accessibilityHidden(true)
            Text(state.title)
                .widgetFont(14, weight: .semibold)
                .foregroundStyle(colors.primaryText)
            if let hint = state.hint {
                Text(hint)
                    .widgetFont(11)
                    .foregroundStyle(colors.secondaryText)
            }
        }
        .multilineTextAlignment(.center)
        .lineLimit(3)
        .minimumScaleFactor(0.8)
        .padding(14)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .accessibilityElement(children: .combine)
    }
}

/// The states of a widget without its content, calm and never an error dialog.
enum WidgetPlaceholder: Equatable {
    /// No session file: signed out, or a build without an App Group container.
    case signedOut
    /// The demo session: it has no ITMO.ID token, so no data reaches the widgets (docs/features/demo.md).
    case demo
    /// Signed in without a timeline for this moment: none written yet, or the last one ran out.
    case unavailable
    case loading
    /// The schedule widgets: no lesson today or tomorrow.
    case noLessons
    /// The classic list: no lesson today, and no more today.
    case noLessonsToday
    case noMoreToday
    case sportLoading
    case sportError

    var symbol: AppSymbol {
        switch self {
        case .signedOut: .login
        case .demo, .noLessons, .noLessonsToday, .noMoreToday: .eventNote
        case .unavailable, .sportError: .refresh
        case .loading, .sportLoading: .history
        }
    }

    var title: LocalizedStringResource {
        switch self {
        case .signedOut: .scheduleWidgetSignedOut
        case .demo: .StringsAuth.demoEntered
        case .unavailable: .scheduleWidgetError
        case .loading: .scheduleWidgetLoading
        case .noLessons: .scheduleWidgetEmptyTodayAndTomorrow
        case .noLessonsToday: .scheduleWidgetEmptyToday
        case .noMoreToday: .scheduleWidgetNoMoreToday
        case .sportLoading: .widgetSportLoading
        case .sportError: .widgetSportError
        }
    }

    /// What a tap does, for the states where the app has something to show.
    var hint: LocalizedStringResource? {
        switch self {
        case .unavailable, .demo: .scheduleWidgetOpenAppHint
        default: nil
        }
    }
}

/// The texts the widgets build from data; every label is a catalog key, numbers and times come from the files.
enum WidgetText {
    /// The development language: the app runs in Russian on any phone (ADR 0028).
    static let locale = Locale(identifier: "ru")

    /// A length in minutes in hours and minutes, abbreviated in Russian.
    static func duration(minutes: Int) -> String {
        Duration.seconds(minutes * 60).formatted(
            .units(allowed: [.hours, .minutes], width: .abbreviated).locale(locale)
        )
    }

    /// `12:22` for a minute of the day.
    static func clock(minute: Int) -> String {
        String(format: "%02d:%02d", minute / 60, minute % 60)
    }

    /// The calendar date of `iso` (`yyyy-MM-dd`) formatted with `template`; the date is a plain calendar day, so it
    /// is read and written in UTC.
    static func date(_ iso: String, template: String) -> String? {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "UTC")!
        let parts = iso.split(separator: "-").compactMap { Int($0) }
        guard parts.count == 3,
              let date = calendar.date(from: DateComponents(year: parts[0], month: parts[1], day: parts[2]))
        else { return nil }
        let formatter = DateFormatter()
        formatter.calendar = calendar
        formatter.timeZone = calendar.timeZone
        formatter.locale = locale
        formatter.setLocalizedDateFormatFromTemplate(template)
        return formatter.string(from: date)
    }

    /// The first letter capitalised, for a weekday at the start of a title.
    static func capitalized(_ text: String) -> String {
        text.prefix(1).uppercased(with: locale) + text.dropFirst()
    }
}

/// How a widget draws time: `live` in WidgetKit, where the system's timer views count down by themselves; `frozen`
/// at the sample's moment in the widgets gallery and the snapshot tests, where nothing may move.
enum WidgetClock: Equatable {
    case live
    case frozen(Date)
}

/// The minutes and hours to `target`, in Russian words. Live, it is the system's offset text, which WidgetKit
/// redraws as the minutes pass; Swift computes nothing.
enum WidgetCountdown {
    static func text(to target: Date, clock: WidgetClock, fields: Set<Date.ComponentsFormatStyle.Field> = [.hour, .minute]) -> Text {
        let style = SystemFormatStyle.DateOffset(to: target, allowedFields: fields, maxFieldCount: 2, sign: .never)
            .locale(WidgetText.locale)
        switch clock {
        case .live: return Text(.currentDate, format: style)
        case let .frozen(now): return Text(now, format: style)
        }
    }

    /// A one-placeholder template (`widget_next_left`) around the countdown, as one text: the live countdown cannot be
    /// a format argument, so the template's text before and after the placeholder are interpolated around it.
    static func text(
        _ template: (String) -> LocalizedStringResource, to target: Date, clock: WidgetClock
    ) -> Text {
        let marker = "\u{1}"
        let parts = String(localized: template(marker)).components(separatedBy: marker)
        let prefix = Text(verbatim: parts.first ?? ""), suffix = Text(verbatim: parts.dropFirst().joined())
        return Text("\(prefix)\(text(to: target, clock: clock))\(suffix)", tableName: "WidgetTexts", comment: "Not localized")
    }
}

/// The elapsed part of a lesson at its timeline entry: a bar or a Lock Screen ring. WidgetKit advances it at the
/// precomputed ticks, using the same value-based rendering as the gallery. Countdown text remains live.
struct WidgetLessonProgress: View {
    let since: Date
    let until: Date
    let date: Date
    var ring = false

    var body: some View {
        let elapsed = Self.fraction(since: since, until: until, at: date)
        if ring {
            Gauge(value: elapsed) {}.gaugeStyle(.accessoryCircularCapacity)
        } else {
            ProgressView(value: elapsed).progressViewStyle(.linear)
        }
    }

    nonisolated static func fraction(since: Date, until: Date, at date: Date) -> Double {
        let duration = until.timeIntervalSince(since)
        let elapsed = date.timeIntervalSince(since)
        guard duration.isFinite, duration > 0, elapsed.isFinite else { return 0 }
        return min(max(elapsed / duration, 0), 1)
    }
}
