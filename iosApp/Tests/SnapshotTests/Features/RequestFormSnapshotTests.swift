import Shared
import SnapshotTesting
import SwiftUI
import XCTest
@testable import ITMOWidgets

/// `requests_new` and a native request form under the native bar on the shared states of `RequestFormSamples`: the
/// catalog (a small one; one as long as my.itmo's live catalog as it opens, also its first screen at an
/// accessibility text size, with a category in the middle unfolded, searched, and with nothing found; empty, failed); the fields of every kind (also at an accessibility text size) and with problems
/// (a required field, a refusal without a field, options that failed, an update running); the confirmation, sending
/// and refused; the results (filed, filed after a lost answer, not in the list, nobody can tell); a template that
/// does not take requests now and one that is filed only on my.itmo; file fields in each state with the template's
/// attachments, two blocks with errors, the search and the multiple-choice pickers, and the confirmation of a status
/// template. Drawn without the ViewModel, 375 pt wide.
@MainActor
final class RequestFormSnapshotTests: XCTestCase {
    private let samples = RequestFormSamples.shared

    func testCatalog() {
        assertCatalog(samples.catalog, named: "catalog", appearances: .largeText)
    }

    func testCatalogLong() {
        assertCatalog(samples.catalogLong, named: "catalog-long", height: 1250)
    }

    /// The first screen of the long catalog at AX1: the headers and the long names must not break.
    func testCatalogLongLargeText() {
        assertCatalog(samples.catalogLong, named: "catalog-long", appearances: [.lightAX1])
    }

    func testCatalogLongExpanded() {
        assertCatalog(samples.catalogLongExpanded, named: "catalog-long-expanded", height: 2000)
    }

    func testCatalogSearch() {
        assertCatalog(samples.catalogSearch, named: "catalog-search", height: 1500)
    }

    func testCatalogNothingFound() {
        assertCatalog(samples.catalogNothingFound, named: "catalog-nothing-found")
    }

    func testCatalogEmpty() {
        assertCatalog(samples.catalogEmpty, named: "catalog-empty")
    }

    func testCatalogFailed() {
        assertCatalog(samples.catalogFailed, named: "catalog-failed")
    }

    func testEditing() {
        assertForm(samples.editing, named: "editing", appearances: .largeText)
    }

    func testProblems() {
        assertForm(samples.editingProblems, named: "problems")
    }

    func testConfirming() {
        assertForm(samples.confirming, named: "confirming")
    }

    func testSending() {
        assertForm(samples.sending, named: "sending")
    }

    func testRefused() {
        assertForm(samples.refused, named: "refused")
    }

    func testFiled() {
        assertForm(samples.filed, named: "filed")
    }

    func testFiledAfterLostAnswer() {
        assertForm(samples.filedAfterLostAnswer, named: "filed-lost")
    }

    func testNotInList() {
        assertForm(samples.notInList, named: "not-in-list")
    }

    func testUnknown() {
        assertForm(samples.unknown, named: "unknown")
    }

    func testClosed() {
        assertForm(samples.closed, named: "closed")
    }

    func testOnWebsite() {
        assertForm(samples.onWebsite, named: "website")
    }

    /// A file field in each state (empty, uploading, uploaded with a long name, failed with retry, over the limit)
    /// under the template's attachments.
    func testFiles() {
        assertForm(samples.editingFiles, named: "files", appearances: .largeText, height: 1500)
    }

    /// Two blocks of a `multiple_field`, the second with My ITMO's error on a sub-field and on the whole block.
    func testBlocks() {
        assertForm(samples.editingBlocks, named: "blocks", height: 2000)
    }

    /// The confirmation of a status template: its full name stands out.
    func testConfirmingStatus() {
        assertForm(samples.confirmingStatus, named: "confirming-status", appearances: .largeText)
    }

    /// The search of a long dictionary with my.itmo's results, one chosen, and with nothing found.
    func testSearchPicker() {
        let editing = samples.searchPicker.content as! RequestFormContentEditing
        let field = editing.fields[0]
        assertScreenAppearances(
            of: RequestSearchPicker(field: field, search: editing.search!, actions: RequestFormContentActions()),
            named: "search-picker", settle: 1
        )
        assertScreenAppearances(
            of: RequestSearchPicker(field: field, search: samples.searchNothing, actions: RequestFormContentActions()),
            named: "search-picker-nothing", settle: 1
        )
    }

    /// A multiple choice with two options checked.
    func testMultipleChoicePicker() {
        assertScreenAppearances(
            of: RequestFieldPicker(
                field: samples.multipleChoice, today: RequestFormMoment(year: 2026, month: 12, day: 15, hour: 0, minute: 0),
                actions: RequestFormContentActions()
            ),
            named: "multiple-picker", settle: 1
        )
    }

    private func assertCatalog(
        _ state: RequestCatalogUiState,
        named name: String,
        appearances: [SnapshotAppearance] = .standard,
        height: CGFloat = SnapshotMatrix.screenHeight,
        testName: String = #function
    ) {
        let screen = NavigationStack {
            RequestCatalogContentView(state: state, query: .constant(state.query))
                .itmoDetailHeader(title: AppStrings.string("requests_new"), subtitle: nil)
        }
        assertScreenAppearances(
            of: screen, named: name, appearances: appearances, height: height, settle: 1, testName: testName
        )
    }

    private func assertForm(
        _ state: RequestFormUiState,
        named name: String,
        appearances: [SnapshotAppearance] = .standard,
        height: CGFloat = SnapshotMatrix.screenHeight,
        testName: String = #function
    ) {
        let screen = NavigationStack {
            RequestFormContentView(state: state)
                .itmoDetailHeader(title: AppStrings.string("requests_new"), subtitle: nil)
        }
        assertScreenAppearances(
            of: screen, named: name, appearances: appearances, height: height, settle: 1, testName: testName
        )
    }
}
