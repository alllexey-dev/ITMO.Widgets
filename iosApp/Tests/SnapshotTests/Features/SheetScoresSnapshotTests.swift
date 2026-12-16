import Shared
import SnapshotTesting
import SwiftUI
import XCTest
@testable import ITMOWidgets

/// The scores sheet at its tall height on the shared states of `SheetScoresPreviewSamples` (the Compose previews'
/// samples): the total sure, to check, hand-picked and missing, the column list, the sum, the AI card offering,
/// running and failed, its rule chosen and not chosen, the own rows, loading and a failure.
@MainActor
final class SheetScoresSnapshotTests: XCTestCase {
    private let samples = SheetScoresPreviewSamples.shared

    func testTotal() {
        assertSheet(samples.pickTotal, named: "total", appearances: .largeText)
    }

    func testTotalToCheck() {
        assertSheet(samples.pickTotalCheck, named: "total-check")
    }

    func testTotalPickedByHand() {
        assertSheet(samples.pickTotalManual, named: "total-manual")
    }

    func testNoTotal() {
        assertSheet(samples.pickTotalNone, named: "total-none")
    }

    func testEveryCell() {
        assertSheet(samples.pickColumns, named: "cells")
    }

    func testSum() {
        assertSheet(samples.pickSum, named: "sum")
    }

    func testAiOffer() {
        assertSheet(samples.pickTotalAiOffer, named: "ai-offer")
    }

    func testAiProposal() {
        assertSheet(samples.pickTotalAi, named: "ai-proposal")
    }

    func testAiRunning() {
        assertSheet(samples.pickTotalAiRunning, named: "ai-running")
    }

    func testAiKnown() {
        assertSheet(samples.pickTotalAiKnown, named: "ai-known")
    }

    func testAiFailed() {
        assertSheet(samples.pickTotalAiFailed, named: "ai-failed")
    }

    func testRows() {
        assertSheet(samples.pickTabRow, named: "rows")
    }

    func testLoading() {
        assertSheet(SheetScoresUiStateLoading.shared, named: "loading")
    }

    func testOffline() {
        assertSheet(SheetScoresUiStateFailed(status: .network), named: "offline")
    }

    private func assertSheet(
        _ state: SheetScoresUiState,
        named name: String,
        appearances: [SnapshotAppearance] = .standard,
        file: StaticString = #filePath,
        testName: String = #function,
        line: UInt = #line
    ) {
        let screen = Color(.systemGroupedBackground).sheet(isPresented: .constant(true)) {
            ItmoSheet(title: AppStrings.string("sheet_scores_title"), height: .tall) {
                SheetScoresContent(subject: SheetScoresPreviewSamples.shared.SUBJECT, state: state)
            }
            .progressViewStyle(StillSpinnerStyle())
        }
        assertScreenAppearances(
            of: screen, named: name, appearances: appearances, settle: 2.5, file: file, testName: testName, line: line
        )
    }
}
