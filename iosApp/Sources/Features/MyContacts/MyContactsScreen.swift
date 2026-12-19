import Shared
import SwiftUI

/// `me_contacts` (`AppRoutes.MyContacts`, docs/features/my-contacts.md) over the shared `MyContactsViewModel`, pushed
/// from the profile: the user's own contacts as ISU holds them. The screen reads ISU each time it shows; without an
/// ITMO.ID session on the phone `auth_login_itmo_id` opens `BarsLoginSheet` and the screen reads again after it.
/// `my_contacts_add` in the bar and a tap on a line open `MyContactEditorSheet`; ISU's own page is the quiet way out.
struct MyContactsScreen: View {
    @Environment(AppRouter.self) private var router
    @State private var model = ObservableViewModel(MyContactsViewModel.self, state: \.uiState)
    @State private var messages = SocialMessages()
    @State private var showsSignIn = false

    var body: some View {
        let state = model.state
        MyContactsContent(
            state: state,
            open: { messages.opened(router.open($0)) },
            signIn: { showsSignIn = true },
            retry: { model.viewModel.start() }
        )
        .toolbar {
            if let add = state.addRoute {
                ToolbarItem(placement: .topBarTrailing) {
                    Button { messages.opened(router.open(add)) } label: { AppSymbol.add.image }
                        .accessibilityLabel(Text(verbatim: AppStrings.string("my_contacts_add")))
                        .accessibilityIdentifier("my_contacts_add")
                }
            }
        }
        .sheet(isPresented: $showsSignIn) {
            BarsLoginSheet(title: AppStrings.string("auth_web_title")) {
                showsSignIn = false
                model.viewModel.start()
            }
        }
        .socialMessages(messages)
        .observing(model)
        .onAppear { model.viewModel.start() }
    }
}

/// The screen without the view model and the router; snapshot tests pass a state and no-ops. One dense line per
/// contact, the kind before the value as on the person card, in the list's order; a line opens the editor.
struct MyContactsContent: View {
    let state: MyContactsUiState
    var open: (any AppRoute) -> Void = { _ in }
    var signIn: () -> Void = {}
    var retry: () -> Void = {}

    var body: some View {
        Group {
            switch onEnum(of: state.status) {
            case .loading:
                ItmoLoadingView()
            case let .ready(ready):
                if ready.rows.isEmpty && ready.socialEditable {
                    VStack {
                        ItmoEmptyView(
                            symbol: .person,
                            title: AppStrings.string("my_contacts_empty_title"),
                            description: AppStrings.string("my_contacts_subtitle"),
                            action: state.addRoute.map { route in (AppStrings.string("my_contacts_add"), { open(route) }) }
                        )
                        openIsu
                    }
                } else {
                    list(ready)
                }
            case .signInRequired:
                ItmoEmptyView(
                    symbol: .login,
                    title: AppStrings.string("my_contacts_sign_in_title"),
                    description: AppStrings.string("my_contacts_sign_in_description"),
                    action: (AppStrings.string("auth_login_itmo_id"), signIn)
                )
            case .unreadable:
                ItmoEmptyView(
                    symbol: .info,
                    title: AppStrings.string("my_contacts_unreadable_title"),
                    description: AppStrings.string("my_contacts_unreadable_description"),
                    action: (AppStrings.string("my_contacts_open_isu"), { open(state.isuRoute) })
                )
            case let .failed(failed):
                ItmoErrorView(
                    title: AppStrings.string("common_load_error_title"),
                    description: AppErrorTextsKt.toUiText(failed.error).resolved,
                    retry: retry
                )
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(Color(.systemGroupedBackground))
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("myContacts.screen")
        .itmoDetailHeader(title: AppStrings.string("me_contacts"), subtitle: nil)
    }

    private func list(_ ready: MyContactsStatusReady) -> some View {
        ItmoScreenStack {
            HStack(spacing: ItmoSpacing.content) {
                AppSymbol.visibility.image
                    .font(.itmo(.bodyMedium))
                    .frame(width: 20)
                    .accessibilityHidden(true)
                Text(verbatim: AppStrings.string("my_contacts_subtitle"))
                    .font(.itmo(.bodySmall))
                    .fixedSize(horizontal: false, vertical: true)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            .foregroundStyle(.primary)
            .padding(.horizontal, ItmoSpacing.cardPadding)
            .padding(.top, ItmoSpacing.compact)
            if !ready.rows.isEmpty {
                ItmoListGroup(inset: ItmoSpacing.cardPadding + 20 + ItmoSpacing.content) {
                    ForEach(ready.rows, id: \.id) { row in
                        MyContactLine(row: row) { open(row.route) }
                    }
                }
            }
            if !ready.socialEditable {
                Text(verbatim: AppStrings.string("my_contacts_social_unavailable"))
                    .font(.itmo(.bodySmall))
                    .foregroundStyle(.secondary)
                    .padding(.horizontal, ItmoSpacing.cardPadding)
                    .accessibilityIdentifier("my_contacts_social_note")
            }
            openIsu.frame(maxWidth: .infinity)
        }
    }

    private var openIsu: some View {
        Button { open(state.isuRoute) } label: {
            Text(verbatim: AppStrings.string("my_contacts_open_isu")).font(.itmo(.labelLarge))
        }
        .buttonStyle(.borderless)
        .frame(minHeight: 44)
        .accessibilityIdentifier("my_contacts_open_isu")
    }
}

/// One contact as a line of the person card: the kind's mark, the kind's name in the quiet colour before the value,
/// which wraps in full; the whole line is the button.
struct MyContactLine: View {
    let row: MyContactRow
    var action: () -> Void = {}

    var body: some View {
        Button(action: action) {
            HStack(spacing: ItmoSpacing.content) {
                row.icon.symbol.image
                    .font(.itmo(.bodyMedium))
                    .foregroundStyle(.secondary)
                    .frame(width: 20)
                    .accessibilityHidden(true)
                Text(line)
                    .font(.itmo(.bodyMedium))
                    .frame(maxWidth: .infinity, alignment: .leading)
                AppSymbol.chevronRight.image
                    .font(.itmo(.bodySmall))
                    .foregroundStyle(.tertiary)
                    .accessibilityHidden(true)
            }
            .padding(.horizontal, ItmoSpacing.cardPadding)
            .padding(.vertical, ItmoSpacing.compact)
            .frame(minHeight: 44)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityHint(Text(verbatim: AppStrings.string("me_contacts_edit")))
        .accessibilityIdentifier("my_contacts_row_\(row.id)")
    }

    private var line: AttributedString {
        var label = AttributedString(row.label.resolved + ": ")
        label.foregroundColor = .secondary
        return label + AttributedString(row.value)
    }
}
