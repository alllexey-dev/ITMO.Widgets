@testable import ITMOWidgets
import Shared
import UIKit
import XCTest

/// The shipped string tables, plural rules in both languages and the shared icon registry.
@MainActor
final class StringsTests: XCTestCase {
    private let lessonCounts = [5: "5 пар", 21: "21 пара", 2: "2 пары", 11: "11 пар"]

    func testBundleContainsBothLanguages() throws {
        let info = try XCTUnwrap(Bundle.main.infoDictionary)
        XCTAssertEqual(info["CFBundleDevelopmentRegion"] as? String, "ru")
        XCTAssertEqual(Set(Bundle.main.localizations.filter { $0 != "Base" }), ["en", "ru", "ru-Cyrs"])
    }

    func testStringCatalogSymbolsUseRussianPluralRules() {
        for (count, expected) in lessonCounts {
            XCTAssertEqual(String(localized: .StringsCommon.scheduleLessonCount(count)), expected)
        }
    }

    func testSwiftResolverUsesRussianPluralRules() {
        for (count, expected) in lessonCounts {
            XCTAssertEqual(AppStrings.plural("schedule_lesson_count", count: count), expected)
        }
    }

    func testPluralWithoutPlaceholderSelectsByCount() {
        // The forms show no number; the `count` substitution still takes argument 1.
        XCTAssertEqual(AppStrings.plural("sport_seats_free", count: 5), "мест свободно")
        XCTAssertEqual(AppStrings.plural("sport_seats_free", count: 21), "место свободно")
        XCTAssertEqual(String(localized: .StringsSport.sportSeatsFree(count: 2)), "места свободны")
    }

    func testLocKeyResolvesFromLocalizable() {
        // APNs looks a `loc-key` up in Localizable only.
        XCTAssertEqual(
            Bundle.main.localizedString(forKey: "notification_sport_success", value: nil, table: nil),
            "Вы записаны на спорт"
        )
        XCTAssertEqual(String(localized: .iosWidgetQrReveal), "Нажмите, чтобы показать")
    }

    func testFileTablesFollowLocalizable() {
        XCTAssertEqual(AppStrings.string("qr_pass_title"), "QR-пропуск")
        XCTAssertEqual(AppStrings.string("ios_control_qr_description"), "Открывает пропуск")
    }

    func testArgumentsTakeStringsAndKotlinNumbers() {
        let text = UiTextRes(key: "marks_subjects_more", arguments: ["Физика", 2])

        XCTAssertEqual(text.resolved, "Физика и ещё\u{00A0}2")
    }

    func testNestedUiTextResolvesFirstLikeKotlin() {
        let count = UiTextPlural(key: "schedule_lesson_count", count: 21, arguments: [21])
        let text = UiTextRes(key: "schedule_change_added", arguments: [count])

        XCTAssertEqual(text.resolved, "Добавлена: 21 пара")
    }

    func testJoinedAndLowercaseFirstResolveLikeKotlin() {
        let joined = UiTextJoined(parts: [UiTextDynamic(value: "1506"), UiTextDynamic(value: "Кронва")], separator: " · ")

        XCTAssertEqual(joined.resolved, "1506 · Кронва")
        XCTAssertEqual(UiTextLowercaseFirst(text: UiTextDynamic(value: "Пара")).resolved, "пара")
    }

    /// Kotlin's text outside the screens (notifications, widget files, shares) comes from the same tables.
    func testKotlinResolverReadsTheStringTables() async throws {
        let resolver = try XCTUnwrap(IosKoin.shared.get(protocol: UiTextResolver.self) as? UiTextResolver)
        let text = UiTextRes(key: "schedule_change_added", arguments: [
            UiTextPlural(key: "schedule_lesson_count", count: 5, arguments: [5]),
        ])

        let resolved = try await resolver.resolve(text: text)

        XCTAssertEqual(resolved, "Добавлена: 5 пар")
    }

    func testEverySharedIconHasASymbol() {
        for icon in AppIcon.allCases {
            let symbol = icon.symbol
            let image = symbol.isCustom ? UIImage(named: symbol.systemName) : UIImage(systemName: symbol.systemName)
            XCTAssertNotNil(image, icon.id)
        }
    }

    func testEverySymbolLoads() {
        for symbol in AppSymbol.allCases {
            let image = symbol.isCustom ? UIImage(named: symbol.systemName) : UIImage(systemName: symbol.systemName)
            XCTAssertNotNil(image, "\(symbol.rawValue) -> \(symbol.systemName)")
        }
    }

    func testPreReformTablesUseRussianPluralRulesAndFallBackToRussian() throws {
        let path = try XCTUnwrap(Bundle.main.path(forResource: "ru-Cyrs", ofType: "lproj"))
        let bundle = try XCTUnwrap(Bundle(path: path))
        XCTAssertEqual(AppStrings.string("tab_today", bundle: bundle), "Нынѣ")
        XCTAssertEqual(AppStrings.plural("schedule_lesson_count", count: 5, bundle: bundle), "5 паръ")
        XCTAssertEqual(AppStrings.plural("schedule_lesson_count", count: 21, bundle: bundle), "21 пара")
        XCTAssertEqual(AppStrings.string("schedule_change_field_time", bundle: bundle), "Время")
    }

    func testEnglishTablesUseEnglishPluralRules() throws {
        let path = try XCTUnwrap(Bundle.main.path(forResource: "en", ofType: "lproj"))
        let bundle = try XCTUnwrap(Bundle(path: path))
        XCTAssertEqual(AppStrings.string("tab_today", bundle: bundle), "Today")
        XCTAssertEqual(AppStrings.plural("schedule_lesson_count", count: 1, bundle: bundle), "1 class")
        XCTAssertEqual(AppStrings.plural("schedule_lesson_count", count: 21, bundle: bundle), "21 classes")
        XCTAssertEqual(AppStrings.plural("sport_seats_free", count: 1, bundle: bundle), "spot open")
        XCTAssertEqual(AppStrings.plural("sport_seats_free", count: 21, bundle: bundle), "spots open")
        XCTAssertEqual(
            bundle.localizedString(forKey: "notification_sport_success", value: nil, table: nil),
            "Sports booking confirmed"
        )
    }
}
