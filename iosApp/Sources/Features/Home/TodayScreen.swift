import Shared
import SwiftUI
import UIKit

/// Today (docs/features/home.md) over the shared `TodayViewModel`: the day as one rail (the lessons that are over one
/// line each, the rest with the countdown and the buttons in its rows, tomorrow as its last line), tomorrow's lessons
/// once today is over or free, the things to do and the friends' birthdays, each when there is something, under the
/// root header of `TodayHeaderViewModel` (the date, the bell with the count of unseen events); the header stays static
/// while the list scrolls under it. A key the demo refuses says `error_demo_unavailable`, as Android's shell does.
struct TodayScreen: View {
    let router: AppRouter
    @State private var header = ObservableViewModel(TodayHeaderViewModel.self, state: \.uiState)
    @State private var model = ObservableViewModel(TodayViewModel.self, state: \.uiState)
    @State private var recap = RecapBanner.model()
    @State private var message: SettingsMessage?

    var body: some View {
        TodayContent(
            state: model.state,
            actions: TodayContentActions(
                lesson: { open(target: $0) },
                join: { url in URL(string: url).map { UIApplication.shared.open($0) } },
                route: { opened(router.open($0)) },
                entry: { router.open(entry: $0) },
                retry: { model.viewModel.refresh(mode: .force) }
            ),
            banner: recap.state.shown
                ? AnyView(RecapBanner(model: recap) { opened(router.open(RecapRoutes.Recap.shared)) }) : nil
        )
        .refreshable {
            await model.pullRefresh({ $0.refresh(mode: .pull) }, while: {
                ($0.uiState.value as? TodayUiStateContent)?.refreshing == true
            })
        }
        .itmoRootHeader(title: header.state.title.resolved, subtitle: header.state.subtitle.resolved) {
            ItmoBellButton(label: AppStrings.string("today_notifications"), badge: Int(header.state.badge)) {
                opened(router.open(AppRoutes.Bell.shared))
            }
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
        .animation(.default, value: recap.state.shown)
        .observing(header)
        .observing(model)
        .observing(recap)
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("shell.root.home")
        .onAppear {
            model.viewModel.ensureDataLoaded()
            #if DEBUG
            NotificationFixtures.postIfRequested()
            #endif
        }
    }

    private func open(target: LessonTarget) {
        switch onEnum(of: target) {
        case let .lesson(lesson): opened(router.open(AppRoutes.LessonDetails(args: lesson.args)))
        case let .pendingSport(sport): opened(router.open(AppRoutes.PendingSportDetails(args: sport.args)))
        case let .roomBooking(booking): opened(router.open(booking.route))
        }
    }

    private func opened(_ opening: RouteOpening) {
        guard opening == .refusedInDemo else { return }
        let text = AppStrings.string("error_demo_unavailable")
        message = SettingsMessage(text: text)
        AccessibilityNotification.Announcement(text).post()
    }
}

/// What Today asks its host to do: `route` opens a screen over Today (the map, a person), `entry` runs an entry route
/// (a thing to do, the schedule on tomorrow).
struct TodayContentActions {
    var lesson: (LessonTarget) -> Void = { _ in }
    var join: (String) -> Void = { _ in }
    var route: (any AppRoute) -> Void = { _ in }
    var entry: (EntryRoute) -> Void = { _ in }
    var retry: () -> Void = {}
}

/// Today's list without the ViewModel: loading, the error with retry, a free day's words, today's rail (dimmed under
/// "data as of 11:44" after a failed refresh), tomorrow's lessons once today is over or free, the things to do and
/// the birthdays.
struct TodayContent: View {
    let state: TodayUiState
    var actions = TodayContentActions()
    /// A card above the day: the year recap's.
    var banner: AnyView?

    /// The birthdays shown before the rest fold into one row; a single one more is shown as itself.
    private static let visibleBirthdays = 2
    @State private var birthdaysExpanded = false

    var body: some View {
        ItmoScreenStack {
            switch onEnum(of: state) {
            case .loading:
                ItmoLoadingView()
                    .padding(.top, ItmoSpacing.section)
                    .accessibilityIdentifier("today.loading")
            case let .failed(failed):
                ItmoErrorView(
                    title: AppStrings.string("common_load_error_title"),
                    description: AppErrorTextsKt.toUiText(failed.error).resolved,
                    retry: actions.retry
                )
                .accessibilityIdentifier("today.error")
            case let .content(content):
                if let banner { banner }
                body(of: content)
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("today.list")
    }

    @ViewBuilder
    private func body(of content: TodayUiStateContent) -> some View {
        // A free day says so first; after a day that is over it follows the day ("no classes tomorrow").
        if let free = content.free, content.past == nil { self.free(free) }
        if content.past != nil || content.day != nil {
            if let stale = content.stale {
                ItmoStale(since: stale.resolved) { today(content) }
            } else {
                today(content)
            }
        } else if let stale = content.stale, content.tomorrowDay == nil {
            // Nothing of the day is left to dim: the note alone says how old the lessons are.
            ItmoStale(since: stale.resolved) { EmptyView() }
        }
        if let free = content.free, content.past != nil { self.free(free) }
        if let day = content.tomorrowDay {
            ItmoSectionHeader(title: day.title?.resolved ?? "", count: day.count?.resolved)
            if let stale = content.stale, content.past == nil {
                ItmoStale(since: stale.resolved) { tomorrow(day) }
            } else {
                tomorrow(day)
            }
        }
        if !content.todos.isEmpty {
            ItmoSectionHeader(title: AppStrings.string("today_todo_title"))
            ItmoListGroup {
                ForEach(content.todos, id: \.id) { todo in
                    ItmoActionsRow(
                        title: todo.title.resolved,
                        subtitle: todo.reason.resolved,
                        symbol: todo.icon.symbol,
                        tone: .warn
                    ) {
                        ItmoRowButton(title: todo.action.resolved) { actions.entry(todo.target) }
                    }
                    .accessibilityElement(children: .contain)
                    .accessibilityIdentifier("today.todo.\(todo.id)")
                }
            }
        }
        if !content.birthdays.isEmpty {
            ItmoSectionHeader(title: AppStrings.string("today_birthdays_title"))
            birthdays(content.birthdays)
        }
    }

    /// "No classes today", or "No classes" over "Today and tomorrow are free": the screen's only words about the day.
    private func free(_ free: TodayFree) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(verbatim: free.title.resolved).font(.itmo(.titleLarge))
            if let text = free.text {
                Text(verbatim: text.resolved).font(.itmo(.bodyMedium)).foregroundStyle(.secondary)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, ItmoSpacing.related)
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier("today.free")
    }

    /// Today on one rail: the lessons that are over, then the day (or the end mark once it is over), then tomorrow as
    /// its last line. A lesson row opens its sheet; the rows that matter now carry their button.
    private func today(_ content: TodayUiStateContent) -> some View {
        let past = content.past
        let briefs: [ItmoTimelineRow] = (past?.lessons ?? []).enumerated().map { index, lesson in
            .brief(
                id: "brief-\(index)",
                start: LessonUi.minutes(lesson.start),
                text: ([lesson.subject] + [lesson.place?.resolved].compactMap { $0 }).joined(separator: " · "),
                type: ItmoLessonType(typeId: Int(lesson.typeId)),
                cancelled: lesson.cancelled
            )
        }
        let rest: [ItmoTimelineRow] = if let day = content.day {
            day.items.kitRows
        } else if let end = past?.end {
            [.end(time: LessonUi.minutes(end), reached: true, label: past?.endLabel?.resolved)]
        } else {
            []
        }
        let offset = briefs.count
        return VStack(alignment: .leading, spacing: 0) {
            ItmoLessonTimeline(
                rows: briefs + rest,
                showsNow: true,
                action: { index in
                    content.day?.actions.first { Int($0.index) == index - offset }.map(button)
                },
                onLesson: { index in
                    guard let items = content.day?.items, items.indices.contains(index - offset),
                          let lesson = items[index - offset] as? TimelineItemLesson else { return }
                    actions.lesson(lesson.lesson.target)
                }
            )
            .accessibilityElement(children: .contain)
            .accessibilityIdentifier("today.day")
            if let tomorrow = content.tomorrow {
                ItmoTimelineLink(text: tomorrow.text.resolved, symbol: .calendarMonth) { actions.entry(tomorrow.target) }
                    .accessibilityIdentifier("today.tomorrow")
            }
        }
    }

    /// The way to the room is the place itself, tonal; "join" is filled while the lesson runs.
    private func button(_ action: TodayLessonAction) -> ItmoTimelineAction {
        switch onEnum(of: action) {
        case let .route(route):
            ItmoTimelineAction(title: route.place.resolved, symbol: .directions) { actions.route(route.route) }
        case let .join(join):
            ItmoTimelineAction(title: AppStrings.string("today_join"), symbol: .videocam, prominent: join.now) {
                actions.join(join.url)
            }
        }
    }

    /// Tomorrow's lessons once today is over or free: a plain timeline, no countdown and no buttons.
    private func tomorrow(_ day: TodayDay) -> some View {
        ItmoLessonTimeline(rows: day.items.kitRows) { index in
            if let lesson = day.items[index] as? TimelineItemLesson { actions.lesson(lesson.lesson.target) }
        }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("today.tomorrowDay")
    }

    /// Friends whose birthday is within a week; past two the rest fold into "3 more this week" with their names,
    /// which opens them in place.
    private func birthdays(_ birthdays: [TodayBirthday]) -> some View {
        let folded = !birthdaysExpanded && birthdays.count > Self.visibleBirthdays + 1
        let shown = folded ? Array(birthdays.prefix(Self.visibleBirthdays)) : birthdays
        let rest = birthdays.dropFirst(Self.visibleBirthdays)
        return ItmoListGroup(inset: 68) {
            ForEach(shown, id: \.isu) { person in birthday(person) }
            if folded {
                ItmoRow(
                    title: AppStrings.string("today_birthdays_more", [rest.count]),
                    subtitle: rest.map { $0.title.resolved }.joined(separator: ", "),
                    chevron: true,
                    action: { birthdaysExpanded = true }
                )
                .accessibilityIdentifier("today.birthdaysMore")
            }
        }
    }

    /// A friend whose birthday is within a week: the person, the day, "today" on the day itself; opens the person.
    private func birthday(_ person: TodayBirthday) -> some View {
        ItmoRow(
            title: person.title.resolved,
            subtitle: person.text.resolved,
            chevron: true,
            action: { actions.route(person.target) },
            leading: { ItmoAvatar(initials: person.initials, pictureUrl: person.pictureUrl) },
            accessory: {
                if person.today {
                    ItmoStatusPill(pill: ItmoPill(text: AppStrings.string("today_birthday_today"), tone: .primary))
                }
            }
        )
        .accessibilityIdentifier("today.birthday.\(person.isu)")
    }
}
