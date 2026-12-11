import Shared
import SwiftUI

/// The sheet `se_account_title` over the shared `SeAccountViewModel` (docs/features/se-account.md): the login and the
/// password of the VT department's services from se.ifmo.ru with copy buttons, and one line on where the account
/// works with a button that copies the ssh command of helios. Without an ITMO.ID session on the phone
/// `auth_login_itmo_id` opens `BarsLoginSheet` and reads the page again after it.
struct SeAccountSheet: View {
    @State private var model = ObservableViewModel(SeAccountViewModel.self, state: \.uiState)
    @State private var message: SettingsMessage?
    @State private var showsSignIn = false

    var body: some View {
        ItmoSheet(title: AppStrings.string("se_account_title"), height: .content) {
            content
        }
        .overlay(alignment: .bottom) {
            if let message {
                SettingsMessageBanner(text: message.text)
                    .task(id: message.id) {
                        try? await Task.sleep(for: SettingsMessageBanner.lifetime)
                        if self.message?.id == message.id { self.message = nil }
                    }
            }
        }
        .animation(.default, value: message?.id)
        .sheet(isPresented: $showsSignIn) {
            BarsLoginSheet(title: AppStrings.string("auth_web_title")) {
                showsSignIn = false
                model.viewModel.start()
            }
        }
        .observing(model)
        .accessibilityIdentifier("seAccount.sheet")
        .onAppear { model.viewModel.start() }
    }

    @ViewBuilder
    private var content: some View {
        let state = model.state
        if let credentials = state.credentials {
            SeAccountCredentialsView(
                state: state,
                credentials: credentials,
                toggle: { model.viewModel.togglePassword() },
                copy: { text, secret in copy(text, secret: secret) }
            )
        } else {
            SeAccountStatusView(
                status: state.status,
                signIn: { showsSignIn = true },
                retry: { model.viewModel.start() }
            )
        }
    }

    private func copy(_ text: String, secret: Bool) {
        ItmoPasteboard.copy(text, secret: secret)
        let confirmation = AppStrings.string("se_account_copied")
        message = SettingsMessage(text: confirmation)
        AccessibilityNotification.Announcement(confirmation).post()
    }
}

/// The login and the password (dots until shown) with their buttons, and the line on where the account works with
/// the button that copies the ssh command; snapshot tests pass a state and no-ops.
struct SeAccountCredentialsView: View {
    let state: SeAccountUiState
    let credentials: SeCredentials
    var toggle: () -> Void = {}
    var copy: (String, Bool) -> Void = { _, _ in }

    var body: some View {
        ItmoListGroup(inset: ItmoSpacing.screenMargin) {
            ItmoCredentialRow(label: AppStrings.string("se_account_login"), value: credentials.login) {
                button(.contentCopy, "se_account_copy_login") { copy(credentials.login, false) }
            }
            .accessibilityIdentifier("se_account_login")
            let shown = state.passwordShown
            ItmoCredentialRow(
                label: AppStrings.string("se_account_password"),
                value: shown ? credentials.password : .itmoHiddenValue,
                hidden: !shown
            ) {
                button(
                    shown ? .visibilityOff : .visibility,
                    shown ? "se_account_password_hide" : "se_account_password_show",
                    action: toggle
                )
                .accessibilityIdentifier("se_account_password_toggle")
                button(.contentCopy, "se_account_copy_password") { copy(credentials.password, true) }
            }
            .accessibilityIdentifier("se_account_password")
        }
        HStack(spacing: ItmoSpacing.compact) {
            Text(verbatim: AppStrings.string("se_account_services", [state.site, String(state.sshPort)]))
                .font(.itmo(.bodySmall))
                .foregroundStyle(.secondary)
                .frame(maxWidth: .infinity, alignment: .leading)
            button(.contentCopy, "se_account_copy_ssh") { copy(credentials.sshCommand, false) }
                .accessibilityIdentifier("se_account_copy_ssh")
        }
        // The line's text starts where the rows' labels start, its button sits under the rows' buttons.
        .padding(.horizontal, ItmoSpacing.screenMargin)
    }

    private func button(_ symbol: AppSymbol, _ label: String, action: @escaping () -> Void) -> some View {
        ItmoCredentialRowButton(symbol: symbol, label: AppStrings.string(label), action: action)
    }
}

/// The sheet without credentials: no account, no ITMO.ID session on the phone, a failed read or the read in progress.
struct SeAccountStatusView: View {
    let status: SeAccountStatus
    var signIn: () -> Void = {}
    var retry: () -> Void = {}

    var body: some View {
        switch onEnum(of: status) {
        case .noAccount:
            ItmoEmptyView(
                symbol: .key,
                title: AppStrings.string("se_account_none_title"),
                description: AppStrings.string("se_account_none_description")
            )
        case .signInRequired:
            ItmoEmptyView(
                symbol: .key,
                title: AppStrings.string("se_account_sign_in_title"),
                description: AppStrings.string("se_account_sign_in_description"),
                action: (AppStrings.string("auth_login_itmo_id"), signIn)
            )
        case let .failed(failed):
            ItmoErrorView(
                title: AppStrings.string("common_load_error_title"),
                description: AppErrorTextsKt.toUiText(failed.error).resolved,
                retry: retry
            )
        case .loading, .ready:
            ItmoLoadingView()
        }
    }
}
