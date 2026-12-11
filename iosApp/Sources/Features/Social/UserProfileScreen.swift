import Shared
import SwiftUI

/// The person card (`AppRoutes.UserProfile`, also a `/u/<isu>` link and a friendship notification; DECISIONS.md,
/// person card) over the shared `UserProfileViewModel`, one card for any ISU. The header carries the name, so
/// the bar shows only back and share, as Contacts does. A part that failed says so with retry; a failed action
/// says why. Removing a friend (a tap on the friendship button) and deleting the own review ask first. A user's
/// schedule, sport and friends open with the name the card shows; writing a review opens the editor sheet, a report
/// the report sheet; the write button opens the person's first contact outside the app.
struct UserProfileScreen: View {
    let isu: Int32
    @Environment(AppRouter.self) private var router
    @Environment(\.openURL) private var openURL
    @State private var model: ObservableViewModel<UserProfileViewModel, any UserProfileUiState>
    @State private var messages = SocialMessages()
    @State private var removing: String?
    @State private var deletingReview = false
    @State private var partialFailure = false

    init(isu: Int32) {
        self.isu = isu
        _model = State(initialValue: ObservableViewModel(state: \.uiState) { store in
            guard let model = store.resolve(type: UserProfileViewModel.self, parameters: userProfileParameters(isu: isu))
                as? UserProfileViewModel else {
                preconditionFailure("Koin resolved no UserProfileViewModel")
            }
            return model
        })
    }

    var body: some View {
        let page = model.state as? UserProfileUiStateContent
        UserProfileContent(state: model.state, actions: actions)
            .refreshable {
                await model.pullRefresh({ $0.refresh(mode: .pull) }, while: {
                    $0.isRefreshing
                })
            }
            .userProfileBar(page) { SocialSharing.profile(name: $0.displayName.resolved, isu: $0.isu) }
            .alert(
                Text(verbatim: AppStrings.string("friends_remove_confirm_title")),
                isPresented: Binding(get: { removing != nil }, set: { if !$0 { removing = nil } }),
                presenting: removing
            ) { _ in
                Button(role: .destructive) { model.viewModel.removeFriend() } label: {
                    Text(verbatim: AppStrings.string("user_action_remove"))
                }
                Button(role: .cancel) {} label: { Text(verbatim: AppStrings.string("common_cancel")) }
            } message: { message in
                Text(verbatim: message)
            }
            .alert(Text(verbatim: AppStrings.string("teacher_review_delete_confirm")), isPresented: $deletingReview) {
                Button(role: .destructive) { model.viewModel.deleteOwnReview() } label: {
                    Text(verbatim: AppStrings.string("teacher_review_delete"))
                }
                Button(role: .cancel) {} label: { Text(verbatim: AppStrings.string("common_cancel")) }
            }
            .alert(Text(verbatim: AppStrings.string("common_partial_load_error")), isPresented: $partialFailure) {
                Button { model.viewModel.refresh(mode: .force) } label: { Text(verbatim: AppStrings.string("common_retry")) }
                Button(role: .cancel) {} label: { Text(verbatim: AppStrings.string("common_close")) }
            }
            .socialMessages(messages)
            .observing(model)
            .onEvents(of: model, \.events) { event in
                switch onEnum(of: event) {
                case let .actionFailed(failed): messages.failed(failed.error)
                case let .confirmRemove(confirm): removing = confirm.message.resolved
                case .loadFailed: partialFailure = true
                case .confirmDeleteReview: deletingReview = true
                }
            }
            .accessibilityElement(children: .contain)
            .accessibilityIdentifier("social.profile")
    }

    private var actions: UserProfileContentActions {
        let viewModel = model.viewModel
        return UserProfileContentActions(
            retry: { viewModel.refresh(mode: .force) },
            copyIsu: { messages.copy(isu: $0) },
            act: { page, action in
                switch action {
                case .writeReview: open(AppRoutes.ReviewEditor(args: page.reviewArgs))
                case .invite: SocialSharing.invitation()
                case .write: if let url = page.write?.url { contact(url) }
                default: viewModel.onAction(action: action)
                }
            },
            schedule: { open(AppRoutes.UserSchedule(isu: $0.isu, name: $0.displayName.resolved)) },
            teacherSchedule: { open(AppRoutes.TeacherSchedule(isu: $0.isu, name: $0.displayName.resolved)) },
            sport: { open(AppRoutes.UserSport(isu: $0.isu, name: $0.displayName.resolved, givenName: $0.givenName)) },
            friends: { open(AppRoutes.UserFriends(isu: $0.isu, name: $0.displayName.resolved)) },
            toggleSummary: { viewModel.toggleSummaryScales() },
            toggleDetails: { viewModel.toggleDetails() },
            moreContacts: { viewModel.expandContacts() },
            contact: { contact($0) },
            copyContact: { messages.copy(contact: $0) },
            service: { open(AppRoutes.ItmoWeb(url: $0)) },
            review: TeacherReviewActions(
                vote: { viewModel.vote(reviewId: $0, up: $1) },
                report: { page, id in open(AppRoutes.ReportReview(args: page.reviewArgs, reviewId: id)) },
                author: { open(AppRoutes.UserProfile(isu: $0)) },
                source: { _ = SocialSharing.openLink($0) },
                edit: { open(AppRoutes.ReviewEditor(args: $0.reviewArgs)) },
                delete: { viewModel.requestDeleteOwnReview() }
            )
        )
    }

    private func open(_ route: any AppRoute) {
        messages.opened(router.open(route))
    }

    /// A contact's `mailto:`, `tel:` or https destination outside the app; without a handler a message says so.
    private func contact(_ url: String) {
        openURL.link(url) { messages.show(AppStrings.string("link_open_failed")) }
    }
}

extension View {
    /// The card's bar: back and share only, as Contacts; the header below carries the name. No title, as Android's
    /// card: a screen pushed from the card gets the system back label. The empty detail header also keeps
    /// `social.profile` off the list's `user_profile_list`: its bar is a container of its own.
    func userProfileBar(_ page: UserProfileUiStateContent?, share: @escaping (UserProfileUiStateContent) -> Void) -> some View {
        itmoDetailHeader(title: "", subtitle: nil)
            .toolbar {
                if let page {
                    ToolbarItem(placement: .topBarTrailing) {
                        Button { share(page) } label: { AppSymbol.share.image }
                            .accessibilityLabel(Text(verbatim: AppStrings.string("share_action")))
                            .accessibilityIdentifier("user_profile_share")
                    }
                }
            }
    }
}

extension UserProfileUiStateContent {
    /// The teacher of the page, as Android's `reviewArgs()`.
    var reviewArgs: TeacherReviewArgs { TeacherReviewArgs(teacherIsu: isu, teacherName: name) }
}

/// What the person card asks its host to do; the page is the one on screen at the tap.
struct UserProfileContentActions {
    var retry: () -> Void = {}
    var copyIsu: (Int32) -> Void = { _ in }
    /// One of the two buttons; the host opens the contact of the write button and the ViewModel asks before the
    /// friendship button removes the friend.
    var act: (UserProfileUiStateContent, CardAction) -> Void = { _, _ in }
    var schedule: (UserProfileUiStateContent) -> Void = { _ in }
    var teacherSchedule: (UserProfileUiStateContent) -> Void = { _ in }
    var sport: (UserProfileUiStateContent) -> Void = { _ in }
    var friends: (UserProfileUiStateContent) -> Void = { _ in }
    var toggleSummary: () -> Void = {}
    var toggleDetails: () -> Void = {}
    /// The row after the first contact line (`user_profile_more_contacts`): every contact.
    var moreContacts: () -> Void = {}
    /// A contact icon: the contact's destination.
    var contact: (String) -> Void = { _ in }
    /// A contact's line in the facts, or the menu of its icon: the value it shows.
    var copyContact: (String) -> Void = { _ in }
    /// A service icon (My ITMO, ISU): the address of the person's page there, for the app's browser.
    var service: (String) -> Void = { _ in }
    var review = TeacherReviewActions()
}

/// The card without the ViewModel (design lab `profile-2026-12`, take 3): a spinner until the parts settle, not
/// found without an action, the load error with the reason and retry, or the card: the header at the leading side,
/// up to two compact buttons, the centred row of icon links, one card of facts with the details behind a toggle, the
/// rows that lead on and a teacher's reviews. Someone else's hidden data is simply absent.
struct UserProfileContent: View {
    let state: any UserProfileUiState
    var actions = UserProfileContentActions()

    var body: some View {
        ItmoScreenStack {
            switch onEnum(of: state) {
            case .loading:
                ItmoLoadingView().accessibilityIdentifier("user_profile_loading")
            case let .error(error):
                if error.error is AppErrorNotFound {
                    ItmoEmptyView(symbol: .person, title: AppStrings.string("user_profile_not_found_title"))
                        .accessibilityIdentifier("user_profile_state")
                } else {
                    ItmoErrorView(
                        title: AppStrings.string("common_load_error_title"),
                        description: AppErrorTextsKt.toUiText(error.error).resolved,
                        retry: actions.retry
                    )
                    .accessibilityIdentifier("user_profile_state")
                }
            case let .content(page):
                card(page)
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("user_profile_list")
    }

    @ViewBuilder
    private func card(_ page: UserProfileUiStateContent) -> some View {
        ProfileHeader(page: page, copyIsu: actions.copyIsu)
        // One block without a gap: the targets of the buttons and of the icons already keep them apart.
        VStack(spacing: 0) {
            if !page.actions.isEmpty {
                ProfileActionButtons(page: page) { actions.act(page, $0) }
            }
            ProfileLinkButtons(
                links: page.links,
                open: { link in link.service == nil ? actions.contact(link.url) : actions.service(link.url) },
                copy: actions.copyContact
            )
        }
        if page.hasFactsCard {
            ProfileFacts(page: page, toggle: actions.toggleDetails, more: actions.moreContacts, copy: actions.copyContact)
        }
        opens(page)
        if page.teaching != nil, let reviews = page.reviews {
            ProfileReviewsSection(page: page, reviews: reviews, actions: actions)
        }
    }

    /// The rows that lead on, as one group: the schedule, sport and friends the viewer may open and a teacher's
    /// timetable, which comes first for someone who teaches the viewer.
    @ViewBuilder
    private func opens(_ page: UserProfileUiStateContent) -> some View {
        let study = page.study
        let teacher = page.teaching != nil
        if teacher || study?.schedule == true || study?.sport == true || study?.friends == true {
            ItmoListGroup {
                if teacher, page.teachingFirst { timetable(page) }
                if study?.schedule == true {
                    opening("user_profile_schedule_title", .calendarMonth, id: "user_profile_schedule") { actions.schedule(page) }
                }
                if study?.sport == true {
                    opening("user_profile_sport_title", .sprint, id: "user_profile_sport") { actions.sport(page) }
                }
                if study?.friends == true {
                    // The numbers come when the person's list is known: how many friends, how many are shared.
                    ItmoRow(
                        title: AppStrings.string("friends_title"),
                        subtitle: page.mutualFriends?.resolved,
                        symbol: .group,
                        tone: .primary,
                        trailing: page.friendCount.map { "\($0.intValue)" },
                        chevron: true
                    ) { actions.friends(page) }
                    .accessibilityIdentifier("user_profile_friends")
                }
                if teacher, !page.teachingFirst { timetable(page) }
            }
            // A container of its own: without it the group's identifier replaces the identifiers of its rows.
            .accessibilityElement(children: .contain)
            .accessibilityIdentifier("user_profile_opens")
        }
    }

    private func timetable(_ page: UserProfileUiStateContent) -> some View {
        opening("person_teacher_schedule", .calendarMonth, id: "user_profile_teacher_schedule") {
            actions.teacherSchedule(page)
        }
    }

    private func opening(_ title: String, _ symbol: AppSymbol, id: String, action: @escaping () -> Void) -> some View {
        ItmoRow(title: AppStrings.string(title), symbol: symbol, tone: .primary, chevron: true, action: action)
            .accessibilityIdentifier(id)
    }
}

/// The header at the leading side, as a contact row grown large: a 64 pt avatar, then the name (it wraps), the
/// position or group lines, the own card's mark (`user_profile_self`) and the ISU with copy.
struct ProfileHeader: View {
    let page: UserProfileUiStateContent
    let copyIsu: (Int32) -> Void

    /// The line of `bodyMedium`; the ISU's target grows around it without moving the lines.
    @ScaledMetric(relativeTo: .subheadline) private var line: CGFloat = 20

    var body: some View {
        HStack(alignment: .center, spacing: ItmoSpacing.content) {
            ItmoAvatar(initials: page.initials, pictureUrl: page.pictureUrl, size: 64)
            VStack(alignment: .leading, spacing: 2) {
                Text(verbatim: page.displayName.resolved)
                    .font(.itmo(.titleLarge, emphasized: true))
                    .fixedSize(horizontal: false, vertical: true)
                    .accessibilityAddTraits(.isHeader)
                ForEach(Array(page.headline.enumerated()), id: \.offset) { _, text in
                    Text(verbatim: text.resolved)
                        .font(.itmo(.bodyMedium))
                        .foregroundStyle(.secondary)
                        .fixedSize(horizontal: false, vertical: true)
                }
                if page.own {
                    ItmoStatusPill(pill: ItmoPill(text: AppStrings.string("user_profile_self")))
                }
                isu
            }
            Spacer(minLength: 0)
        }
        .padding(.top, ItmoSpacing.compact)
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("user_profile_hero")
    }

    /// The ISU with a copy symbol: a tap copies the number, which the host confirms. The line keeps its own height
    /// in the header; the target around it is a full one.
    private var isu: some View {
        let slack = max(0, (ItmoMetrics.touchTarget - line) / 2)
        return Button { copyIsu(page.isu) } label: {
            HStack(spacing: ItmoSpacing.related) {
                Text(verbatim: isuText("user_subtitle_isu", page.isu))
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
        .accessibilityLabel(Text(verbatim: isuText("person_isu_copy", page.isu)))
        .accessibilityIdentifier("user_profile_isu")
    }
}

/// The card's two compact buttons: the first is the prominent one unless its action is a quiet one (a state a tap
/// takes back). Each says its full action to VoiceOver; the invitation carries the app mark, the write button the
/// symbol of where it writes.
struct ProfileActionButtons: View {
    let page: UserProfileUiStateContent
    let act: (CardAction) -> Void

    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        ItmoCompactButtonRow {
            ForEach(Array(page.actions.enumerated()), id: \.offset) { index, action in
                button(action, index: index)
            }
        }
        .disabled(page.busy)
    }

    @ViewBuilder
    private func button(_ action: CardAction, index: Int) -> some View {
        let id = action == .writeReview ? "user_profile_write_review"
            : index == 0 ? "user_profile_primary" : "user_profile_secondary"
        let button = Button { act(action) } label: { label(action) }
            .buttonStyle(ItmoCompactButtonStyle(prominent: index == 0 && !action.quiet))
            .accessibilityLabel(Text(verbatim: page.spokenLabel(action: action).resolved))
            .accessibilityIdentifier(id)
        if action == .friends {
            button.accessibilityHint(Text(verbatim: AppStrings.string("user_profile_remove_friend")))
        } else {
            button
        }
    }

    private func label(_ action: CardAction) -> some View {
        HStack(spacing: ItmoSpacing.compact) {
            if action == .invite {
                Text(verbatim: AppStrings.string("user_profile_invite_prefix"))
                ItmoMark()
                    .frame(width: 22, height: 22)
                    .background(.white, in: Circle())
            } else {
                if let symbol = symbol(action) {
                    symbol.image.font(.itmo(.labelLarge)).accessibilityHidden(true)
                }
                Text(verbatim: action.label.resolved)
            }
        }
        // One line while the text is of a regular size; a large one wraps inside the stacked button.
        .lineLimit(typeSize.isAccessibilitySize ? nil : 1)
        .multilineTextAlignment(.center)
    }

    private func symbol(_ action: CardAction) -> AppSymbol? {
        switch action {
        case .addFriend: .personAdd
        case .acceptRequest, .friends: .check
        case .write: page.write?.icon.symbol
        default: nil
        }
    }
}

/// The person's links as a centred row of icons in quiet tiles, without captions: the pages of the university
/// services (My ITMO, ISU) first, then a contact each. A tap hands the link to `open`; the menu of a contact copies
/// the value it shows. The row wraps when the links do not fit one line. Nothing without links. It knows nothing of
/// the card around it, so it can move.
struct ProfileLinkButtons: View {
    let links: [ProfileLink]
    let open: (ProfileLink) -> Void
    let copy: (String) -> Void

    var body: some View {
        if !links.isEmpty {
            ItmoFlow(spacing: ItmoSpacing.related, centered: true) {
                ForEach(Array(links.enumerated()), id: \.offset) { _, link in
                    ItmoIconTileButton(symbol: link.icon.symbol, label: link.spokenLabel.resolved) { open(link) }
                        .contextMenu {
                            if let value = link.copyValue {
                                Button { copy(value) } label: {
                                    Label(AppStrings.string("person_contact_copy"), systemImage: AppSymbol.contentCopy.systemName)
                                }
                            }
                        }
                        .accessibilityIdentifier(link.identifier)
                }
            }
            .frame(maxWidth: .infinity)
            .accessibilityElement(children: .contain)
            .accessibilityIdentifier("user_profile_services")
        }
    }
}

extension ProfileLink {
    /// `user_profile_service_my_itmo`, `user_profile_service_isu`; a contact is `user_profile_link_<icon id>`.
    var identifier: String {
        service.map { "user_profile_service_\($0.id)" } ?? "user_profile_link_\(icon.id)"
    }
}

/// One card of plain lines: the facts, then, once the details are open, the rest, then the contacts as text that a
/// tap copies: every one of up to two, else the first and a row for the rest until it opens them. The lesson
/// now is the first line, with a dot. A contact line and that row are as dense as the others: the target is the line
/// and half of the gap to each neighbour, below a full touch target on purpose (docs/design.md, the person card's
/// exceptions).
struct ProfileFacts: View {
    let page: UserProfileUiStateContent
    let toggle: () -> Void
    let more: () -> Void
    let copy: (String) -> Void

    /// The line of the toggle's `labelLarge`.
    @ScaledMetric(relativeTo: .subheadline) private var line: CGFloat = 20

    var body: some View {
        let plain = page.detailsExpanded ? page.facts + page.details : page.facts
        // The contacts close the list, as lines of the same height and at the same gap as the facts above them.
        let contacts = page.contactLines.shown
        let bleed = ItmoSpacing.compact / 2
        ItmoCard {
            VStack(alignment: .leading, spacing: 0) {
                VStack(alignment: .leading, spacing: ItmoSpacing.compact) {
                    ForEach(Array(plain.enumerated()), id: \.offset) { _, fact in
                        ProfileFactLine(fact: fact)
                            .accessibilityElement(children: .combine)
                            .accessibilityIdentifier(fact.kind == .now ? "user_profile_now" : "user_profile_fact")
                    }
                    ForEach(Array(contacts.enumerated()), id: \.offset) { _, fact in
                        if let contact = fact.contact {
                            Button { copy(contact.value) } label: {
                                // The target takes half a gap on each side without moving the line.
                                ProfileFactLine(fact: fact)
                                    .padding(.vertical, bleed)
                                    .contentShape(.rect)
                                    .padding(.vertical, -bleed)
                            }
                            .buttonStyle(.plain)
                            .accessibilityHint(Text(verbatim: AppStrings.string("person_contact_copy")))
                            .accessibilityIdentifier("user_profile_contact")
                        }
                    }
                    if let label = page.contactLines.more?.resolved {
                        moreContacts(label, bleed: bleed)
                    }
                }
                if !page.details.isEmpty { detailsToggle }
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("user_profile_facts")
    }

    /// The row for the rest of the contacts (`user_profile_more_contacts`) with a chevron, in line with the text of the contact above it and in the tint of the toggle
    /// under the facts; it goes away once it has opened the rest.
    private func moreContacts(_ label: String, bleed: CGFloat) -> some View {
        Button(action: more) {
            HStack(spacing: ItmoSpacing.related) {
                Text(verbatim: label)
                AppSymbol.summaryExpand.image.accessibilityHidden(true)
                Spacer(minLength: 0)
            }
            .font(.itmo(.labelLarge, emphasized: true))
            .foregroundStyle(ItmoColor.primary)
            .padding(.leading, ProfileFactLine.glyph + ItmoSpacing.content)
            .frame(minHeight: line)
            // The target takes half a gap on each side without moving the line.
            .padding(.vertical, bleed)
            .contentShape(.rect)
            .padding(.vertical, -bleed)
        }
        .buttonStyle(.plain)
        .accessibilityIdentifier("user_profile_more_contacts")
    }

    /// The toggle under the facts, in line with their text. Its target reaches into the card's padding and over the
    /// gap above it, so the label sits one gap of the lines under the last of them.
    private var detailsToggle: some View {
        let expanded = page.detailsExpanded
        return Button(action: toggle) {
            HStack(spacing: ItmoSpacing.related) {
                Text(verbatim: AppStrings.string(expanded ? "person_details_less" : "person_details_more"))
                (expanded ? AppSymbol.summaryCollapse : AppSymbol.summaryExpand).image.accessibilityHidden(true)
            }
            .font(.itmo(.labelLarge, emphasized: true))
            .frame(minHeight: ItmoMetrics.touchTarget)
            .contentShape(.rect)
        }
        .buttonStyle(.borderless)
        .itmoTint()
        .accessibilityValue(Text(verbatim: AppStrings.string(expanded ? "person_details_expanded" : "person_details_collapsed")))
        .accessibilityIdentifier("user_profile_details_toggle")
        .padding(.leading, ProfileFactLine.glyph + ItmoSpacing.content)
        .padding(.top, ItmoSpacing.compact - (ItmoMetrics.touchTarget - line) / 2)
        .padding(.bottom, -ItmoSpacing.content)
    }
}

/// A small glyph (a dot for the lesson now), the text and its quieter notes. A contact shows the name of its kind
/// before the value and a copy mark after it.
struct ProfileFactLine: View {
    let fact: ProfileFact

    /// The glyph column.
    static let glyph: CGFloat = 20

    /// The line of `bodyMedium`, which the glyph is centred on.
    @ScaledMetric(relativeTo: .subheadline) private var line: CGFloat = 20

    var body: some View {
        HStack(alignment: .top, spacing: ItmoSpacing.content) {
            glyph.frame(width: Self.glyph, height: line)
            VStack(alignment: .leading, spacing: 0) {
                Text(text)
                    .font(.itmo(.bodyMedium, emphasized: fact.kind == .now))
                    .fixedSize(horizontal: false, vertical: true)
                ForEach(Array(fact.notes.enumerated()), id: \.offset) { _, note in
                    Text(verbatim: note.resolved)
                        .font(.itmo(.bodySmall))
                        .foregroundStyle(.secondary)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
            Spacer(minLength: 0)
            if fact.contact != nil {
                // Centred on the first line, as the glyph at the start is.
                AppSymbol.contentCopy.image
                    .font(.itmo(.bodySmall))
                    .foregroundStyle(.secondary)
                    .frame(height: line)
                    .accessibilityHidden(true)
            }
        }
    }

    /// The fact's text; a contact's kind goes before its value in the quiet colour.
    private var text: AttributedString {
        var value = AttributedString(fact.text.resolved)
        guard let label = fact.contact?.label?.resolved else { return value }
        var prefix = AttributedString("\(label): ")
        prefix.foregroundColor = .secondary
        value = prefix + value
        return value
    }

    @ViewBuilder private var glyph: some View {
        if fact.kind == .now {
            Circle().fill(ItmoColor.primary).frame(width: 8, height: 8).accessibilityHidden(true)
        } else {
            symbol.image
                .font(.itmo(.bodyMedium))
                .foregroundStyle(.secondary)
                .accessibilityHidden(true)
        }
    }

    private var symbol: AppSymbol {
        switch fact.kind {
        case .now, .next: .schedule
        case .teaches: .school
        case .room: .locationOn
        case .group: .group
        case .birthday: .cake
        case .contact: fact.contact?.icon.symbol ?? .info
        }
    }
}
