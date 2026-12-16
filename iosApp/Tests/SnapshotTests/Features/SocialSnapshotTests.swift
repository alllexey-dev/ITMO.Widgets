import Shared
import SnapshotTesting
import SwiftUI
import XCTest
@testable import ITMOWidgets

/// Профиль in the shell (the static root header with `Поделиться`, the glass tab bar), Друзья and another user's
/// friends under the native bar, the person card for each kind of person and the report of a review, on the shared
/// states of `MeSamples` and `SocialSamples` (the design lab's synthetic people). Drawn in a window, 375 pt wide.
@MainActor
final class SocialSnapshotTests: XCTestCase {
    private let me = MeSamples.shared
    private let social = SocialSamples.shared

    func testProfileWithRequests() {
        assertProfile(me.state(connection: "on", requests: "yes"), named: "profile", appearances: .themedLargeText)
    }

    func testProfileWithoutRequests() {
        assertProfile(me.state(connection: "on", requests: "no"), named: "profile-no-requests", appearances: .themed)
    }

    func testProfileNotConnected() {
        assertProfile(me.state(connection: "off", requests: "no"), named: "profile-off", appearances: .themed)
    }

    /// The whole tab without the tab bar, so the rows features add after the map are in the picture.
    func testProfileWithAFeatureRow() {
        assertScreenAppearances(
            of: wholeProfile(me.university), named: "profile-university", appearances: .themed, height: 1500,
            settle: 1
        )
    }

    func testProfileLongName() {
        assertProfile(me.longName, named: "profile-long-name", appearances: .largeText)
    }

    /// The whole tab with everything at once. At 375 pt every row's buttons stand beside its name; at an
    /// accessibility text size they stand under it.
    func testProfileFull() {
        assertScreenAppearances(
            of: wholeProfile(me.full), named: "profile-full", appearances: .largeText, height: 1700, settle: 1
        )
    }

    /// A current iPhone's width (402 pt).
    func testProfileOnAWiderPhone() {
        assertScreenAppearances(
            of: wholeProfile(me.full), named: "profile-wide", appearances: .themed, width: 402, height: 1300,
            settle: 1
        )
    }

    /// Without the server the friends row says so and offers the connection, here with its button under the text.
    func testProfileNotConnectedAtALargeTextSize() {
        assertScreenAppearances(
            of: wholeProfile(me.state(connection: "off", requests: "no")), named: "profile-off", appearances: [.lightAX1],
            height: 1500, settle: 1
        )
    }

    func testIsuHub() {
        let screen = NavigationStack {
            IsuHubContent().itmoDetailHeader(title: AppStrings.string("me_isu_hub"), subtitle: nil)
        }
        assertScreenAppearances(of: screen, named: "isu-hub", settle: 1)
    }

    func testFriends() {
        assertFriends(social.friends(state: "list"), named: "friends")
    }

    func testFriendsEmpty() {
        assertFriends(social.friends(state: "empty"), named: "friends-empty")
    }

    func testFriendsSearch() {
        assertFriends(social.search, named: "friends-search")
    }

    func testFriendsDisabled() {
        assertFriends(social.friendsDisabled, named: "friends-disabled")
    }

    func testCardOfAStudent() {
        assertCard(social.card(who: "app", relation: "none", teaches: "no"), named: "card-app")
    }

    func testCardOfAFriend() {
        assertCard(social.card(who: "app", relation: "friend", teaches: "no"), named: "card-friend")
    }

    func testCardOfAStudentWithoutTheApp() {
        assertCard(social.card(who: "noapp", relation: "none", teaches: "no"), named: "card-noapp")
    }

    func testCardOfATeacher() {
        assertCard(
            social.card(who: "teacher", relation: "none", teaches: "no"),
            named: "card-teacher",
            height: 1500
        )
    }

    func testCardOfATeacherWhoTeachesYou() {
        assertCard(social.card(who: "teacher", relation: "none", teaches: "yes"), named: "card-teacher-teaches", height: 1600)
    }

    func testCardOfAFriendWhoTeachesYou() {
        assertCard(
            social.card(who: "both", relation: "friend", teaches: "yes"),
            named: "card-both-friend",
            height: 1300
        )
    }

    func testCardWithAnIncomingRequest() {
        assertCard(social.incomingCard, named: "card-incoming", appearances: .largeText)
    }

    func testCardWithAnOutgoingRequest() {
        assertCard(social.outgoingCard, named: "card-outgoing")
    }

    /// A double surname wraps in the header; at an accessibility size the two buttons stack.
    func testCardWithALongName() {
        assertCard(social.longNameCard, named: "card-long-name", appearances: .largeText)
    }

    /// The friend's card after `Ещё 3 контакта`: every contact as a line that a tap copies. `testCardOfAFriend` is
    /// the same card collapsed to the first contact.
    func testCardOfAFriendWithEveryContact() {
        assertCard(social.friendCardContacts, named: "card-friend-contacts")
    }

    func testOwnCard() {
        assertCard(social.ownCard, named: "card-own")
    }

    func testCardNotFound() {
        assertCard(social.notFound, named: "card-not-found")
    }

    func testUserFriends() {
        let screen = NavigationStack {
            UserFriendsContent(state: social.userFriends)
                .itmoDetailHeader(title: AppStrings.string("friends_title"), subtitle: "Каримов Тимур")
        }
        assertScreenAppearances(of: screen, named: "user-friends", settle: 1)
    }

    func testReportReview() {
        let form = NavigationStack {
            ReportReviewForm(reason: .constant(.wrongTeacher), comment: .constant("Ведёт другой предмет"))
                .navigationTitle(Text(verbatim: AppStrings.string("review_report_title")))
                .navigationBarTitleDisplayMode(.inline)
        }
        let screen = Color(.systemGroupedBackground).sheet(isPresented: .constant(true)) { form }
        assertScreenAppearances(of: screen, named: "report-review", settle: 1.5)
    }

    /// The tab without the tab bar, in a window tall enough for all of it.
    private func wholeProfile(_ state: MeUiState) -> some View {
        NavigationStack {
            MeContent(state: state)
                .itmoRootHeader(title: ShellTab.profile.title, subtitle: nil) { MeShareButton {} }
        }
    }

    private func assertProfile(
        _ state: MeUiState,
        named name: String,
        appearances: [SnapshotAppearance] = .standard,
        testName: String = #function
    ) {
        let screen = ShellTabs(selection: .constant(.profile), openPass: {}) { _ in
            NavigationStack {
                MeContent(state: state)
                    .itmoRootHeader(title: ShellTab.profile.title, subtitle: nil) { MeShareButton {} }
            }
        }
        assertScreenAppearances(of: screen, named: name, appearances: appearances, settle: 1, testName: testName)
    }

    private func assertFriends(
        _ state: FriendsUiState,
        named name: String,
        appearances: [SnapshotAppearance] = .standard,
        testName: String = #function
    ) {
        let screen = NavigationStack {
            FriendsContent(state: state, query: .constant(state.query))
                .itmoDetailHeader(
                    title: AppStrings.string("friends_title"),
                    subtitle: (state.lists as? FriendListsContent)?.subtitle?.resolved
                )
        }
        assertScreenAppearances(of: screen, named: name, appearances: appearances, settle: 1, testName: testName)
    }

    private func assertCard(
        _ state: any UserProfileUiState,
        named name: String,
        appearances: [SnapshotAppearance] = .standard,
        height: CGFloat = SnapshotMatrix.screenHeight,
        testName: String = #function
    ) {
        let screen = NavigationStack {
            UserProfileContent(state: state)
                .userProfileBar(state as? UserProfileUiStateContent) { _ in }
        }
        assertScreenAppearances(of: screen, named: name, appearances: appearances, height: height, settle: 1, testName: testName)
    }
}
