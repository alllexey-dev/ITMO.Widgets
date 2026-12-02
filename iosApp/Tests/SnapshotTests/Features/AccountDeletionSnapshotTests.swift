import Shared
import SnapshotTesting
import SwiftUI
import XCTest
@testable import ITMOWidgets

/// The account deletion screen as Android's `AccountDeletionScreen_<state>` references: the facts, a refused sign-in of
/// another account, and the done state. `AccountDeletionContent` is rendered under the pushed header, in a window.
@MainActor
final class AccountDeletionSnapshotTests: XCTestCase {
    func testAbout() {
        assertPushed(AccountDeletionContent(state: state()), named: "about", height: 1500)
    }

    func testOtherAccount() {
        let notice = DeletionNotice(
            title: UiTextRes(key: "pair_other_account_title", arguments: []),
            text: UiTextRes(key: "delete_other_account_text", arguments: []),
            error: true
        )
        assertPushed(
            AccountDeletionContent(state: state(notice: notice)),
            named: "other-account",
            appearances: [.light, .dark],
            height: 1700
        )
    }

    func testDeleted() {
        assertPushed(
            AccountDeletionContent(state: state(step: AccountDeletionStepDeleted.shared)),
            named: "deleted",
            appearances: [.light, .dark]
        )
    }

    private func state(
        step: AccountDeletionStep = AccountDeletionStepAbout.shared,
        notice: DeletionNotice? = nil
    ) -> AccountDeletionUiState {
        AccountDeletionUiState(step: step, notice: notice, busy: false)
    }

    private func assertPushed<Content: View>(
        _ content: Content,
        named name: String,
        appearances: [SnapshotAppearance] = SnapshotAppearance.all,
        height: CGFloat = SnapshotMatrix.screenHeight,
        testName: String = #function
    ) {
        let screen = NavigationStack {
            content.itmoDetailHeader(title: AppStrings.string("delete_title"), subtitle: nil)
        }
        assertScreenAppearances(
            of: screen, named: name, appearances: appearances, height: height, settle: 1, testName: testName
        )
    }
}
