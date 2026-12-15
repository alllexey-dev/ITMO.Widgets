import QuickLook
import Shared
import SwiftUI

/// A request's sheet (`AppRoutes.RequestDetails`, docs/features/requests.md#sheet) over the shared
/// `RequestSheetViewModel`: the name, the dates and my.itmo's status; the office's comment in full; the print files
/// (the application, a ready document), which a tap downloads and shows in Quick Look; the fields as entered.
struct RequestSheet: View {
    let id: Int64
    @State private var model = ObservableViewModel(RequestSheetViewModel.self, state: \.uiState)
    @State private var file: URL?

    var body: some View {
        ItmoSheet(title: AppStrings.string("requests_sheet_title"), height: .tall) {
            RequestSheetContentView(
                state: model.state,
                retry: { model.viewModel.retry() },
                open: { model.viewModel.openFile(key: $0) }
            )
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

    var body: some View {
        if let header = state.header {
            RequestSheetHeader(header: header)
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
                    ForEach(Array(shown.fields.enumerated()), id: \.offset) { RequestFieldView(field: $0.element) }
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

/// A field as entered, the label over the value; an empty or file value in the secondary colour.
private struct RequestFieldView: View {
    let field: RequestFieldRow

    var body: some View {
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
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, ItmoKit.padding)
        .padding(.vertical, 10)
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier("requests.sheet.field")
    }
}
