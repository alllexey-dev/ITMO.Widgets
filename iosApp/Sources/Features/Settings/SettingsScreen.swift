import Shared
import SwiftUI
import UIKit
import UserNotifications
import WidgetKit

/// One settings page: the page's `SettingsViewModel` rendered by `SettingsForm` under the kit's pushed header
/// (`itmoDetailHeader`). Android's Compose pages are not used on iOS.
///
/// The screen feeds the ViewModel what only iOS knows, on appear and on every return to the app: the notification
/// permission and Background App Refresh. It answers the page's events with system pages, the router and a short
/// message at the bottom; the calendar switch asks for calendar access (`CalendarAccess`), the `.ics` row opens
/// `IcsExportSheet`, the root's BARS row `BarsLoginSheet` and the about page's iOS-only row `BetaNoticeSheet`.
/// The tile's event never comes (iOS lists no tile). The widgets page is the gallery (`WidgetGalleryForm`): the screen
/// loads its live previews whenever their settings or the spoiler image change and tells the ViewModel how many
/// widgets of each format WidgetKit has placed. It owns the spoiler image's `CustomSpoilerViewModel`, as Android's
/// gallery entry does: the pass sheet's image row (`settings_qr_custom_image_title`) opens the picker and the crop
/// (`CustomSpoilerPicker`), its reset row (`settings_qr_reset_image_title`) resets the image.
struct SettingsScreen: View {
    @State private var model: ObservableViewModel<SettingsViewModel, SettingsUiState>
    @State private var system = SettingsSystemState()
    @State private var pendingToggles: [SettingRowId: Bool] = [:]
    @State private var message: SettingsMessage?
    @State private var showsCalendarRationale = false
    @State private var showsIcsExport = false
    @State private var showsBarsLogin = false
    @State private var showsBetaNotice = false
    @State private var widgetPreviews = WidgetGalleryPreviews()
    /// Resolved only on the widgets page, the one that lists the image rows.
    @State private var spoiler = ObservableViewModel(CustomSpoilerViewModel.self, state: \.uiState)
    @State private var spoilerPicker = CustomSpoilerPicker()
    private let calendarAccess: CalendarAccess
    @Environment(AppRouter.self) private var router
    @Environment(\.openURL) private var openURL
    @Environment(\.scenePhase) private var scenePhase

    /// [page] is a `SettingsPage` name, `AppRoutes.Settings.page`; an unknown one opens the root.
    init(page: String, calendarAccess: CalendarAccess = CalendarAccess()) {
        self.calendarAccess = calendarAccess
        _model = State(initialValue: ObservableViewModel(state: \.uiState) { store in
            let parameters: [Any?] = settingsPageParameters(page: page)
            guard let model = store.resolve(type: SettingsViewModel.self, parameters: parameters) as? SettingsViewModel
            else {
                preconditionFailure("Koin resolved no SettingsViewModel")
            }
            return model
        })
    }

    var body: some View {
        page
        // The pushed header of the kit, as the notifications and the connection pages.
        .itmoDetailHeader(title: model.state.page.title.resolved, subtitle: model.state.gallery?.subtitle?.resolved)
        .observing(model)
        .onEvents(of: model, \.events) { event in
            handle(event)
        }
        .task {
            await readSystemState()
        }
        // Kotlin's data classes compare by value (`isEqual:`), so a changed setting or theme loads the previews again.
        .task(id: model.state.gallery?.cards.compactMap { $0.preview as? NSObject }) {
            await loadWidgetPreviews()
        }
        .task(id: model.state.gallery != nil) {
            guard model.state.gallery != nil else { return }
            await followSpoilerImage()
        }
        .onChange(of: scenePhase) { _, phase in
            guard phase == .active else { return }
            Task { await readSystemState() }
        }
        // WidgetKit's list lags a widget added or removed on the home screen, so it is read again while the page shows.
        .task {
            while !Task.isCancelled {
                try? await Task.sleep(for: PlacedWidgets.rereadInterval)
                await countPlacedWidgets()
            }
        }
        .onReceive(NotificationCenter.default.publisher(for: UIApplication.backgroundRefreshStatusDidChangeNotification)) { _ in
            Task { await readSystemState() }
        }
        .onChange(of: model.state) {
            pendingToggles = [:]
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
        .calendarAccessRationale(isPresented: $showsCalendarRationale) {
            open(UIApplication.openSettingsURLString)
        }
        .sheet(isPresented: $showsIcsExport) {
            IcsExportSheet()
        }
        .sheet(isPresented: $showsBarsLogin) {
            BarsLoginSheet { showsBarsLogin = false }
        }
        .sheet(isPresented: $showsBetaNotice) {
            BetaNoticeSheet()
        }
        .accessibilityIdentifier("settings.page.\(model.state.page.name.lowercased())")
    }

    @ViewBuilder
    private var page: some View {
        if model.state.loaded, let gallery = model.state.gallery {
            WidgetGalleryForm(
                gallery: gallery,
                sections: model.state.sections,
                previews: widgetPreviews,
                pendingToggles: pendingToggles,
                actions: actions,
                spoilerPicker: spoilerPicker,
                message: message
            )
        } else {
            SettingsForm(state: model.state, system: system, pendingToggles: pendingToggles, actions: actions)
        }
    }

    private var actions: SettingsFormActions {
        let viewModel = model.viewModel
        return SettingsFormActions(
            toggle: { id, checked in
                pendingToggles[id] = checked
                viewModel.onToggleChanged(id: id, checked: checked)
            },
            choose: { id, key in viewModel.onChoiceChanged(id: id, optionKey: key) },
            act: { id in viewModel.onAction(id: id) },
            open: { page in router.open(AppRoutes.Settings(page: page.name)) },
            openBetaNotice: { showsBetaNotice = true }
        )
    }

    private func handle(_ event: any SettingsEvent) {
        switch onEnum(of: event) {
        case .widgetsRefreshStarted:
            show(AppStrings.string("settings_refresh_widgets_started"))
        case .openDiagnostics:
            router.open(AppRoutes.Diagnostics.shared)
        case .closeOverlays:
            // The onboarding flag is reset; the session gate shows the first-run flow, settings only leave.
            router.setPath([], of: router.selectedTab)
        case let .openWebPage(page):
            if let url = SettingsLinks.webPage(page.path) { openURL(url) }
        case let .showMessage(shown):
            pendingToggles = [:]
            show(shown.text.resolved)
        case let .copyText(copied):
            // iOS confirms no copy itself.
            UIPasteboard.general.string = copied.text
            show(copied.confirmation.resolved)
        case let .showError(failure):
            pendingToggles = [:]
            show(AppErrorTextsKt.toUiText(failure.error).resolved)
        case .requestCalendarAccess:
            Task { await turnCalendarSyncOn() }
        case .openIcsExport:
            showsIcsExport = true
        case .openBarsLogin:
            showsBarsLogin = true
        case .openLanguageSettings:
            // iOS lists the app's languages on its page in Settings.
            open(UIApplication.openSettingsURLString)
        case let .openRoute(opened):
            if router.open(opened.route) == .refusedInDemo { show(AppStrings.string("error_demo_unavailable")) }
        case .chooseCustomSpoiler:
            if !spoiler.state.busy { spoilerPicker.start() }
        case .resetCustomSpoiler:
            spoiler.viewModel.resetImage()
        case .requestQrTile:
            // A row `PlatformCapabilities` hides on iOS.
            break
        }
    }

    /// The live previews of the gallery's cards; nothing on another page.
    private func loadWidgetPreviews() async {
        guard let cards = model.state.gallery?.cards else { return }
        widgetPreviews = await WidgetGalleryPreviews.load(cards)
    }

    /// While the gallery shows: the image's state into the page's rows, its outcomes as messages, and a new or reset
    /// image into the previews. The cropped file goes to the ViewModel, a photo that cannot be read says so.
    private func followSpoilerImage() async {
        let images = spoiler.viewModel
        let page = model.viewModel
        spoilerPicker.save = { file in images.saveImage(sourceUri: file.absoluteString) }
        spoilerPicker.fail = { show(AppStrings.string("settings_qr_custom_image_failed")) }
        await withTaskGroup(of: Void.self) { group in
            group.addTask { @MainActor in
                for await image in images.uiState {
                    page.onCustomSpoilerChanged(
                        configured: image.configured?.boolValue ?? false, refreshWidgets: false, busy: image.busy
                    )
                }
            }
            group.addTask { @MainActor in
                for await event in images.events {
                    switch event {
                    case .saved:
                        show(AppStrings.string("settings_qr_custom_image_saved"))
                        await loadWidgetPreviews()
                    case .reset:
                        show(AppStrings.string("settings_qr_custom_image_reset"))
                        await loadWidgetPreviews()
                    case .failed:
                        show(AppStrings.string("settings_qr_custom_image_failed"))
                    }
                }
            }
        }
    }

    /// VoiceOver reads the message as it appears, as TalkBack reads a snackbar.
    private func show(_ text: String) {
        message = SettingsMessage(text: text)
        AccessibilityNotification.Announcement(text).post()
    }

    /// The sync turns on with full access; a refusal just now says so, a refusal for good shows the rationale with
    /// the app's page in Settings. The switch goes back off unless the sync turns on.
    private func turnCalendarSyncOn() async {
        switch await calendarAccess.turnOn() {
        case .granted:
            model.viewModel.onCalendarAccessGranted()
        case .refused:
            pendingToggles = [:]
            show(AppStrings.string("calendar_access_denied"))
        case .rationale:
            pendingToggles = [:]
            showsCalendarRationale = true
        }
    }

    private func readSystemState() async {
        let status = await UNUserNotificationCenter.current().notificationSettings().authorizationStatus
        let granted = [.authorized, .provisional, .ephemeral].contains(status)
        system.backgroundRefresh = UIApplication.shared.backgroundRefreshStatus
        model.viewModel.onNotificationPermissionChanged(granted: granted)
        await countPlacedWidgets()
    }

    /// The home screen widgets of each format WidgetKit has placed (`PlacedWidgets`).
    private func countPlacedWidgets() async {
        let configurations = try? await WidgetCenter.shared.currentConfigurations()
        for (format, count) in PlacedWidgets.counts(configurations?.map { ($0.kind, $0.family) }) {
            model.viewModel.onPlacedWidgets(format: format, count: Int32(count))
        }
    }

    private func open(_ address: String) {
        if let url = URL(string: address) { openURL(url) }
    }
}

/// The home screen widgets of each format in WidgetKit's configurations (kind and family): Lock Screen accessories
/// are not counted, and a list WidgetKit could not give counts as none, so the gallery never keeps an earlier count.
enum PlacedWidgets {
    static let rereadInterval: Duration = .seconds(3)

    static func counts(_ configurations: [(kind: String, family: WidgetFamily)]?) -> [WidgetFormat: Int] {
        let home: Set<WidgetFamily> = [.systemSmall, .systemMedium, .systemLarge, .systemExtraLarge]
        let kinds: [WidgetFormat: String] = [
            .next: NextLessonWidget.kind, .day: DayWidget.kind, .cards: CardsWidget.kind, .list: ClassicListWidget.kind,
            .sport: SportWidget.kind, .pass: QrWidget.kind,
        ]
        let placed = (configurations ?? []).filter { home.contains($0.family) }
        return kinds.mapValues { kind in placed.filter { $0.kind == kind }.count }
    }
}

/// The site pages a settings row opens: `path` under the build's `BackendBaseURL`, which is the site's origin too.
enum SettingsLinks {
    static func webPage(_ path: String, bundle: Bundle = .main) -> URL? {
        guard let origin = bundle.object(forInfoDictionaryKey: "BackendBaseURL") as? String else { return nil }
        return URL(string: origin + path)
    }
}

/// A short message of the page; a new one replaces the shown one.
struct SettingsMessage: Equatable {
    let id = UUID()
    let text: String
}

/// The message at the bottom of a settings page, what a snackbar is on Android; it leaves after a few seconds.
struct SettingsMessageBanner: View {
    /// How long a banner stays: a short confirmation, as Android's snackbar without an action.
    static let lifetime: Duration = .seconds(2)

    let text: String

    var body: some View {
        Text(verbatim: text)
            .font(.itmo(.bodyMedium))
            .foregroundStyle(Color(uiColor: .systemBackground))
            .padding(.horizontal, ItmoSpacing.screenMargin)
            .padding(.vertical, ItmoSpacing.content)
            .background(Capsule().fill(Color(uiColor: .label)))
            .padding(.horizontal, ItmoSpacing.screenMargin)
            .padding(.bottom, ItmoSpacing.section)
            .transition(.move(edge: .bottom).combined(with: .opacity))
            .accessibilityIdentifier("settings.message")
    }
}
