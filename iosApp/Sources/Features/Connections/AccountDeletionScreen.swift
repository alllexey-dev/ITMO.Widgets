import Shared
import SwiftUI
import UIKit

/// The account deletion (`delete_title`, `AppRoutes.AccountDeletion`) over the shared `AccountDeletionViewModel`, as
/// Android's `AccountDeletionScreen`: what is deleted, what stays without the name and what is not touched, then
/// `delete_continue` opens the official ITMO.ID page in a non-persistent store (`ClientSignInPage`), a sign-in of the
/// same account asks the last question, and the answer replaces the screen. While a request runs and once deleted the
/// back button is hidden; the done state's `delete_done_action` signs the phone out.
struct AccountDeletionScreen: View {
    @State private var model = ObservableViewModel(AccountDeletionViewModel.self, state: \.uiState)

    var body: some View {
        let state = model.state
        AccountDeletionContent(
            state: state,
            actions: AccountDeletionActions(
                proceed: { model.viewModel.start() },
                signOut: { model.viewModel.signOut() }
            )
        )
        .itmoDetailHeader(title: AppStrings.string("delete_title"), subtitle: nil)
        .navigationBarBackButtonHidden(state.busy || state.step is AccountDeletionStepDeleted)
        .observing(model)
        .fullScreenCover(isPresented: signingIn) {
            if let page = model.state.step as? AccountDeletionStepSigningIn {
                ClientSignInPage(
                    url: page.url,
                    userAgent: nil,
                    title: AppStrings.string("delete_sign_in_title"),
                    busy: page.busy,
                    identifier: "accountDeletion.signIn",
                    isCallback: { model.viewModel.isSignInCallback(url: $0) },
                    callback: { url, _ in model.viewModel.onSignInCallback(url: url) },
                    close: { model.viewModel.onSignInCancelled() }
                )
            }
        }
        .alert(Text(verbatim: AppStrings.string("delete_confirm_title")), isPresented: confirming) {
            Button(role: .destructive) { model.viewModel.confirm() } label: {
                Text(verbatim: AppStrings.string("delete_confirm_action"))
            }
            Button(role: .cancel) { model.viewModel.dismissConfirm() } label: {
                Text(verbatim: AppStrings.string("common_cancel"))
            }
        } message: {
            Text(verbatim: AppStrings.string("delete_confirm_text"))
        }
        .onChange(of: state.step is AccountDeletionStepDeleted) { _, deleted in
            guard deleted else { return }
            UINotificationFeedbackGenerator().notificationOccurred(.success)
            AccessibilityNotification.Announcement(AppStrings.string("delete_done_title")).post()
        }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("accountDeletion.screen")
    }

    /// The page shows while the state signs in; swiping it away is closing it.
    private var signingIn: Binding<Bool> {
        Binding(
            get: { model.state.step is AccountDeletionStepSigningIn },
            set: { shown in if !shown { model.viewModel.onSignInCancelled() } }
        )
    }

    /// The last question shows while the state asks it; its buttons answer, so closing it needs nothing more.
    private var confirming: Binding<Bool> {
        Binding(get: { model.state.step is AccountDeletionStepConfirm }, set: { _ in })
    }
}

/// What the screen's buttons do; snapshot tests pass no-ops.
struct AccountDeletionActions {
    var proceed: () -> Void = {}
    var signOut: () -> Void = {}
}

/// The deletion screen for one `AccountDeletionUiState`, without the ViewModel.
struct AccountDeletionContent: View {
    let state: AccountDeletionUiState
    var actions = AccountDeletionActions()

    var body: some View {
        if state.step is AccountDeletionStepDeleted {
            ItmoEmptyView(
                symbol: .checkCircle,
                title: AppStrings.string("delete_done_title"),
                description: AppStrings.string("delete_done_text"),
                action: (AppStrings.string("delete_done_action"), actions.signOut)
            )
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background(Color(.systemGroupedBackground))
            .accessibilityIdentifier("accountDeletion.done")
        } else {
            ItmoScreenStack { about }
        }
    }

    @ViewBuilder private var about: some View {
        Text(verbatim: AppStrings.string("delete_lead"))
            .font(.itmo(.bodyLarge))
            .padding(.horizontal, ItmoSpacing.related)
        ItmoSectionHeader(title: AppStrings.string("delete_section_deleted"))
        facts([
            ("delete_profile", "delete_profile_text", .person),
            ("delete_friends", "delete_friends_text", .group),
            ("delete_devices", "delete_devices_text", .devices),
            ("delete_schedule", "delete_schedule_text", .calendarMonth),
            ("delete_content", "delete_content_text", .link),
        ])
        ItmoSectionHeader(title: AppStrings.string("delete_section_kept"))
        facts([
            ("delete_reviews", "delete_reviews_text", .star),
            ("delete_links", "delete_links_text", .thumbUp),
            ("delete_moderation", "delete_moderation_text", .flag),
        ])
        ItmoGroupNote(text: AppStrings.string("delete_kept_note"))
        ItmoSectionHeader(title: AppStrings.string("delete_section_untouched"))
        facts([
            ("delete_itmo", "delete_itmo_text", .school),
            ("delete_phone", "delete_phone_text", .smartphone),
        ])
        if let notice = state.notice {
            ItmoLockNote(
                title: notice.title.resolved,
                reason: notice.text.resolved,
                symbol: notice.error ? .error : .info
            )
            .padding(.top, ItmoSpacing.group)
            .accessibilityIdentifier("accountDeletion.notice")
        }
        ItmoProgressButton(
            title: AppStrings.string("delete_continue"),
            isInProgress: state.busy,
            action: actions.proceed
        )
        .padding(.top, ItmoSpacing.group)
        .accessibilityIdentifier("accountDeletion.continue")
        ItmoGroupNote(text: AppStrings.string("delete_continue_note"))
    }

    private func facts(_ rows: [(title: String, text: String, symbol: AppSymbol)]) -> some View {
        ItmoListGroup {
            ForEach(rows, id: \.title) { row in
                ItmoRow(
                    title: AppStrings.string(row.title),
                    subtitle: AppStrings.string(row.text),
                    symbol: row.symbol,
                    tone: .neutral
                )
            }
        }
    }
}
