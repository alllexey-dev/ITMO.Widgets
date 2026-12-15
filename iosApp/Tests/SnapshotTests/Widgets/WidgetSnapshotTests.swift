import Shared
import SwiftUI
import WidgetKit
import XCTest
@testable import ITMOWidgets

/// The widget entry views at their family size, on the shared sample (`IosWidgetPreviews`: the design lab's Monday,
/// 7 September, through the real selectors and writers) at the design's moments: before the first lesson (08:05),
/// during the third (12:22), in the gap (13:40) and after the last (19:40). The next-lesson widget small and medium
/// with its Lock Screen families, the day widget large, the cards medium and large, the classic list medium and
/// large, the sport widget's states, the pass widget's options, the placeholders, and each in the app's theme (the
/// teal preset). Time is frozen at the moment, so nothing moves.
/// WidgetKit's container background is ignored outside a widget, so the tests ask each entry view to paint its own tile
/// (`paintsWidgetTile`), as the widgets gallery does; the home screen clips the corners. Outside full colour each
/// widget is drawn as the system treats it (`SystemWidgetLook`).
@MainActor
final class WidgetSnapshotTests: XCTestCase {
    /// The fixture's generation time: 2026-09-01T08:00:30Z.
    private let date = Date(timeIntervalSince1970: 1_788_249_630)

    // MARK: Next lesson

    func testNextNow() async throws {
        let entry = try await schedule(at: .lesson)
        assertNext(entry, family: .systemSmall, named: "now", appearances: SnapshotAppearance.all)
        assertNext(entry, family: .systemMedium, named: "now-medium")
    }

    func testNextMorning() async throws {
        let entry = try await schedule(at: .morning)
        assertNext(entry, family: .systemSmall, named: "morning")
        assertNext(entry, family: .systemMedium, named: "morning-medium")
    }

    func testNextGap() async throws {
        let entry = try await schedule(at: .gap)
        assertNext(entry, family: .systemSmall, named: "gap")
        assertNext(entry, family: .systemMedium, named: "gap-medium")
    }

    func testNextTomorrow() async throws {
        let entry = try await schedule(at: .evening)
        assertNext(entry, family: .systemSmall, named: "tomorrow")
        assertNext(entry, family: .systemMedium, named: "tomorrow-medium")
    }

    func testNextInTheAppThemeWithLargeText() async throws {
        let entry = try await schedule(at: .lesson, textSize: .large, theme: Self.teal)
        assertNext(entry, family: .systemMedium, named: "now-medium")
    }

    func testNextOnTheNarrowestPhone() async throws {
        let entry = try await schedule(at: .lesson, textSize: .extraLarge)
        assertNext(entry, family: .systemMedium, size: WidgetSizes.narrowMedium, named: "now-medium")
    }

    func testNextPlaceholders() {
        assertNext(entry(.placeholder(.signedOut)), family: .systemSmall, named: "signed-out")
        assertNext(entry(.placeholder(.demo)), family: .systemSmall, named: "demo")
        assertNext(entry(.placeholder(.unavailable)), family: .systemSmall, named: "unavailable")
        assertNext(entry(.placeholder(.noLessons)), family: .systemSmall, named: "no-lessons")
    }

    func testNextLockScreen() async throws {
        let now = try await schedule(at: .lesson)
        assertNext(now, family: .accessoryRectangular, named: "rectangular")
        assertNext(now, family: .accessoryInline, named: "inline")
        assertNext(now, family: .accessoryCircular, named: "circular")
        assertNext(try await schedule(at: .morning), family: .accessoryCircular, named: "circular-morning")
    }

    // MARK: Day

    func testDayNow() async throws {
        assertDay(try await schedule(at: .lesson), named: "now", appearances: SnapshotAppearance.all)
    }

    /// A host may measure a widget without a width or a height (the Mac does): no view may lay out an infinite size,
    /// which SwiftUI aborts on ("view origin is invalid").
    func testScheduleWidgetsMeasuredWithoutABound() async throws {
        let frozen = try await schedule(at: .lesson)
        // Live, as WidgetKit draws them: the countdown is the system's self-updating text.
        var live = frozen
        live.clock = .live
        for entry in [frozen, live] {
            let views: [AnyView] = [
                AnyView(CardsEntryView(entry: entry)), AnyView(DayEntryView(entry: entry)),
                AnyView(NextLessonEntryView(entry: entry, family: .systemMedium)),
                AnyView(ClassicListEntryView(entry: entry, family: .systemLarge)),
            ]
            for view in views {
                measure(view)
            }
        }
    }

    private func measure(_ view: AnyView) {
        for proposal in [
            ProposedViewSize(width: .infinity, height: 382), ProposedViewSize(width: 364, height: .infinity),
            ProposedViewSize(width: .infinity, height: .infinity), ProposedViewSize(width: nil, height: nil),
            ProposedViewSize(WidgetSizes.large),
        ] {
            let renderer = ImageRenderer(content: view.environment(\.paintsWidgetTile, true))
            renderer.proposedSize = proposal
            _ = renderer.cgImage
        }
    }

    func testDayMorning() async throws {
        assertDay(try await schedule(at: .morning), named: "morning")
    }

    func testDayTomorrow() async throws {
        assertDay(try await schedule(at: .evening), named: "done")
    }

    /// `settings_widget_hide_past_title` and the teacher on, in the app's theme on the narrowest phone.
    func testDayWithoutPastLessonsInTheAppTheme() async throws {
        let entry = try await schedule(at: .lesson, hidePast: true, teacher: true, theme: Self.teal)
        assertDay(entry, size: WidgetSizes.narrowLarge, named: "hide-past")
    }

    func testDayPlaceholders() {
        assertDay(entry(.placeholder(.signedOut)), named: "signed-out")
        assertDay(entry(.placeholder(.loading)), named: "loading")
    }

    // MARK: Cards

    func testCardsNow() async throws {
        let entry = try await schedule(at: .lesson)
        assertCards(entry, family: .systemLarge, named: "now", appearances: SnapshotAppearance.all)
        assertCards(entry, family: .systemMedium, named: "now-medium")
    }

    func testCardsTomorrowPage() async throws {
        var entry = try await schedule(at: .lesson)
        entry.cardsPage = 1
        assertCards(entry, family: .systemLarge, named: "tomorrow-page")
    }

    func testCardsMorning() async throws {
        let entry = try await schedule(at: .morning)
        assertCards(entry, family: .systemLarge, named: "morning")
        assertCards(entry, family: .systemMedium, named: "morning-medium")
    }

    func testCardsEvening() async throws {
        assertCards(try await schedule(at: .evening, teacher: true), family: .systemLarge, named: "evening")
    }

    func testCardsInTheAppThemeWithLargeText() async throws {
        let entry = try await schedule(at: .lesson, textSize: .large, teacher: true, theme: Self.teal)
        assertCards(entry, family: .systemLarge, named: "now")
    }

    // MARK: Classic list

    func testListNow() async throws {
        let entry = try await schedule(at: .lesson)
        assertList(entry, family: .systemMedium, named: "now", appearances: SnapshotAppearance.all)
        assertList(entry, family: .systemLarge, named: "now-large")
    }

    func testListTomorrow() async throws {
        assertList(try await schedule(at: .evening), family: .systemLarge, named: "tomorrow")
    }

    /// The teacher on, in the app's theme.
    func testListInTheAppTheme() async throws {
        assertList(try await schedule(at: .lesson, teacher: true, theme: Self.teal), family: .systemLarge, named: "now-large")
    }

    func testListPlaceholders() {
        assertList(entry(.placeholder(.signedOut)), family: .systemMedium, named: "signed-out")
        assertList(entry(.placeholder(.noMoreToday)), family: .systemMedium, named: "no-more-today")
    }

    // MARK: Sport

    func testSportQueue() async throws {
        let entry = try await sport(.queue)
        assertSport(entry, family: .systemMedium, named: "queue", appearances: SnapshotAppearance.all)
        assertSport(entry, family: .systemSmall, named: "queue-small")
    }

    func testSportBooked() async throws {
        assertSport(try await sport(.booked), family: .systemMedium, named: "booked")
    }

    func testSportDone() async throws {
        let entry = try await sport(.done)
        assertSport(entry, family: .systemMedium, named: "done")
        assertSport(entry, family: .systemSmall, named: "done-small")
    }

    func testSportInTheAppTheme() async throws {
        assertSport(try await sport(.queue, theme: Self.teal), family: .systemMedium, named: "queue")
    }

    func testSportPlaceholders() {
        assertSport(SportWidgetEntry(date: date, content: .placeholder(.signedOut)), family: .systemMedium, named: "signed-out")
        assertSport(SportWidgetEntry(date: date, content: .placeholder(.sportError)), family: .systemSmall, named: "error")
    }

    // MARK: Pass

    /// The medium and large tiles centre the same square: the wide medium tile keeps the background on both sides.
    func testQrSpoiler() {
        assertQr(.spoiler, named: "spoiler")
        assertQr(.spoiler, family: .systemMedium, named: "spoiler-medium", appearances: [.light, .dark])
        assertQr(.spoiler, family: .systemLarge, named: "spoiler-large", appearances: [.light, .dark])
    }

    func testQrRevealed() throws {
        let revealed = QrWidgetContent.revealed(matrix: try fixtureMatrix(), demo: false)
        assertQr(revealed, named: "revealed")
        assertQr(revealed, family: .systemMedium, named: "revealed-medium", appearances: [.light, .dark])
        assertQr(revealed, family: .systemLarge, named: "revealed-large", appearances: [.light, .dark])
    }

    func testQrRevealedInDemo() throws {
        let demo = QrWidgetContent.revealed(matrix: try fixtureMatrix(), demo: true)
        assertQr(demo, named: "demo")
        assertQr(demo, family: .systemLarge, named: "demo-large", appearances: [.light, .dark])
    }

    /// Dynamic colours off: the code and the spoiler are black on white in both themes, Android's static colours.
    func testQrWithoutDynamicColours() throws {
        let off = ITMOWidgets.QrWidgetAppearance(spoiler: true, dynamicColors: false, animation: .circle)
        assertQr(.spoiler, appearance: off, named: "spoiler", appearances: [.light, .dark])
        assertQr(
            .revealed(matrix: try fixtureMatrix(), demo: false), appearance: off, named: "revealed",
            appearances: [.light, .dark]
        )
    }

    /// `settings_widgets_theme_title` with the teal preset: the code and the spoiler in the app's palette.
    func testQrInTheAppTheme() throws {
        var themed = ITMOWidgets.QrWidgetAppearance.standard
        themed.palette = WidgetPaletteFixtures.teal
        assertQr(.spoiler, appearance: themed, named: "spoiler", appearances: [.light, .dark])
        assertQr(
            .revealed(matrix: try fixtureMatrix(), demo: false), appearance: themed, named: "revealed",
            appearances: [.light, .dark]
        )
    }

    /// The user's own spoiler image (a synthetic landscape) in every size, light and dark, and in the app's theme: the
    /// image replaces the noise in the code's square, the tile keeps the code's colours around it.
    func testQrCustomSpoiler() {
        let image = SpoilerFixtures.spoilerImage()
        assertQr(.spoiler, spoilerImage: image, named: "custom", appearances: [.light, .dark])
        assertQr(.spoiler, family: .systemMedium, spoilerImage: image, named: "custom-medium", appearances: [.light, .dark])
        assertQr(.spoiler, family: .systemLarge, spoilerImage: image, named: "custom-large", appearances: [.light, .dark])
        var themed = ITMOWidgets.QrWidgetAppearance.standard
        themed.palette = WidgetPaletteFixtures.teal
        assertQr(.spoiler, appearance: themed, spoilerImage: image, named: "custom-themed", appearances: [.dark])
    }

    func testQrWithoutAPass() {
        assertQr(.noPass, named: "no-pass")
        assertQr(.noPass, family: .systemMedium, named: "no-pass-medium", appearances: [.light, .dark])
        assertQr(.noPass, family: .systemLarge, named: "no-pass-large")
    }

    func testQrSignedOut() {
        assertQr(.signedOut, named: "signed-out")
        assertQr(.signedOut, family: .systemMedium, named: "signed-out-medium", appearances: [.light, .dark])
        assertQr(.signedOut, family: .systemLarge, named: "signed-out-large")
    }

    // MARK: Outside full colour

    /// The tinted and clear home screens (accented) and a Mac desktop behind another window or the Lock Screen
    /// (vibrant): no filled shape hides its text, the current lesson stands out, the buttons stay buttons.
    private static let monochrome: [(mode: WidgetRenderingMode, name: String)] = [(.accented, "accented"), (.vibrant, "vibrant")]

    func testNextOutsideFullColour() async throws {
        let now = try await schedule(at: .lesson)
        for look in Self.monochrome {
            assertNext(now, family: .systemSmall, renderingMode: look.mode, named: "now-\(look.name)")
            assertNext(now, family: .systemMedium, renderingMode: look.mode, named: "now-medium-\(look.name)")
            assertNext(now, family: .accessoryRectangular, renderingMode: look.mode, named: "rectangular-\(look.name)")
            assertNext(now, family: .accessoryInline, renderingMode: look.mode, named: "inline-\(look.name)")
            assertNext(now, family: .accessoryCircular, renderingMode: look.mode, named: "circular-\(look.name)")
        }
    }

    func testDayOutsideFullColour() async throws {
        let now = try await schedule(at: .lesson)
        for look in Self.monochrome {
            assertDay(now, renderingMode: look.mode, named: "now-\(look.name)")
        }
    }

    func testCardsOutsideFullColour() async throws {
        let now = try await schedule(at: .lesson)
        for look in Self.monochrome {
            assertCards(now, family: .systemLarge, renderingMode: look.mode, named: "now-\(look.name)")
            assertCards(now, family: .systemMedium, renderingMode: look.mode, named: "now-medium-\(look.name)")
        }
    }

    func testListOutsideFullColour() async throws {
        let now = try await schedule(at: .lesson)
        for look in Self.monochrome {
            assertList(now, family: .systemLarge, renderingMode: look.mode, named: "now-large-\(look.name)")
        }
    }

    func testSportOutsideFullColour() async throws {
        let queue = try await sport(.queue)
        let done = try await sport(.done)
        for look in Self.monochrome {
            assertSport(queue, family: .systemMedium, renderingMode: look.mode, named: "queue-\(look.name)")
            assertSport(done, family: .systemMedium, renderingMode: look.mode, named: "done-\(look.name)")
            assertSport(queue, family: .systemSmall, renderingMode: look.mode, named: "queue-small-\(look.name)")
        }
    }

    func testQrOutsideFullColour() throws {
        let matrix = try fixtureMatrix()
        for look in Self.monochrome {
            assertQr(.spoiler, renderingMode: look.mode, named: "spoiler-\(look.name)", appearances: [.light, .dark])
            assertQr(
                .revealed(matrix: matrix, demo: true), renderingMode: look.mode, named: "demo-\(look.name)",
                appearances: [.light, .dark]
            )
        }
        assertQr(.spoiler, family: .systemMedium, renderingMode: .accented, named: "spoiler-medium-accented", appearances: [.light])
        assertQr(
            .revealed(matrix: matrix, demo: true), family: .systemLarge, renderingMode: .accented,
            named: "demo-large-accented", appearances: [.light]
        )
    }

    /// Tinted, clear and the faded Mac desktop keep only alpha, so an opaque photo would be a flat plate: the custom
    /// image gives way to the noise plate there (docs/ios.md, Widgets).
    func testQrCustomSpoilerOutsideFullColour() {
        let image = SpoilerFixtures.spoilerImage()
        for look in Self.monochrome {
            assertQr(.spoiler, renderingMode: look.mode, spoilerImage: image, named: "custom-\(look.name)", appearances: [.light])
        }
        assertQr(
            .spoiler, family: .systemLarge, renderingMode: .accented, spoilerImage: image, named: "custom-large-accented",
            appearances: [.dark]
        )
    }

    func testPlaceholderOutsideFullColour() {
        for look in Self.monochrome {
            assertNext(entry(.placeholder(.unavailable)), family: .systemSmall, renderingMode: look.mode, named: "unavailable-\(look.name)")
        }
    }

    // MARK: Samples

    /// The sample's schedule entry at `moment`, as the gallery shows it.
    private func schedule(
        at moment: SchedulePreviewMoment,
        textSize: WidgetTextSize = .normal,
        hidePast: Bool = false,
        teacher: Bool = false,
        theme: ThemeSpec? = nil
    ) async throws -> ScheduleWidgetEntry {
        let settings = ScheduleWidgetSettings(
            compact: CompactScheduleWidgetSettings(showNextLessonEarly: true, hideTeacher: false, textSize: textSize),
            full: FullScheduleWidgetSettings(
                hideTeacher: !teacher, hidePastLessons: hidePast, showTomorrowWhenTodayIsOver: true, textSize: textSize
            )
        )
        let file = try await IosWidgetPreviews.shared.schedule(settings: settings, moment: moment, theme: theme)
        let instant = Date(timeIntervalSince1970: IosWidgetPreviews.shared.seconds(moment: moment))
        return try XCTUnwrap(WidgetGalleryPreviews.scheduleEntry(Data(file.utf8), at: instant))
    }

    /// The teal preset while the widgets follow the app's theme: its palette comes from the shared writer.
    static let teal = ThemeSpec(
        accent: .teal, customArgb: ThemeSpec.companion.DEFAULT_CUSTOM_ARGB, style: .tonalSpot, contrast: .standard,
        pureBlack: false, mode: .system
    )

    private func sport(_ state: SportWidgetSampleState, theme: ThemeSpec? = nil) async throws -> SportWidgetEntry {
        let file = try await IosWidgetPreviews.shared.sport(state: state, theme: theme)
        let moment = Date(timeIntervalSince1970: IosWidgetPreviews.shared.seconds(moment: .lesson))
        return try XCTUnwrap(WidgetGalleryPreviews.sportEntry(Data(file.utf8), at: moment))
    }

    private func entry(_ content: ScheduleWidgetContent) -> ScheduleWidgetEntry {
        ScheduleWidgetEntry(date: date, content: content, clock: .frozen(date))
    }

    private func assertNext(
        _ entry: ScheduleWidgetEntry,
        family: WidgetFamily,
        size: CGSize? = nil,
        renderingMode: WidgetRenderingMode = .fullColor,
        named name: String,
        appearances: [SnapshotAppearance] = [.light, .dark],
        file: StaticString = #filePath,
        testName: String = #function,
        line: UInt = #line
    ) {
        let size = size ?? Self.size(of: family)
        assertAppearances(
            of: SystemWidgetLook(mode: renderingMode) {
                NextLessonEntryView(entry: entry, family: family)
            },
            named: name, appearances: appearances, width: size.width, height: size.height,
            file: file, testName: testName, line: line
        )
    }

    private func assertDay(
        _ entry: ScheduleWidgetEntry,
        size: CGSize = WidgetSizes.large,
        renderingMode: WidgetRenderingMode = .fullColor,
        named name: String,
        appearances: [SnapshotAppearance] = [.light, .dark],
        file: StaticString = #filePath,
        testName: String = #function,
        line: UInt = #line
    ) {
        assertAppearances(
            of: SystemWidgetLook(mode: renderingMode) { DayEntryView(entry: entry) },
            named: name, appearances: appearances, width: size.width, height: size.height,
            file: file, testName: testName, line: line
        )
    }

    private func assertCards(
        _ entry: ScheduleWidgetEntry,
        family: WidgetFamily,
        renderingMode: WidgetRenderingMode = .fullColor,
        named name: String,
        appearances: [SnapshotAppearance] = [.light, .dark],
        file: StaticString = #filePath,
        testName: String = #function,
        line: UInt = #line
    ) {
        let size = Self.size(of: family)
        assertAppearances(
            of: SystemWidgetLook(mode: renderingMode) { CardsEntryView(entry: entry) },
            named: name, appearances: appearances, width: size.width, height: size.height,
            file: file, testName: testName, line: line
        )
    }

    private func assertList(
        _ entry: ScheduleWidgetEntry,
        family: WidgetFamily,
        renderingMode: WidgetRenderingMode = .fullColor,
        named name: String,
        appearances: [SnapshotAppearance] = [.light, .dark],
        file: StaticString = #filePath,
        testName: String = #function,
        line: UInt = #line
    ) {
        let size = Self.size(of: family)
        assertAppearances(
            of: SystemWidgetLook(mode: renderingMode) {
                ClassicListEntryView(entry: entry, family: family)
            },
            named: name, appearances: appearances, width: size.width, height: size.height,
            file: file, testName: testName, line: line
        )
    }

    private func assertSport(
        _ entry: SportWidgetEntry,
        family: WidgetFamily,
        renderingMode: WidgetRenderingMode = .fullColor,
        named name: String,
        appearances: [SnapshotAppearance] = [.light, .dark],
        file: StaticString = #filePath,
        testName: String = #function,
        line: UInt = #line
    ) {
        let size = Self.size(of: family)
        assertAppearances(
            of: SystemWidgetLook(mode: renderingMode) {
                SportEntryView(entry: entry, family: family)
            },
            named: name, appearances: appearances, width: size.width, height: size.height,
            file: file, testName: testName, line: line
        )
    }

    private static func size(of family: WidgetFamily) -> CGSize {
        switch family {
        case .systemSmall: WidgetSizes.small
        case .systemLarge: WidgetSizes.large
        case .accessoryRectangular: WidgetSizes.accessoryRectangular
        case .accessoryInline: WidgetSizes.accessoryInline
        case .accessoryCircular: WidgetSizes.accessoryCircular
        default: WidgetSizes.medium
        }
    }

    private func assertQr(
        _ content: QrWidgetContent,
        appearance: ITMOWidgets.QrWidgetAppearance = .standard,
        family: WidgetFamily = .systemSmall,
        renderingMode: WidgetRenderingMode = .fullColor,
        spoilerImage: QrSpoilerImage? = nil,
        named name: String,
        appearances: [SnapshotAppearance] = SnapshotAppearance.all,
        file: StaticString = #filePath,
        testName: String = #function,
        line: UInt = #line
    ) {
        let entry = QrWidgetEntry(date: date, content: content, appearance: appearance, spoilerImage: spoilerImage)
        assertAppearances(
            of: SystemWidgetLook(mode: renderingMode) {
                QrWidgetEntryView(entry: entry, family: family)
            },
            named: name,
            appearances: appearances,
            width: Self.size(of: family).width,
            height: Self.size(of: family).height,
            file: file,
            testName: testName,
            line: line
        )
    }

    /// The demo pass the shared writer writes (`iosApp/Tests/UnitTests/Fixtures/qr-pass-v1.json`), read from the
    /// source tree as the references are.
    private func fixtureMatrix() throws -> [[Bool]] {
        let fixture = URL(fileURLWithPath: #filePath)
            .deletingLastPathComponent()
            .appendingPathComponent("../../UnitTests/Fixtures/qr-pass-v1.json")
            .standardized
        return try XCTUnwrap(QrPassSnapshot.decode(Data(contentsOf: fixture))).matrix
    }
}

/// The teal preset's widget palette, `AccentColor.TEAL.widgetPalette()` of `:shared:designsystem`
/// (`WidgetPalettesTest` pins the same values).
enum WidgetPaletteFixtures {
    static let teal = WidgetPalette(
        light: WidgetColorRoles(
            surface: 0xF4FBF8, surfaceContainer: 0xE9EFED, onSurface: 0x161D1C,
            onSurfaceVariant: 0x3F4947, outlineVariant: 0xBEC9C6, primary: 0x006A60
        ),
        dark: WidgetColorRoles(
            surface: 0x0E1513, surfaceContainer: 0x1A2120, onSurface: 0xDDE4E1,
            onSurfaceVariant: 0xBEC9C6, outlineVariant: 0x3F4947, primary: 0x82D5C8
        )
    )
}

/// A widget as the system draws it in `mode`, as far as a snapshot can show it. In full colour the system changes
/// nothing, and neither does this. Outside it WidgetKit replaces every pixel's colour and keeps its alpha (accented:
/// "preserving the view's alpha channel"; the Mac desktop behind another window, vibrant, turned the opaque fills into
/// solid light plates the same way) and removes the container background: here the entry view's alpha, without the
/// painted tile (`paintsWidgetTile`), in white over a wallpaper. In full colour the tile is painted, as the gallery does.
/// It draws neither the glass nor the vibrant blur; it shows whether a shape covers its own text.
struct SystemWidgetLook<Content: View>: View {
    let mode: WidgetRenderingMode
    @ViewBuilder let content: Content

    var body: some View {
        if mode == .fullColor {
            content.environment(\.widgetRenderingMode, mode).environment(\.paintsWidgetTile, true)
        } else {
            ZStack {
                LinearGradient(
                    colors: [Color(red: 0.16, green: 0.33, blue: 0.12), Color(red: 0.04, green: 0.14, blue: 0.05)],
                    startPoint: .topLeading, endPoint: .bottomTrailing
                )
                Color.white.mask { content.environment(\.widgetRenderingMode, mode) }
            }
        }
    }
}
