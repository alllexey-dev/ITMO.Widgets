import Shared
import SwiftUI

/// The scores sheet (`AppRoutes.SheetScores`, `sheet_scores_title`, docs/features/sheet-scores.md) over the shared
/// `SheetScoresViewModel`: one question per step, the own row among several, the tab to look in and its rows, then
/// the total with the AI card, the list of totals and the ways, the column list and the sum. It closes itself once a total is saved or
/// nothing changes; a failed save says why over it.
struct SheetScoresSheetView: View {
    let scores: SheetScoresArgs
    @Environment(\.dismiss) private var dismiss
    @State private var model: ObservableViewModel<SheetScoresViewModel, SheetScoresUiState>
    @State private var messages = ScheduleMessages()

    init(scores: SheetScoresArgs) {
        self.scores = scores
        _model = State(initialValue: ObservableViewModel(state: \.uiState) { store in
            let parameters = SheetScoresIosParameters.shared.viewModel(args: scores)
            guard let model = store.resolve(type: SheetScoresViewModel.self, parameters: parameters)
                as? SheetScoresViewModel else {
                preconditionFailure("Koin resolved no SheetScoresViewModel")
            }
            return model
        })
    }

    var body: some View {
        ItmoSheet(title: AppStrings.string("sheet_scores_title"), height: .tall) {
            SheetScoresContent(subject: scores.subjectName, state: model.state, actions: actions)
        }
        .observing(model)
        .onChange(of: model.state is SheetScoresUiStateDone, initial: true) { _, done in
            if done { dismiss() }
        }
        .onEvents(of: model, \.events) { event in
            if let failed = event as? SheetScoresEventSaveFailed { messages.show(failed.text.resolved) }
        }
        .scheduleMessages(messages)
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("recordbook.sheetScores")
    }

    private var actions: SheetScoresContentActions {
        let viewModel = model.viewModel
        return SheetScoresContentActions(
            retry: { viewModel.refresh(mode: .force) },
            pickRow: { viewModel.pickRow(match: $0) },
            pickTab: { viewModel.pickTab(tab: $0) },
            select: { viewModel.select(option: $0) },
            openColumns: { viewModel.openColumns() },
            openSum: { viewModel.openSum() },
            pickColumn: { viewModel.pickColumn(cell: $0) },
            toggleSum: { viewModel.toggleSum(cell: $0) },
            finishSum: { viewModel.finishSum() },
            analyze: { viewModel.analyze() },
            save: { viewModel.save() },
            back: { viewModel.back() }
        )
    }
}

/// What the sheet's rows and buttons ask the ViewModel; snapshot tests pass no-ops.
struct SheetScoresContentActions {
    var retry: () -> Void = {}
    var pickRow: (SheetRowMatch) -> Void = { _ in }
    var pickTab: (SheetTab) -> Void = { _ in }
    var select: (TotalOption) -> Void = { _ in }
    var openColumns: () -> Void = {}
    var openSum: () -> Void = {}
    var pickColumn: (SheetCell) -> Void = { _ in }
    var toggleSum: (SheetCell) -> Void = { _ in }
    var finishSum: () -> Void = {}
    var analyze: () -> Void = {}
    var save: () -> Void = {}
    var back: () -> Void = {}
}

/// The sheet without the ViewModel: the subject, then loading, a failure (a retry only without a connection), the
/// rows or tabs to choose from, or the total's pages. Stateless but for the name search, the tab of a column page and
/// the open folds. A step inside the sheet (a tab's rows, a column page) gets `common_back` in the bar; a column page
/// names itself in a header, so the bar keeps its short `sheet_scores_title` beside back, close and the button.
struct SheetScoresContent: View {
    let subject: String
    let state: SheetScoresUiState
    var actions = SheetScoresContentActions()

    private var canGoBack: Bool {
        if state is SheetScoresUiStatePickTabRow { return true }
        if let total = state as? SheetScoresUiStatePickTotal { return total.page != .overview }
        return false
    }

    var body: some View {
        Text(verbatim: subject)
            .font(.itmo(.bodyMedium))
            .foregroundStyle(.secondary)
            .toolbar {
                if canGoBack {
                    ToolbarItem(placement: .topBarLeading) {
                        Button(action: actions.back) {
                            AppSymbol.chevronLeft.image
                        }
                        .accessibilityLabel(Text(verbatim: AppStrings.string("common_back")))
                        .accessibilityIdentifier("sheetScores.back")
                    }
                }
            }
        switch onEnum(of: state) {
        case .loading:
            ItmoLoadingView().frame(minHeight: 288)
        case let .failed(failed):
            let title = failed.status.text()?.resolved ?? AppStrings.string("sheet_scores_offline")
            if failed.status == .network {
                ItmoErrorView(title: title, retry: actions.retry)
            } else {
                ItmoEmptyView(symbol: .error, title: title, description: failed.status.reason()?.resolved)
            }
        case let .pickRow(pick):
            SheetRowChoice(
                rows: pick.candidates, note: AppStrings.string("sheet_scores_pick_row_note"), withTab: true,
                pick: actions.pickRow
            )
        case let .pickTabRow(pick):
            SheetRowChoice(rows: pick.rows, note: nil, withTab: false, pick: actions.pickRow)
        case let .pickTab(pick):
            SheetQuestion(title: AppStrings.string("sheet_scores_pick_tab"), note: AppStrings.string("sheet_scores_pick_tab_note"))
            ItmoListGroup(inset: 16) {
                ForEach(pick.tabs, id: \.gid) { tab in
                    ItmoRow(
                        title: tab.name.isEmpty ? AppStrings.string("sheet_scores_tab_untitled") : tab.name,
                        chevron: true
                    ) { actions.pickTab(tab) }
                }
            }
        case let .pickTotal(total):
            switch total.page {
            case .columns: SheetColumnsPage(state: total, pick: actions.pickColumn)
            case .sum: SheetSumPage(state: total, actions: actions)
            default: SheetTotalOverview(state: total, actions: actions)
            }
        case .done:
            EmptyView()
        }
    }
}

/// A step's question over the line that says why it is asked.
private struct SheetQuestion: View {
    let title: String
    var note: String?

    var body: some View {
        VStack(alignment: .leading, spacing: ItmoSpacing.related) {
            ItmoSectionHeader(title: title)
            if let note {
                Text(verbatim: note)
                    .font(.itmo(.bodyMedium))
                    .foregroundStyle(.secondary)
                    .padding(.horizontal, ItmoSpacing.related)
            }
        }
    }
}

/// `sheet_scores_pick_row`: the people to choose from; more than eight get the name search.
private struct SheetRowChoice: View {
    let rows: [SheetRowMatch]
    let note: String?
    let withTab: Bool
    let pick: (SheetRowMatch) -> Void
    @State private var query = ""

    var body: some View {
        SheetQuestion(title: AppStrings.string("sheet_scores_pick_row"), note: note)
        if rows.count > 8 {
            ItmoSearchField(
                placeholder: AppStrings.string("sheet_scores_search_hint"),
                query: $query,
                clearLabel: AppStrings.string("sheet_scores_search_clear")
            )
        }
        let needle = SheetText.shared.normalize(text: query)
        let shown = needle.isEmpty ? rows : rows.filter { SheetText.shared.normalize(text: $0.label).contains(needle) }
        if shown.isEmpty {
            ItmoGroupNote(text: AppStrings.string("sheet_scores_search_empty"))
        } else {
            ItmoListGroup(inset: 16) {
                ForEach(shown.indices, id: \.self) { index in
                    let row = shown[index]
                    ItmoRow(title: row.label, subtitle: withTab && !row.tab.name.isEmpty ? row.tab.name : nil) { pick(row) }
                }
            }
        }
    }
}

/// The total: `sheet_total_label` on top (the chosen value and its source, or a dash and why there is none), then
/// under `sheet_total_source` the AI's card for a shared sheet, the ready totals as one list with a check on the chosen
/// one and the ways to another one. Every total keeps its place whatever is chosen; `sheet_scores_save` or
/// `sheet_total_done` in the bar.
private struct SheetTotalOverview: View {
    let state: SheetScoresUiStatePickTotal
    let actions: SheetScoresContentActions

    var body: some View {
        let totals = state.totals
        VStack(alignment: .leading, spacing: ItmoSpacing.content) {
            SheetTotalCard(value: state.hero.value, source: state.hero.source.resolved, sourceLines: 2)
            ItmoSectionHeader(title: AppStrings.string("sheet_total_source"))
            if let card = state.aiCard {
                SheetAiCardView(card: card, select: actions.select, analyze: actions.analyze)
            }
            if !totals.isEmpty {
                ItmoListGroup(inset: 16) {
                    ForEach(totals.indices, id: \.self) { index in
                        SheetTotalRowView(total: totals[index], select: actions.select)
                    }
                }
            }
            ItmoListGroup {
                ItmoRow(
                    title: AppStrings.string(
                        totals.contains { $0.option is TotalOptionColumn } ? "sheet_total_other_column" : "sheet_total_pick_column"
                    ),
                    symbol: .table, tone: .neutral, chevron: true,
                    action: actions.openColumns
                )
                .accessibilityIdentifier("sheetScores.columns")
                ItmoRow(
                    title: AppStrings.string("sheet_scores_sum_mode"), symbol: .add, tone: .neutral, chevron: true,
                    action: actions.openSum
                )
                .accessibilityIdentifier("sheetScores.sum")
            }
        }
        .toolbar {
            if let action = state.action {
                ToolbarItem(placement: .confirmationAction) {
                    Button(AppStrings.string(action == .save ? "sheet_scores_save" : "sheet_total_done"), action: actions.save)
                        .accessibilityIdentifier("sheetScores.save")
                }
            }
        }
    }
}

/// The check of the chosen total: drawn on every row and card, so a choice changes no width.
private struct SheetChosenMark: View {
    let chosen: Bool

    var body: some View {
        AppSymbol.check.image
            .font(.itmo(.bodyLarge, emphasized: true))
            .foregroundStyle(ItmoColor.primary)
            .opacity(chosen ? 1 : 0)
            .accessibilityHidden(true)
    }
}

/// A ready total: what it is, its value and the check when it is the chosen one; an unsure automatic total says what
/// to check in the warning colour.
private struct SheetTotalRowView: View {
    let total: SheetTotalRow
    let select: (TotalOption) -> Void

    var body: some View {
        Button { select(total.option) } label: {
            HStack(spacing: ItmoSpacing.content) {
                VStack(alignment: .leading, spacing: 1) {
                    Text(verbatim: total.title.resolved).font(.itmo(.bodyLarge))
                    if let subtitle = total.subtitle {
                        Text(verbatim: subtitle.resolved).font(.itmo(.bodyMedium)).foregroundStyle(.secondary)
                    }
                    if let check = total.check {
                        Text(verbatim: check.resolved).font(.itmo(.bodyMedium)).foregroundStyle(ItmoColor.warning)
                    }
                }
                .multilineTextAlignment(.leading)
                Spacer(minLength: ItmoSpacing.compact)
                Text(verbatim: total.value).font(.itmo(.bodyLarge)).monospacedDigit().foregroundStyle(.secondary)
                SheetChosenMark(chosen: total.selected)
            }
            .padding(.horizontal, ItmoKit.padding)
            .padding(.vertical, 11)
            .frame(minHeight: 52)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(total.selected ? .isSelected : [])
    }
}

/// `sheet_total_ai`, the one tinted card of the step. Without a rule: what the AI does (or that it runs, or why it gave
/// nothing) and `sheet_ai_analyze` with its own progress. With one the card is a total to choose: the formula in
/// words, the own value and the check, then the teacher's total, a line about an ask, `sheet_ai_more` and
/// `sheet_ai_recompute`.
private struct SheetAiCardView: View {
    let card: SheetAiCard
    let select: (TotalOption) -> Void
    let analyze: () -> Void
    @State private var showsDetails = false

    var body: some View {
        ItmoCard(tone: .primary) {
            if let option = card.option {
                Button { select(option) } label: { header.contentShape(.rect) }
                    .buttonStyle(.plain)
                    .accessibilityElement(children: .combine)
                    .accessibilityAddTraits(card.selected ? .isSelected : [])
                    .accessibilityIdentifier("sheetScores.ai.total")
            } else {
                header.accessibilityElement(children: .combine)
            }
            if let official = card.official {
                Text(verbatim: official.resolved).font(.itmo(.bodyMedium)).foregroundStyle(.secondary)
            }
            if let status = card.status {
                Text(verbatim: status.resolved).font(.itmo(.bodyMedium)).foregroundStyle(.secondary)
            }
            if showsDetails {
                ForEach(card.details.indices, id: \.self) { index in
                    Text(verbatim: card.details[index].resolved).font(.itmo(.bodySmall)).foregroundStyle(.secondary)
                }
            }
            if let ask = card.ask, !ask.again {
                askButton(title: "sheet_ai_analyze", running: ask.running, identifier: "sheetScores.ai.analyze")
                    .buttonStyle(.bordered)
                    .controlSize(.small)
                    .itmoTint()
                    .padding(.top, ItmoSpacing.related)
            } else if card.option != nil {
                ViewThatFits(in: .horizontal) {
                    HStack(spacing: ItmoSpacing.group) { links }
                    VStack(alignment: .leading, spacing: 0) { links }
                }
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("sheetScores.ai")
    }

    private var header: some View {
        HStack(spacing: ItmoSpacing.content) {
            VStack(alignment: .leading, spacing: 1) {
                HStack(spacing: ItmoSpacing.related) {
                    AppSymbol.autoAwesome.image.accessibilityHidden(true)
                    Text(verbatim: AppStrings.string("sheet_total_ai"))
                }
                .font(.itmo(.bodyLarge, emphasized: true))
                .foregroundStyle(ItmoColor.primary)
                Text(verbatim: card.subtitle.resolved).font(.itmo(.bodyMedium)).foregroundStyle(.secondary)
            }
            .multilineTextAlignment(.leading)
            Spacer(minLength: ItmoSpacing.compact)
            if card.option != nil {
                Text(verbatim: card.value ?? AppStrings.string("sheet_scores_empty_cell"))
                    .font(.itmo(.bodyLarge))
                    .monospacedDigit()
                SheetChosenMark(chosen: card.selected)
            }
        }
    }

    @ViewBuilder private var links: some View {
        if !card.details.isEmpty {
            Button(AppStrings.string(showsDetails ? "sheet_ai_less" : "sheet_ai_more")) { showsDetails.toggle() }
                .buttonStyle(.borderless)
                .itmoTint()
                .frame(minHeight: ItmoMetrics.touchTarget)
                .accessibilityIdentifier("sheetScores.ai.details")
        }
        if let ask = card.ask {
            askButton(title: "sheet_ai_recompute", running: ask.running, identifier: "sheetScores.ai.recompute")
                .buttonStyle(.borderless)
                .itmoTint()
                .frame(minHeight: ItmoMetrics.touchTarget)
        }
    }

    /// The button that asks the AI: while it runs a spinner stands in place of its title and taps are ignored.
    private func askButton(title: String, running: Bool, identifier: String) -> some View {
        Button(action: analyze) {
            Text(verbatim: AppStrings.string(title))
                .opacity(running ? 0 : 1)
                .overlay { if running { ProgressView().controlSize(.small) } }
        }
        .allowsHitTesting(!running)
        .accessibilityLabel(Text(verbatim: AppStrings.string(title)))
        .accessibilityIdentifier(identifier)
    }
}

/// `sheet_total_label`: the number over where it comes from. On the overview the source keeps `sourceLines` lines, so
/// the card is as tall for a short column as for a long one and nothing under it moves when another total is chosen.
private struct SheetTotalCard: View {
    let value: String?
    let source: String
    var sourceLines = 1

    var body: some View {
        ItmoCard {
            VStack(alignment: .leading, spacing: 2) {
                Text(verbatim: AppStrings.string("sheet_total_label")).font(.itmo(.labelLarge)).foregroundStyle(.secondary)
                Text(verbatim: value ?? AppStrings.string("sheet_scores_empty_cell"))
                    .font(.itmo(.displaySmall))
                    .monospacedDigit()
                Text(verbatim: source)
                    .font(.itmo(.bodyMedium))
                    .foregroundStyle(.secondary)
                    .lineLimit(sourceLines...)
            }
            .accessibilityElement(children: .combine)
        }
        .accessibilityIdentifier("sheetScores.hero")
    }
}

/// The tabs of a column page when the own row is in several.
private struct SheetTabChips: View {
    let tabs: [SheetTab]
    @Binding var index: Int

    var body: some View {
        if tabs.count > 1 {
            ItmoChips(chips: tabs.indices.map { at in
                ItmoChip(
                    label: tabs[at].name.isEmpty ? AppStrings.string("sheet_scores_tab_untitled") : tabs[at].name,
                    selected: at == index
                )
            }) { index = $0 }
        }
    }
}

/// `sheet_total_pick_column`: every column of the own row by tab, the chosen one checked, the empty ones folded; a
/// tap picks it and returns to the total.
private struct SheetColumnsPage: View {
    let state: SheetScoresUiStatePickTotal
    let pick: (SheetCell) -> Void
    @State private var tabIndex: Int?
    @State private var emptyOpen = false

    private var selected: SheetCell? { (state.selection as? TotalOptionColumn)?.cell }

    var body: some View {
        let tabs = state.tabs
        let index = tabIndex ?? selected.flatMap { cell in tabs.firstIndex { $0 == cell.tab } } ?? 0
        VStack(alignment: .leading, spacing: ItmoSpacing.content) {
            ItmoSectionHeader(title: AppStrings.string("sheet_total_pick_column"))
            SheetTabChips(tabs: tabs, index: Binding(get: { index }, set: { tabIndex = $0 }))
            if tabs.indices.contains(index) {
                let tab = tabs[index]
                let filled = state.filledColumns(tab: tab)
                let empty = state.emptyColumns(tab: tab)
                if !filled.isEmpty {
                    ItmoListGroup(inset: 16) {
                        ForEach(filled, id: \.cell.key) { option in row(option.cell) }
                    }
                }
                if !empty.isEmpty {
                    ItmoListGroup(inset: 16) {
                        ItmoRow(
                            title: AppStrings.string("sheet_scores_empty_columns"),
                            trailing: "\(empty.count)",
                            action: { emptyOpen.toggle() }
                        )
                        .accessory {
                            AppSymbol.expandMore.image
                                .rotationEffect(.degrees(emptyOpen ? 180 : 0))
                                .foregroundStyle(.secondary)
                                .accessibilityHidden(true)
                        }
                        .accessibilityIdentifier("sheetScores.emptyColumns")
                        if emptyOpen {
                            ForEach(empty, id: \.cell.key) { option in row(option.cell) }
                        }
                    }
                }
            }
        }
    }

    private func row(_ cell: SheetCell) -> some View {
        let chosen = cell == selected
        return ItmoRow(
            title: SheetScoresUiStateKt.shortTitle(cell: cell).resolved,
            subtitle: SheetScoresUiStateKt.groupTitle(cell: cell)?.resolved,
            trailing: cell.value.isEmpty ? AppStrings.string("sheet_scores_empty_cell") : cell.value,
            action: { pick(cell) }
        )
        .accessory { SheetChosenMark(chosen: chosen) }
        .accessibilityAddTraits(chosen ? .isSelected : [])
    }
}

/// `sheet_scores_sum_mode`: the live sum on top as the total it would be, then the columns with points, each with a
/// check; `sheet_total_done` in the bar once two are checked.
private struct SheetSumPage: View {
    let state: SheetScoresUiStatePickTotal
    let actions: SheetScoresContentActions
    @State private var tabIndex: Int?

    var body: some View {
        let tabs = state.tabs
        let index = tabIndex ?? state.summed.first.flatMap { cell in tabs.firstIndex { $0 == cell.tab } } ?? 0
        VStack(alignment: .leading, spacing: ItmoSpacing.content) {
            ItmoSectionHeader(title: AppStrings.string("sheet_scores_sum_mode"))
            SheetTotalCard(value: state.sum, source: state.sumText?.resolved ?? AppStrings.string("sheet_scores_sum_hint"))
            SheetTabChips(tabs: tabs, index: Binding(get: { index }, set: { tabIndex = $0 }))
            if tabs.indices.contains(index) {
                let columns = state.sumColumns(tab: tabs[index])
                if !columns.isEmpty {
                    ItmoListGroup(inset: 16) {
                        ForEach(columns, id: \.cell.key) { option in sumRow(option.cell) }
                    }
                }
            }
        }
        .toolbar {
            ToolbarItem(placement: .confirmationAction) {
                Button(AppStrings.string("sheet_total_done"), action: actions.finishSum)
                    .disabled(!state.canFinishSum)
                    .accessibilityIdentifier("sheetScores.save")
            }
        }
    }

    private func sumRow(_ cell: SheetCell) -> some View {
        let checked = state.summed.contains(cell)
        return ItmoRow(
            title: SheetScoresUiStateKt.shortTitle(cell: cell).resolved,
            subtitle: SheetScoresUiStateKt.groupTitle(cell: cell)?.resolved,
            trailing: cell.value.isEmpty ? AppStrings.string("sheet_scores_empty_cell") : cell.value,
            action: { actions.toggleSum(cell) }
        )
        .accessory { SheetChosenMark(chosen: checked) }
        .accessibilityAddTraits(checked ? .isSelected : [])
    }
}

private extension SheetCell {
    /// The same cell across readings: its tab and column.
    var key: String { "\(tab.gid):\(column)" }
}
