import Shared
import SwiftUI

/// How iOS shows one key of the shared route model (`AppRoutes`).
enum RouteTarget {
    /// A tab root: opening it selects the tab.
    case tab(ShellTab)
    /// A surface of the session gate (sign-in, first run): the session chooses it, no route opens it.
    case gate
    /// A SwiftUI screen pushed on the selected tab's stack, under the stack's navigation bar.
    case swiftUI(@MainActor () -> AnyView)
    /// A SwiftUI screen pushed like `swiftUI` that takes the whole screen: the stack's navigation bar stays, the tab
    /// bar, the pass accessory and the demo banner go while it is on top (`ShellDestination.isFullScreen`; the
    /// campus map).
    case fullScreen(@MainActor () -> AnyView)
    /// A SwiftUI screen over the whole shell without a bar or a swipe back (the year recap's page has the swipes).
    case cover(@MainActor () -> AnyView)
    /// A sheet above the shell.
    case sheet(ShellSheet)
    /// A SwiftUI sheet above the shell (`ShellSheet.route`), usually an `ItmoSheet` with its own detents.
    case swiftUISheet(@MainActor () -> AnyView)
    /// No iOS screen: a key iOS does not map, such as the debug tools. Such a route has
    /// no entry point on iOS (App Review 2.1) and opening it does nothing.
    case notOnIOS
}

/// The map from shared keys to iOS screens. The one exhaustive switch over `RouteFeature` delegates each key to its
/// feature's `Routes+<Feature>.swift`; a feature changes only its own file. A key no feature claims fails
/// `RouterTests.testEveryRegisteredRouteHasAFeature`, a new feature breaks the build until it has a file.
enum Routes {
    static func target(for route: any AppRoute) -> RouteTarget {
        guard let feature = IosRoutes.shared.feature(route: route) else { return .notOnIOS }
        switch feature {
        case .shell: return shell(route)
        case .account: return account(route)
        case .home: return home(route)
        case .qr: return qr(route)
        case .schedule: return schedule(route)
        case .sport: return sport(route)
        case .social: return social(route)
        case .settings: return settings(route)
        case .recordbook: return recordbook(route)
        case .reviews: return reviews(route)
        case .resources: return resources(route)
        case .calendar: return calendar(route)
        case .map: return map(route)
        case .messages: return messages(route)
        case .dormitory: return dormitory(route)
        case .finances: return finances(route)
        case .booking: return booking(route)
        case .requests: return requests(route)
        case .recap: return recap(route)
        case .debug: return debug(route)
        }
    }

    /// The screen of a pushed destination; a key that has none renders nothing.
    @MainActor
    @ViewBuilder
    static func view(for destination: ShellDestination) -> some View {
        switch target(for: destination.route) {
        case let .swiftUI(make), let .fullScreen(make): make()
        case .tab, .gate, .cover, .sheet, .swiftUISheet, .notOnIOS: EmptyView()
        }
    }

    /// The content of a route sheet (`ShellSheet.route`); a key that is no sheet renders nothing.
    @MainActor
    @ViewBuilder
    static func sheetView(for destination: ShellDestination) -> some View {
        switch target(for: destination.route) {
        case let .swiftUISheet(make): make()
        case .tab, .gate, .swiftUI, .fullScreen, .cover, .sheet, .notOnIOS: EmptyView()
        }
    }

    /// The content of `AppRouter.cover`; a key that is no cover renders nothing.
    @MainActor
    @ViewBuilder
    static func coverView(for destination: ShellDestination) -> some View {
        switch target(for: destination.route) {
        case let .cover(make): make()
        case .tab, .gate, .swiftUI, .fullScreen, .sheet, .swiftUISheet, .notOnIOS: EmptyView()
        }
    }

    /// The tab a tab-root key names, if the shell shows that tab.
    static func tab(of route: any AppRoute) -> ShellTab? {
        guard let root = route as? AppRoutes.TabRoot else { return nil }
        let tab = ShellTab(root.tab)
        return tab.isAvailable ? tab : nil
    }
}
