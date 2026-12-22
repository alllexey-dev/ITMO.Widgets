import Shared
import SnapshotTesting
import SwiftUI
import XCTest
@testable import ITMOWidgets

/// The subject links sheets on the shared `SubjectLinksSamples` and `LinkEditorSamples` (the Compose previews'
/// samples): all links with votes, restricted votes, own links, empty and failed; a link's actions for an own rejected
/// link and another student's Google Sheet; the editor of a new link, of an own link and without the connection; the
/// report of a link.
@MainActor
final class LinksSnapshotTests: XCTestCase {
    private let links = SubjectLinksSamples.shared
    private let editor = LinkEditorSamples.shared

    func testAllLinks() {
        assertAllLinks(links.content, named: "all", appearances: .largeText)
    }

    func testAllLinksWithoutVoting() {
        assertAllLinks(links.restricted, named: "all-restricted")
    }

    func testOwnLinks() {
        assertAllLinks(links.own, named: "all-own")
    }

    func testNoLinks() {
        assertAllLinks(links.empty, named: "all-empty")
    }

    func testLinksFailed() {
        assertAllLinks(links.error, named: "all-error")
    }

    func testActionsOfAnOwnRejectedLink() {
        assertActions("own-rejected", named: "actions-own")
    }

    func testActionsOfAnotherStudentsSheet() {
        assertActions("others-sheet", named: "actions-shared")
    }

    func testNewLink() {
        assertSheet(editorForm(editor.new), named: "editor-new", appearances: .largeText)
    }

    func testEditOwnLink() {
        assertSheet(editorForm(editor.edit, title: "links_editor_edit"), named: "editor-edit")
    }

    func testNewLinkWithoutTheConnection() {
        assertSheet(editorForm(editor.offline), named: "editor-offline")
    }

    func testNotAnHttpsAddress() {
        assertSheet(editorForm(editor.urlError), named: "editor-url-error")
    }

    // On the small snapshot phone this section is below the fold. Render it in the same Form,
    // without the address and category fields pushing the choices out of the picture.
    func testEditorMatchAll() {
        assertScreenAppearances(of: audiences(editor.matchAll), named: "editor-match-all", height: 800)
    }

    func testEditorMatchFlow() {
        assertScreenAppearances(of: audiences(editor.matchFlow), named: "editor-match-flow", appearances: .themed)
    }

    func testEditorMatchScale() {
        assertScreenAppearances(of: audiences(editor.matchScale), named: "editor-match-scale", appearances: .themed)
    }

    func testEditorMatchPrivate() {
        assertScreenAppearances(of: audiences(editor.matchPrivate), named: "editor-match-private", appearances: .themed)
        assertScreenAppearances(of: audiences(editor.matchAllUnknown), named: "editor-match-all-unknown")
    }

    func testEditorMatchFull() {
        assertScreenAppearances(of: audiences(editor.matchFull), named: "editor-match-full", appearances: .themed)
    }

    func testEditorMatching() {
        assertScreenAppearances(of: audiences(editor.matching), named: "editor-matching")
    }

    func testEditorMatchTimeout() {
        assertScreenAppearances(of: audiences(editor.matchTimeout), named: "editor-match-timeout", height: 800)
        assertScreenAppearances(
            of: audiences(editor.matchTimeout), named: "editor-match-timeout", appearances: [.lightAX1],
            width: 320, height: 1200
        )
    }

    func testEditorMatchMismatch() {
        assertScreenAppearances(of: audiences(editor.matchMismatch), named: "editor-match-mismatch", height: 800)
    }

    func testEditorMatchOnANarrowScreenWithLargeText() {
        assertScreenAppearances(
            of: audiences(editor.matchAll), named: "editor-match-narrow", appearances: [.lightAX1],
            width: 320, height: 1400
        )
    }

    private func audiences(_ state: LinkEditorUiState) -> some View {
        Form {
            LinkEditorAudiences(state: state, audience: { _ in }, useSuggested: {}, keep: {})
        }
        .progressViewStyle(StillSpinnerStyle())
        .itmoTint()
        .disabled(state.saving)
    }

    func testReport() {
        let form = NavigationStack {
            ReportLinkForm(reason: .constant(.wrongSubject), comment: .constant("Ссылка на курс другого семестра"))
                .navigationTitle(Text(verbatim: AppStrings.string("links_report_title")))
                .navigationBarTitleDisplayMode(.inline)
        }
        assertSheet(form, named: "report")
    }

    private func assertAllLinks(
        _ state: SubjectLinksUiState,
        named name: String,
        appearances: [SnapshotAppearance] = .standard,
        testName: String = #function
    ) {
        let sheet = ItmoSheet(title: AppStrings.string("links_title"), height: .tall) {
            SubjectLinksContent(subject: links.scope.subjectName, state: state)
        }
        .progressViewStyle(StillSpinnerStyle())
        assertSheet(sheet, named: name, appearances: appearances, testName: testName)
    }

    private func assertActions(
        _ linkId: String,
        named name: String,
        appearances: [SnapshotAppearance] = .standard,
        testName: String = #function
    ) {
        guard let model = links.content.linkActions(linkId: linkId) else { return XCTFail("no link \(linkId)") }
        let sheet = ItmoSheet(title: AppStrings.string("links_actions")) { LinkActionsContent(model: model) }
        assertSheet(sheet, named: name, appearances: appearances, testName: testName)
    }

    private func editorForm(_ state: LinkEditorUiState, title: String = "links_editor_new") -> some View {
        NavigationStack {
            LinkEditorForm(state: state, url: .constant(state.url), title: .constant(state.title))
                .navigationTitle(Text(verbatim: AppStrings.string(title)))
                .navigationBarTitleDisplayMode(.inline)
        }
    }

    private func assertSheet<Sheet: View>(
        _ sheet: Sheet,
        named name: String,
        appearances: [SnapshotAppearance] = .standard,
        testName: String = #function
    ) {
        let screen = Color(.systemGroupedBackground).sheet(isPresented: .constant(true)) { sheet }
        assertScreenAppearances(of: screen, named: name, appearances: appearances, settle: 2, testName: testName)
    }
}
