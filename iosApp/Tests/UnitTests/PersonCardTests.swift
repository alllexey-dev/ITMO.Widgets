@testable import ITMOWidgets
import Shared
import XCTest

/// The person card on the shared state, as SwiftUI reads it: any card names the person's pages of My ITMO and ISU,
/// the app's browser keeps both addresses and the demo session refuses to open them; the two buttons follow who the
/// person is, the icon row has the services first and the contact lines collapse to the first of three or more.
@MainActor
final class PersonCardTests: XCTestCase {
    func testAnyCardOffersThePersonsPagesOfMyItmoAndIsu() throws {
        let samples = SocialSamples.shared
        let cards = [
            samples.card(who: "app", relation: "none", teaches: "no"),
            samples.card(who: "teacher", relation: "none", teaches: "no"),
            samples.card(who: "noapp", relation: "none", teaches: "no"),
            samples.ownCard,
        ]
        for card in cards {
            let page = try XCTUnwrap(card as? UserProfileUiStateContent)
            XCTAssertEqual(
                page.services.map(\.url),
                ["https://my.itmo.ru/persons/\(page.isu)", "https://isu.ifmo.ru/person/\(page.isu)"]
            )
            XCTAssertEqual(page.services.map { $0.service.id }, ["my_itmo", "isu"])
            XCTAssertEqual(page.services.map { $0.label.resolved }, ["My ITMO", "ИСУ"])
            XCTAssertEqual(page.services.map { $0.spokenLabel.resolved }, ["Профиль в My ITMO", "Профиль в ИСУ"])
            XCTAssertEqual(page.services.map { $0.icon.symbol }, [.brandMyItmo, .brandItmo])
            // The services open the icon row of any card.
            XCTAssertEqual(page.links.prefix(2).map(\.url), page.services.map(\.url))
            XCTAssertEqual(page.links.prefix(2).map(\.identifier), ["user_profile_service_my_itmo", "user_profile_service_isu"])
        }
    }

    func testTheTwoButtonsFollowWhoThePersonIs() throws {
        let samples = SocialSamples.shared
        let cases: [(any UserProfileUiState, [CardAction], [String])] = [
            (samples.card(who: "app", relation: "none", teaches: "no"), [.addFriend, .write], ["В друзья", "Написать"]),
            (samples.card(who: "app", relation: "friend", teaches: "no"), [.write, .friends], ["Написать", "В друзьях"]),
            (samples.outgoingCard, [.write, .cancelRequest], ["Написать", "Отменить заявку"]),
            (samples.incomingCard, [.acceptRequest, .rejectRequest], ["Принять", "Отклонить"]),
            (samples.card(who: "noapp", relation: "none", teaches: "no"), [.invite], ["Пригласить в ITMO.Widgets"]),
            (samples.card(who: "teacher", relation: "none", teaches: "yes"), [.writeReview, .write], ["Написать отзыв", "Написать"]),
            (samples.card(who: "teacher", relation: "none", teaches: "no"), [.write], ["Написать"]),
            (samples.card(who: "both", relation: "friend", teaches: "yes"), [.writeReview, .friends], ["Написать отзыв", "В друзьях"]),
            (samples.ownCard, [], []),
        ]
        for (card, actions, labels) in cases {
            let page = try XCTUnwrap(card as? UserProfileUiStateContent)
            XCTAssertEqual(page.actions, actions)
            XCTAssertEqual(page.actions.map { $0.label.resolved }, labels)
        }

        let stranger = try XCTUnwrap(samples.card(who: "app", relation: "none", teaches: "no") as? UserProfileUiStateContent)
        // VoiceOver hears the full action; the write button names where it writes, which is Telegram, not the first contact.
        XCTAssertEqual(stranger.actions.map { stranger.spokenLabel(action: $0).resolved }, ["Добавить в друзья", "Написать: Telegram"])
        XCTAssertEqual(stranger.write?.url, "https://t.me/tkarimov")
        XCTAssertEqual(stranger.write?.icon.symbol, .brandTelegram)
        // Only the first button of a row may be prominent, and a state a tap takes back never is.
        XCTAssertEqual(stranger.actions.map(\.quiet), [false, false])
        let friend = try XCTUnwrap(samples.card(who: "app", relation: "friend", teaches: "no") as? UserProfileUiStateContent)
        XCTAssertEqual(friend.actions.map(\.quiet), [false, true])
        XCTAssertTrue(try XCTUnwrap(samples.ownCard as? UserProfileUiStateContent).own)
    }

    func testTheIconRowHasTheServicesThenTheContactsAndTheLinesKeepEveryValue() throws {
        let samples = SocialSamples.shared
        let friend = try XCTUnwrap(samples.card(who: "app", relation: "friend", teaches: "no") as? UserProfileUiStateContent)

        XCTAssertEqual(friend.links.map { $0.icon.symbol }, [.brandMyItmo, .brandItmo, .brandTelegram, .brandVk, .mail])
        XCTAssertEqual(
            friend.links.map { $0.spokenLabel.resolved },
            ["Профиль в My ITMO", "Профиль в ИСУ", "Telegram, @tkarimov", "ВКонтакте, @tkarimov", "Почта, karimov@niuitmo.ru"]
        )
        XCTAssertEqual(friend.links.map(\.copyValue), [nil, nil, "@tkarimov", "@tkarimov", "karimov@niuitmo.ru"])
        XCTAssertEqual(friend.links[2].identifier, "user_profile_link_brand_telegram")

        // The birthday is shown, then the first of the four contacts by the card's order and the row for the rest.
        XCTAssertEqual(friend.facts.map { $0.text.resolved }, ["День рождения 8 декабря"])
        XCTAssertTrue(friend.details.isEmpty)
        XCTAssertTrue(friend.hasFactsCard)
        let line = { (fact: ProfileFact) in "\(fact.contact?.label?.resolved ?? ""): \(fact.text.resolved)" }
        XCTAssertEqual(friend.contactLines.shown.map(line), ["Telegram: @tkarimov"])
        XCTAssertEqual(friend.contactLines.hidden, 3)
        XCTAssertEqual(friend.contactLines.more?.resolved, "Ещё 3 контакта")
        // Opened, every contact value is there as text to copy, the plain one too, and the row is gone.
        let open = try XCTUnwrap(samples.friendCardContacts as? UserProfileUiStateContent)
        XCTAssertEqual(
            open.contactLines.shown.map(line),
            ["Telegram: @tkarimov", "ВКонтакте: @tkarimov", "Почта: karimov@niuitmo.ru", "Другое: Староста потока"]
        )
        XCTAssertNil(open.contactLines.more)
        // Two contacts show outright, without the row.
        let teacherLines = try XCTUnwrap(samples.card(who: "teacher", relation: "none", teaches: "no") as? UserProfileUiStateContent)
        XCTAssertEqual(teacherLines.contactLines.shown.count, 2)
        XCTAssertNil(teacherLines.contactLines.more)

        // A teacher in a lesson: the lesson is the first fact, a plain line with the subject and the building under it.
        let teacher = try XCTUnwrap(samples.card(who: "teacher", relation: "none", teaches: "yes") as? UserProfileUiStateContent)
        let now = try XCTUnwrap(teacher.facts.first)
        XCTAssertEqual(now.kind, .now)
        XCTAssertEqual(now.text.resolved, "Сейчас: ауд. 1506, до 13:10")
        XCTAssertEqual(now.notes.map { $0.resolved }, ["Программирование, лабораторная у M3205", "Кронверкский пр., 49"])
        XCTAssertEqual(teacher.headline.map { $0.resolved }, ["Доцент, ПИиКТ"])
        XCTAssertEqual(teacher.facts.map(\.kind), [.now, .teaches, .room])
    }

    func testTheFriendsRowHasTheCountAndTheSharedFriendsWhenTheListIsKnown() throws {
        let samples = SocialSamples.shared
        // A friend whose list the card read: twelve friends, three shared, in the plural form of the number.
        let friend = try XCTUnwrap(samples.card(who: "app", relation: "friend", teaches: "no") as? UserProfileUiStateContent)
        XCTAssertEqual(friend.friendCount?.intValue, 12)
        XCTAssertEqual(friend.mutualFriends?.resolved, "3 общих")
        // Friends of their own, none shared: the count alone. The own card never says "shared".
        let both = try XCTUnwrap(samples.card(who: "both", relation: "friend", teaches: "yes") as? UserProfileUiStateContent)
        XCTAssertEqual(both.friendCount?.intValue, 5)
        XCTAssertNil(both.mutualFriends)
        let own = try XCTUnwrap(samples.ownCard as? UserProfileUiStateContent)
        XCTAssertEqual(own.friendCount?.intValue, 7)
        XCTAssertNil(own.mutualFriends)
        // A stranger's friends are not open: no numbers.
        let stranger = try XCTUnwrap(samples.card(who: "app", relation: "none", teaches: "no") as? UserProfileUiStateContent)
        XCTAssertNil(stranger.friendCount)
        XCTAssertNil(stranger.mutualFriends)
    }

    func testTheBrowserKeepsThePagesAndTheDemoRefusesThem() throws {
        let card = SocialSamples.shared.card(who: "app", relation: "none", teaches: "no")
        let services = try XCTUnwrap(card as? UserProfileUiStateContent).services
        XCTAssertEqual(services.count, 2)
        let router = AppRouter()
        router.shellMounted(true)
        for service in services {
            XCTAssertTrue(ItmoWebPolicy.shared.isInternal(url: service.url), service.url)
            XCTAssertEqual(ItmoWebPolicy.shared.startUrl(url: service.url), service.url)

            router.sessionChanged(ShellSessionState.demo.sessionState, onboarding: .passed)
            XCTAssertEqual(router.open(AppRoutes.ItmoWeb(url: service.url)), .refusedInDemo)
            router.sessionChanged(ShellSessionState.signedIn.sessionState, onboarding: .passed)
            XCTAssertEqual(router.open(AppRoutes.ItmoWeb(url: service.url)), .opened)
        }
    }
}
