import Shared
import SwiftUI

/// The profile tab's root (docs/features/me.md) over the shared `MeViewModel`: the static root header with share,
/// then four groups of rows with no titles between them. The first is the user: the identity, which opens their own
/// person card, and the contacts row. The second is people and the university: friends with their count, the
/// services row with My ITMO and ISU as buttons, the map and the rows features add. The third is the app, the last
/// the sign-out, which asks first. Every row opens its key through the router, a key the demo refuses says so. No
/// developer tools row on iOS. Named apart from the exported Kotlin `MeScreen`.
struct MeTabScreen: View {
    let router: AppRouter
    @State private var model = ObservableViewModel(MeViewModel.self, state: \.uiState)
    @State private var messages = SocialMessages()
    @State private var confirmingSignOut = false

    var body: some View {
        let state = model.state
        MeContent(state: state, actions: actions)
            .refreshable {
                await model.pullRefresh({ $0.refresh(mode: .pull) }, while: {
                    $0.isRefreshing
                })
            }
            .itmoRootHeader(title: ShellTab.profile.title, subtitle: nil) {
                if state.header.shareable, let isu = state.header.isu {
                    MeShareButton { SocialSharing.profile(name: state.header.name.resolved, isu: isu.int32Value) }
                }
            }
            .alert(Text(verbatim: AppStrings.string("me_sign_out_confirm_title")), isPresented: $confirmingSignOut) {
                Button(role: .destructive) { model.viewModel.signOut() } label: {
                    Text(verbatim: AppStrings.string("me_sign_out"))
                }
                Button(role: .cancel) {} label: { Text(verbatim: AppStrings.string("common_cancel")) }
            } message: {
                Text(verbatim: AppStrings.string("me_sign_out_confirm_message"))
            }
            .socialMessages(messages)
            .observing(model)
            // A return from the screen that edits the contacts reads them again.
            .onAppear { model.viewModel.shown() }
            .accessibilityElement(children: .contain)
            .accessibilityIdentifier("shell.root.me")
    }

    private var actions: MeContentActions {
        MeContentActions(
            open: { route in messages.opened(router.open(route)) },
            editContacts: { route in
                model.viewModel.contactsEditorOpened()
                messages.opened(router.open(route))
            },
            copyIsu: { messages.copy(isu: $0) },
            openProjectLink: { url in
                if !SocialSharing.openLink(url) { messages.show(AppStrings.string("link_open_failed")) }
            },
            signOut: { if !model.state.signOutInProgress { confirmingSignOut = true } }
        )
    }
}

/// What the tab's rows ask their host to do.
struct MeContentActions {
    var open: (any AppRoute) -> Void = { _ in }
    /// The contacts row: `me_contacts`, the screen that edits them in ISU.
    var editContacts: (any AppRoute) -> Void = { _ in }
    var copyIsu: (Int32) -> Void = { _ in }
    var openProjectLink: (String) -> Void = { _ in }
    var signOut: () -> Void = {}
}

/// The tab without the ViewModel: the user, the people and university rows, the app rows and the sign-out, as four
/// groups. A row's state stands at its end; no row has a line under its name but the friends row without the server.
struct MeContent: View {
    let state: MeUiState
    var actions = MeContentActions()

    var body: some View {
        ItmoScreenStack {
            ItmoListGroup(inset: ItmoKit.padding) {
                MeIdentityRow(header: state.header, open: actions.open, copyIsu: actions.copyIsu)
                MeContactsRow(contacts: state.contacts, edit: actions.editContacts)
            }
            university
            app
            ItmoListGroup {
                ItmoRow(title: AppStrings.string("me_sign_out"), symbol: .logout, tone: .bad, danger: true, action: actions.signOut)
                    .accessibilityIdentifier("sign_out_row")
            }
        }
        .accessibilityIdentifier("main")
    }

    /// Friends (their count at the end, the incoming requests as a badge; without the connection the row says so and
    /// offers `me_gate_fix`), `me_itmo_services` with My ITMO and ISU as buttons, the campus map, then the rows
    /// features add (the dormitory), each with its state at the end.
    private var university: some View {
        ItmoListGroup {
            friends
            ItmoActionsRow(
                title: AppStrings.string("me_itmo_services"),
                symbol: .language,
                chevron: true,
                actionsInset: ItmoRowActions.inset,
                identifier: "itmo_services_row",
                action: { actions.open(AppRoutes.ItmoServices.shared) }
            ) {
                ForEach(MeService.allCases, id: \.self) { service in
                    ItmoRowIconButton(symbol: service.icon.symbol, label: service.title.resolved, accent: true) {
                        actions.open(service.route)
                    }
                    .accessibilityIdentifier("service_\(service.name.lowercased())_button")
                }
            }
            ItmoRow(
                title: AppStrings.string("me_map"),
                symbol: .map,
                tone: .neutral,
                chevron: true,
                action: { actions.open(AppRoutes.CampusMap(args: CampusMapArgs(lesson: nil, route: false))) }
            )
            .accessibilityIdentifier("map_row")
            ForEach(state.entries, id: \.id) { entry in
                ItmoStatusRow(
                    title: entry.title.resolved,
                    status: entry.status?.resolved,
                    symbol: entry.icon.symbol,
                    tone: .primary,
                    chevron: true,
                    identifier: "profile_entry_\(entry.id)",
                    action: { actions.open(entry.route) }
                )
            }
        }
    }

    @ViewBuilder private var friends: some View {
        if state.friendsNeedServer {
            ItmoActionsRow(
                title: AppStrings.string("me_friends_title"),
                subtitle: AppStrings.string("me_friends_no_server"),
                symbol: .group,
                tone: .warn,
                identifier: "friends_row"
            ) {
                ItmoRowButton(title: AppStrings.string("me_gate_fix")) {
                    actions.open(AppRoutes.Settings(page: SettingsPage.services.name))
                }
                .accessibilityIdentifier("friends_connect_button")
            }
        } else {
            let requests = Int(state.incomingRequests)
            ItmoRow(
                title: AppStrings.string("me_friends_title"),
                symbol: .group,
                tone: .primary,
                trailing: state.friendsStatus?.resolved,
                badge: requests,
                chevron: true,
                action: { actions.open(AppRoutes.Friends.shared) }
            )
            .accessibilityValue(
                Text(verbatim: requests > 0 ? AppStrings.string("me_requests_badge_accessibility", [requests]) : "")
            )
            .accessibilityIdentifier("friends_row")
        }
    }

    /// The widgets gallery, the devices screen (`devices_title`), the settings and `me_about`: the row opens the
    /// about page of the settings, its buttons the channel, the repository and the feedback form.
    private var app: some View {
        ItmoListGroup {
            ItmoRow(
                title: AppStrings.string("me_widgets_title"),
                symbol: .widgets,
                tone: .primary,
                chevron: true,
                action: { actions.open(AppRoutes.Settings(page: SettingsPage.widgets.name)) }
            )
            .accessibilityIdentifier("widgets_row")
            ItmoRow(
                title: AppStrings.string("devices_title"),
                symbol: .devices,
                tone: .neutral,
                trailing: state.devices.count.map { "\($0)" },
                chevron: true,
                pill: state.devices.warning.map { ItmoPill(text: $0.resolved, tone: .warn) },
                action: { actions.open(AppRoutes.Devices.shared) }
            )
            .accessibilityIdentifier("devices_row")
            ItmoRow(
                title: AppStrings.string("settings_title"),
                symbol: .settings,
                tone: .neutral,
                chevron: true,
                action: { actions.open(AppRoutes.Settings(page: SettingsPage.root.name)) }
            )
            .accessibilityIdentifier("settings_row")
            ItmoActionsRow(
                title: AppStrings.string("me_about"),
                symbol: .info,
                actionsInset: ItmoRowActions.inset,
                identifier: "about_row",
                action: { actions.open(AppRoutes.Settings(page: SettingsPage.about.name)) }
            ) {
                project("me_telegram", .brandTelegram, id: "telegram_button") { ProjectLinks.shared.TELEGRAM_URL }
                project("me_github", .brandGithub, id: "github_button") { ProjectLinks.shared.GITHUB_URL }
                project("me_feedback", .feedback, id: "feedback_button") { Self.feedbackUrl }
            }
        }
    }

    /// The feedback form prefilled with the marketing version and the model identifier (`iPhone17,1`), never the
    /// device's own name.
    static var feedbackUrl: String {
        var system = utsname()
        uname(&system)
        let model = withUnsafeBytes(of: system.machine) { String(decoding: $0.prefix { $0 != 0 }, as: UTF8.self) }
        let version = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? ""
        return ProjectLinks.shared.feedbackUrl(platform: .ios, version: version, device: model)
    }

    /// A page of the project as a button of the about row.
    private func project(_ label: String, _ symbol: AppSymbol, id: String, url: @escaping () -> String) -> some View {
        ItmoRowIconButton(symbol: symbol, label: AppStrings.string(label)) { actions.openProjectLink(url()) }
            .accessibilityIdentifier(id)
    }
}

/// Avatar, the full name, the study group and the ISU, which a tap copies. With a known ISU the row opens the user's
/// own person card and says so with a chevron; without one it is no button. The copy control is a button of its own
/// over the row's, never inside it.
struct MeIdentityRow: View {
    let header: MeHeader
    var open: (any AppRoute) -> Void = { _ in }
    var copyIsu: (Int32) -> Void = { _ in }

    @ScaledMetric(relativeTo: .subheadline) private var line: CGFloat = 20

    var body: some View {
        let name = header.name.resolved
        let card = header.card
        HStack(spacing: ItmoSpacing.content) {
            ItmoAvatar(
                initials: header.initials ?? UserNamesKt.personInitials(name: name),
                pictureUrl: header.pictureUrl,
                size: 48
            )
            .allowsHitTesting(false)
            VStack(alignment: .leading, spacing: 2) {
                title(name, card: card)
                if let group = header.group {
                    Text(verbatim: group.resolved)
                        .font(.itmo(.bodyMedium))
                        .foregroundStyle(.secondary)
                        .accessibilityIdentifier("profile_group")
                        .allowsHitTesting(false)
                }
                if let isu = header.isu { isuLine(isu.int32Value) }
            }
            Spacer(minLength: 0)
            if card != nil {
                AppSymbol.chevronRight.image
                    .font(.itmo(.bodySmall, emphasized: true))
                    .foregroundStyle(.tertiary)
                    .accessibilityHidden(true)
                    .allowsHitTesting(false)
            }
        }
        .padding(ItmoKit.padding)
        .background {
            // The row's own target lies under its content, so the copy control stays a button beside it.
            if let card {
                Button { open(card) } label: { Color.clear.contentShape(.rect) }
                    .buttonStyle(.plain)
                    .accessibilityHidden(true)
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("profile_header")
    }

    /// The name; with a card to open, VoiceOver opens it from here.
    @ViewBuilder
    private func title(_ name: String, card: (any AppRoute)?) -> some View {
        let text = Text(verbatim: name)
            .font(.itmo(.titleMedium, emphasized: true))
            .fixedSize(horizontal: false, vertical: true)
            .allowsHitTesting(false)
            .accessibilityAddTraits(.isHeader)
        if let card {
            text
                .accessibilityAddTraits(.isButton)
                .accessibilityAction { open(card) }
                .accessibilityIdentifier("profile_name")
        } else {
            text.accessibilityIdentifier("profile_name")
        }
    }

    /// The ISU with a copy symbol: a tap copies the number, which the host confirms. The line keeps its own height
    /// in the row; the target around it is a full one.
    private func isuLine(_ isu: Int32) -> some View {
        let slack = max(0, (ItmoMetrics.touchTarget - line) / 2)
        return Button { copyIsu(isu) } label: {
            HStack(spacing: ItmoSpacing.related) {
                Text(verbatim: isuText("me_isu", isu))
                AppSymbol.contentCopy.image.font(.itmo(.bodySmall))
            }
            .font(.itmo(.bodyMedium))
            .foregroundStyle(.secondary)
            .padding(.horizontal, ItmoSpacing.compact)
            .frame(minHeight: ItmoMetrics.touchTarget)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .padding(.vertical, -slack)
        .padding(.leading, -ItmoSpacing.compact)
        .accessibilityLabel(Text(verbatim: isuText("me_isu_copy", isu)))
        .accessibilityIdentifier("profile_meta")
    }
}

/// The contacts row: the kinds of contacts the directory lists as small marks, then `me_contacts_edit`
/// (`me_contacts_add` when it lists none). The whole row is the button and opens `me_contacts`, which edits them. The
/// marks are left out where they do not fit beside the name on one line (a narrow screen, a large text size); the
/// name then wraps before the action is cut.
struct MeContactsRow: View {
    let contacts: MeContacts
    var edit: (any AppRoute) -> Void = { _ in }

    var body: some View {
        Button { edit(contacts.route) } label: {
            ViewThatFits(in: .horizontal) {
                label(marks: true)
                label(marks: false)
            }
            .padding(.horizontal, ItmoKit.padding)
            .padding(.vertical, 11)
            .frame(minHeight: ItmoMetrics.touchTarget)
            .contentShape(.rect)
            .accessibilityElement(children: .combine)
        }
        .buttonStyle(.plain)
        .accessibilityIdentifier("contacts_row")
    }

    private func label(marks: Bool) -> some View {
        HStack(spacing: ItmoSpacing.content) {
            Text(verbatim: AppStrings.string("me_contacts"))
                .font(.itmo(.bodyLarge))
                .foregroundStyle(.primary)
                .lineLimit(marks ? 1 : nil)
                .fixedSize(horizontal: marks, vertical: true)
                .multilineTextAlignment(.leading)
            Spacer(minLength: 0)
            if marks {
                HStack(spacing: ItmoSpacing.compact) {
                    ForEach(contacts.icons, id: \.name) { icon in
                        icon.symbol.image
                            .font(.itmo(.bodyMedium))
                            .foregroundStyle(.secondary)
                            .accessibilityHidden(true)
                    }
                }
            }
            Text(verbatim: contacts.action.resolved)
                .font(.itmo(.bodyLarge))
                .foregroundStyle(ItmoColor.primary)
                .lineLimit(1)
                .fixedSize()
        }
    }
}

/// Share in the root header: a glass circle like the bell.
struct MeShareButton: View {
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            AppSymbol.share.image.frame(width: 28, height: 28)
        }
        .buttonStyle(.glass)
        .buttonBorderShape(.circle)
        .accessibilityLabel(Text(verbatim: AppStrings.string("share_action")))
        .accessibilityIdentifier("profile_share_button")
    }
}
