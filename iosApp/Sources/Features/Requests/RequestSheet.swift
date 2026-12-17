import QuickLook
import Shared
import SwiftUI

/// A request's sheet (`AppRoutes.RequestDetails`, docs/features/requests.md#sheet) over the shared
/// `RequestSheetViewModel`: the name, the dates and my.itmo's status; `requests_cancel` while my.itmo says the request
/// is open, which asks first, and what the cancel ended with; the office's comment in full; the print files (the
/// application, a ready document), which a tap downloads and shows in Quick Look; the fields as entered.
struct RequestSheet: View {
    let id: Int64
    @State private var model = ObservableViewModel(RequestSheetViewModel.self, state: \.uiState)
    @State private var file: URL?

    var body: some View {
        ItmoSheet(title: AppStrings.string("requests_sheet_title"), height: .tall) {
            RequestSheetContentView(
                state: model.state,
                retry: { model.viewModel.retry() },
                open: { model.viewModel.openFile(key: $0) },
                cancel: { model.viewModel.askCancel() },
                checkCancel: { model.viewModel.checkCancelAgain() }
            )
        }
        .alert(
            Text(verbatim: AppStrings.string("requests_cancel_question")),
            isPresented: Binding(
                get: { model.state.cancelQuestion != nil },
                set: { if !$0 { model.viewModel.dismissCancel() } }
            ),
            presenting: model.state.cancelQuestion
        ) { _ in
            Button(role: .destructive) { model.viewModel.confirmCancel() } label: {
                Text(verbatim: AppStrings.string("requests_cancel"))
            }
            Button(role: .cancel) { model.viewModel.dismissCancel() } label: {
                Text(verbatim: AppStrings.string("common_back"))
            }
        } message: { question in
            Text(verbatim: question.text.resolved)
        }
        .quickLookPreview($file)
        .observing(model)
        .onEvents(of: model, \.events) { event in
            switch onEnum(of: event) {
            case let .openFile(open):
                if let url = URL(string: open.uri) {
                    file = url
                } else {
                    model.viewModel.onOpenFailed(key: open.key)
                }
            }
        }
        .onAppear { model.viewModel.start(id: id) }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("requests.sheet")
    }
}

/// The sheet's content for one `RequestSheetUiState`, without the ViewModel.
struct RequestSheetContentView: View {
    let state: RequestSheetUiState
    var retry: () -> Void = {}
    var open: (String) -> Void = { _ in }
    var cancel: () -> Void = {}
    var checkCancel: () -> Void = {}

    var body: some View {
        if let header = state.header {
            RequestSheetHeader(header: header)
        }
        if let state = state.cancel {
            RequestCancelView(cancel: state, ask: cancel, check: checkCancel)
        }
        if let notice = state.notice {
            ItmoSectionHeader(title: AppStrings.string("requests_sheet_comment"))
            ItmoListGroup {
                Text(verbatim: notice)
                    .font(.itmo(.bodyLarge))
                    .textSelection(.enabled)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(ItmoKit.padding)
            }
        }
        switch onEnum(of: state.content) {
        case .loading:
            ItmoLoadingView()
                .frame(maxWidth: .infinity)
                .padding(.vertical, ItmoSpacing.group)
                .accessibilityIdentifier("requests.sheet.loading")
        case let .failed(failed):
            ItmoErrorView(
                title: AppStrings.string("common_load_error_title"),
                description: failed.text.resolved,
                retry: retry
            )
            .accessibilityIdentifier("requests.sheet.error")
        case let .shown(shown):
            if !shown.files.isEmpty {
                ItmoSectionHeader(title: AppStrings.string("requests_sheet_files"), count: "\(shown.files.count)")
                ItmoListGroup {
                    ForEach(shown.files, id: \.key) { RequestFileView(file: $0, open: open) }
                }
            }
            ItmoSectionHeader(title: AppStrings.string("requests_sheet_fields"))
            if shown.fields.isEmpty {
                ItmoGroupNote(text: AppStrings.string("requests_sheet_no_fields"))
            } else {
                ItmoListGroup(inset: ItmoKit.padding) {
                    ForEach(Array(shown.fields.enumerated()), id: \.offset) { RequestFieldView(field: $0.element, open: open) }
                }
            }
        }
    }
}

/// The name, the dates and the status pill, read as one heading.
private struct RequestSheetHeader: View {
    let header: RequestHeader

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(verbatim: header.name)
                .font(.itmo(.titleLarge, emphasized: true))
            if let dates = header.dates {
                Text(verbatim: dates.resolved)
                    .font(.itmo(.bodyMedium))
                    .foregroundStyle(.secondary)
            }
            ItmoStatusPill(pill: ItmoPill(text: header.status.resolved, tone: header.open ? .primary : .ok))
                .padding(.top, 2)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, ItmoSpacing.related)
        .padding(.top, ItmoSpacing.compact)
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isHeader)
        .accessibilityIdentifier("requests.sheet.header")
    }
}

/// The cancel under the header: `requests_cancel` (a spinner while it is on its way) with why the last one withdrew
/// nothing; `requests_cancelled`; or a lost answer the list could not tell about, with `requests_check_again`.
private struct RequestCancelView: View {
    let cancel: RequestCancelUi
    let ask: () -> Void
    let check: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: ItmoSpacing.related) {
            switch onEnum(of: cancel) {
            case let .offered(offered):
                button("requests_cancel", inProgress: offered.inProgress, action: ask)
                    .accessibilityIdentifier("requests.sheet.cancel")
                if let problem = offered.problem {
                    note(problem.resolved, style: AnyShapeStyle(ItmoColor.error))
                }
            case let .cancelled(cancelled):
                if cancelled.pill {
                    ItmoStatusPill(pill: ItmoPill(text: AppStrings.string("requests_cancelled"), tone: .neutral))
                }
                if let text = cancelled.text {
                    note(text.resolved, style: AnyShapeStyle(.secondary))
                }
            case let .unknown(unknown):
                note(unknown.text.resolved, style: AnyShapeStyle(.primary))
                button("requests_check_again", inProgress: unknown.checking, action: check)
                    .accessibilityIdentifier("requests.sheet.cancelCheck")
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, ItmoSpacing.related)
    }

    private func button(_ key: String, inProgress: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(verbatim: AppStrings.string(key))
                .opacity(inProgress ? 0 : 1)
                .overlay { if inProgress { ProgressView() } }
                .frame(minHeight: ItmoMetrics.touchTarget)
        }
        .buttonStyle(.bordered)
        .itmoTint()
        .allowsHitTesting(!inProgress)
    }

    private func note(_ text: String, style: AnyShapeStyle) -> some View {
        Text(verbatim: text)
            .font(.itmo(.bodyMedium))
            .foregroundStyle(style)
            .fixedSize(horizontal: false, vertical: true)
            .accessibilityIdentifier("requests.sheet.cancelNote")
    }
}

/// A print file: a spinner while it loads, the reason in a pill when it failed or cannot open here.
private struct RequestFileView: View {
    let file: RequestFileRow
    let open: (String) -> Void

    var body: some View {
        let failed = file.status == .failed
        let tappable = file.status == .ready || failed
        ItmoRow(
            title: file.name.resolved,
            subtitle: file.kind.resolved,
            symbol: .attachFile,
            tone: .neutral,
            pill: file.note.map { ItmoPill(text: $0.resolved, tone: failed ? .bad : .neutral) },
            action: tappable ? { open(file.key) } : nil
        )
        .accessory {
            switch file.status {
            case .downloading:
                ProgressView()
            case .ready:
                AppSymbol.download.image.foregroundStyle(.secondary).accessibilityHidden(true)
            case .failed:
                AppSymbol.refresh.image.foregroundStyle(.secondary).accessibilityHidden(true)
            default:
                EmptyView()
            }
        }
        .accessibilityIdentifier("requests.sheet.file")
    }
}

/// A field as entered, the label over the value; an empty value, or a file my.itmo names without its data, in the
/// secondary colour. An attached file is a row that opens it; a `multiple_field` lists its numbered blocks.
private struct RequestFieldView: View {
    let field: RequestFieldRow
    let open: (String) -> Void

    var body: some View {
        if let file = field.file {
            VStack(alignment: .leading, spacing: 0) {
                Text(verbatim: field.label)
                    .font(.itmo(.bodyMedium))
                    .foregroundStyle(.secondary)
                    .padding(.horizontal, ItmoKit.padding)
                    .padding(.top, 10)
                RequestFileView(file: file, open: open)
            }
            .accessibilityIdentifier("requests.sheet.field")
        } else if !field.blocks.isEmpty {
            VStack(alignment: .leading, spacing: ItmoSpacing.content) {
                ForEach(Array(field.blocks.enumerated()), id: \.offset) { _, block in
                    VStack(alignment: .leading, spacing: 2) {
                        Text(verbatim: block.title)
                            .font(.itmo(.titleSmall, emphasized: true))
                            .accessibilityAddTraits(.isHeader)
                        ForEach(Array(block.lines.enumerated()), id: \.offset) { _, line in value(line) }
                    }
                    .accessibilityElement(children: .combine)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, ItmoKit.padding)
            .padding(.vertical, 10)
            .accessibilityIdentifier("requests.sheet.field")
        } else {
            value(field)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, ItmoKit.padding)
                .padding(.vertical, 10)
                .accessibilityElement(children: .combine)
                .accessibilityIdentifier("requests.sheet.field")
        }
    }

    private func value(_ field: RequestFieldRow) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(verbatim: field.label)
                .font(.itmo(.bodyMedium))
                .foregroundStyle(.secondary)
            Text(verbatim: field.value.resolved)
                .font(.itmo(.bodyLarge))
                .foregroundStyle(field.quiet ? AnyShapeStyle(.secondary) : AnyShapeStyle(.primary))
                .textSelection(.enabled)
                .fixedSize(horizontal: false, vertical: true)
        }
    }
}
