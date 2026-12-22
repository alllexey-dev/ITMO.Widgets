import MapLibre
import Shared
import SwiftUI

/// What the screen and its map tell each other past the shared state: what covers the plan (the camera keeps clear of
/// it) and how far the plan is turned, for the compass.
@MainActor @Observable
final class MapChrome {
    /// How much of each edge of the window is covered, the safe area included.
    @ObservationIgnored var insets = EdgeInsets()
    /// Degrees from upright, or nil when the plan looks upright.
    var turn: Double?
    @ObservationIgnored var straighten: () -> Void = {}
}

/// Colours of the plan the screen needs too.
enum MapColor {
    /// What lies behind the plan (`CampusMapStyle`, a `#rrggbb`).
    static func background(dark: Bool) -> Color {
        let value = Int(CampusMapStyle.shared.background(dark: dark).dropFirst(), radix: 16) ?? 0
        return Color(red: Double(value >> 16 & 0xff) / 255, green: Double(value >> 8 & 0xff) / 255, blue: Double(value & 0xff) / 255)
    }
}

/// The native plan (MapLibre iOS) of a `MapScene`. The style is loaded once per appearance; a floor, a building, a
/// selection or a route only replaces the data of its sources, so the plan never goes blank. The gestures are
/// MapLibre's: a pan with inertia, pinch, double tap, a one-finger zoom, turning and tilting with two fingers; a plan
/// left almost upright settles upright. `tap` gets the point of the plan and the zoom.
struct IndoorMapView: UIViewRepresentable {
    let scene: MapScene
    let chrome: MapChrome
    let tap: (MapPoint, Double) -> Void
    @Environment(\.colorScheme) private var colorScheme

    func makeCoordinator() -> Coordinator { Coordinator(chrome: chrome) }

    func makeUIView(context: Context) -> MLNMapView {
        let view = MLNMapView(frame: .zero)
        // Until the first plan is drawn the view would show an empty frame; the screen's background shows through.
        view.alpha = 0
        view.delegate = context.coordinator
        // The camera positions come from the shared code, which knows what covers the plan.
        view.automaticallyAdjustsContentInset = false
        view.preferredFramesPerSecond = .maximum
        // The plan's source is in the licences, not on the map (docs/features/map.md).
        view.logoView.isHidden = true
        view.attributionButton.isHidden = true
        // The screen has a compass of its own: MapLibre's knows north, not the building's upright.
        view.compassView.compassVisibility = .hidden
        view.accessibilityLabel = AppStrings.string("map_title")
        let gesture = UITapGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.tapped(_:)))
        view.gestureRecognizers?.compactMap { $0 as? UITapGestureRecognizer }.forEach { gesture.require(toFail: $0) }
        view.addGestureRecognizer(gesture)
        context.coordinator.attach(view)
        return view
    }

    func updateUIView(_ view: MLNMapView, context: Context) {
        context.coordinator.tap = tap
        context.coordinator.apply(scene, dark: colorScheme == .dark, to: view)
    }

    static func dismantleUIView(_ view: MLNMapView, coordinator: Coordinator) { coordinator.detach() }

    @MainActor
    final class Coordinator: NSObject, MLNMapViewDelegate {
        var tap: (MapPoint, Double) -> Void = { _, _ in }
        private let chrome: MapChrome
        private var isDark: Bool?
        private var style: MLNStyle?
        private var scene: MapScene?
        /// What each source shows or is about to, so an update hands MapLibre only what has changed.
        private var wanted: [String: String] = [:]
        private var drawing: Task<Void, Never>?
        private var framed: Int32?
        private var served: Int32?
        private var isShown = false

        init(chrome: MapChrome) { self.chrome = chrome }

        func attach(_ view: MLNMapView) {
            chrome.straighten = { [weak self, weak view] in
                guard let self, let view, let scene = self.scene else { return }
                self.go(to: scene.cameras.upright(current: self.camera(of: view)), in: view, duration: Self.move)
            }
        }

        func detach() {
            drawing?.cancel()
            chrome.straighten = {}
        }

        func apply(_ scene: MapScene, dark: Bool, to view: MLNMapView) {
            self.scene = scene
            if dark != isDark {
                isDark = dark
                style = nil
                view.styleURL = Self.styleURL(dark: dark)
                return
            }
            show(in: view)
            follow(in: view)
        }

        /// The sources that differ from the scene, read off the main thread and shown together, so a floor never
        /// mixes with the previous one. Another building is framed in the same moment its plan appears.
        private func show(in view: MLNMapView) {
            guard let scene, let style else { return }
            let floor = scene.drawing
            let stale = [
                (CampusMapStyle.shared.AREAS, floor.key, floor.areas),
                (CampusMapStyle.shared.WALLS, floor.key, floor.walls),
                (CampusMapStyle.shared.THINGS, floor.key, floor.things),
                (CampusMapStyle.shared.LABELS, floor.key, floor.labels),
                (CampusMapStyle.shared.MATCHES, scene.matches, scene.matches),
                (CampusMapStyle.shared.ROUTE, scene.route, scene.route),
                (CampusMapStyle.shared.SELECTION, scene.selection, scene.selection),
            ].filter { wanted[$0.0] != $0.1 }
            guard !stale.isEmpty || framed != scene.buildingId else { return }
            for (source, key, _) in stale { wanted[source] = key }
            let previous = drawing
            drawing = Task { [weak self, weak view] in
                let shapes = await Task.detached(priority: .userInitiated) { stale.map { Shape($0.2) } }.value
                await previous?.value
                guard let self, let view, !Task.isCancelled, self.style === style else { return }
                for ((source, key, _), shape) in zip(stale, shapes) where self.wanted[source] == key {
                    (style.source(withIdentifier: source) as? MLNShapeSource)?.shape = shape.value
                }
                await self.frame(in: view)
            }
        }

        /// Puts the plan of another building on the screen without a movement.
        private func frame(in view: MLNMapView) async {
            // The first plan waits for the layout: the size of the view and what covers it are part of the camera.
            for _ in 0..<50 where view.bounds.width == 0 || chrome.insets.top == 0 {
                try? await Task.sleep(for: .milliseconds(10))
            }
            guard let scene, framed != scene.buildingId, view.bounds.width > 0 else { return }
            framed = scene.buildingId
            let cameras = scene.cameras
            let window = window(of: view)
            let home = cameras.building(window: window)
            view.minimumZoomLevel = cameras.minZoom(window: window)
            view.maximumZoomLevel = cameras.maxZoom
            let camera = scene.move.flatMap { cameras.after(move: $0, window: window, current: home) } ?? home
            served = scene.move?.id
            go(to: camera, in: view, duration: 0)
            // A plan no frame comes for still shows.
            Task { [weak self, weak view] in
                try? await Task.sleep(for: .seconds(2))
                if let self, let view { self.reveal(view) }
            }
        }

        /// Serves the scene's camera move, each once, so a pan is not undone by the next update.
        private func follow(in view: MLNMapView) {
            guard let scene, framed == scene.buildingId, let move = scene.move, move.id != served else { return }
            served = move.id
            Task { [weak self, weak view] in
                // The panel that opens with the move measures itself first: its height is part of where the camera goes.
                try? await Task.sleep(for: .milliseconds(40))
                guard let self, let view, self.served == move.id, self.framed == scene.buildingId else { return }
                let from = self.camera(of: view)
                guard let camera = scene.cameras.after(move: move, window: self.window(of: view), current: from) else { return }
                self.go(to: camera, in: view, duration: Self.move)
            }
        }

        private func reveal(_ view: MLNMapView) {
            guard !isShown, framed != nil else { return }
            isShown = true
            UIView.animate(withDuration: 0.16) { view.alpha = 1 }
        }

        // MARK: Camera

        private func window(of view: MLNMapView) -> MapWindow {
            let insets = chrome.insets
            return MapWindow(
                width: view.bounds.width, height: view.bounds.height,
                left: insets.leading, top: insets.top, right: insets.trailing, bottom: insets.bottom
            )
        }

        private func camera(of view: MLNMapView) -> MapCamera {
            let center = view.centerCoordinate
            return MapCamera(
                latitude: center.latitude, longitude: center.longitude,
                zoom: view.zoomLevel, bearing: view.direction, pitch: view.camera.pitch
            )
        }

        private func go(to camera: MapCamera, in view: MLNMapView, duration: TimeInterval) {
            let altitude = MLNAltitudeForZoomLevel(camera.zoom, camera.pitch, camera.latitude, view.bounds.size)
            let target = MLNMapCamera(
                lookingAtCenter: CLLocationCoordinate2D(latitude: camera.latitude, longitude: camera.longitude),
                altitude: altitude, pitch: camera.pitch, heading: camera.bearing
            )
            view.setCamera(target, withDuration: duration, animationTimingFunction: CAMediaTimingFunction(name: .easeInEaseOut))
        }

        /// Degrees from upright in -180..180, or nil when the plan looks upright.
        private func turn(of view: MLNMapView) -> Double? {
            guard let scene else { return nil }
            let turn = (view.direction - scene.cameras.bearing + 540).truncatingRemainder(dividingBy: 360) - 180
            return abs(turn) > Self.upright || view.camera.pitch > Self.upright ? turn : nil
        }

        @objc func tapped(_ gesture: UITapGestureRecognizer) {
            guard let view = gesture.view as? MLNMapView else { return }
            let at = view.convert(gesture.location(in: view), toCoordinateFrom: view)
            tap(MapPoint(longitude: at.longitude, latitude: at.latitude), view.zoomLevel)
        }

        // MARK: MLNMapViewDelegate

        nonisolated func mapView(_ mapView: MLNMapView, didFinishLoading style: MLNStyle) {
            MainActor.assumeIsolated {
                self.style = style
                wanted = [:]
                for name in CampusMapStyle.shared.IMAGES {
                    if let image = MapMark.image(name) { style.setImage(image, forName: name) }
                }
                show(in: mapView)
            }
        }

        nonisolated func mapViewDidFinishRenderingFrame(_ mapView: MLNMapView, fullyRendered: Bool) {
            guard fullyRendered else { return }
            MainActor.assumeIsolated { reveal(mapView) }
        }

        /// The middle of the screen stays over the building or a little around it.
        nonisolated func mapView(_ mapView: MLNMapView, shouldChangeFrom oldCamera: MLNMapCamera, to newCamera: MLNMapCamera) -> Bool {
            MainActor.assumeIsolated {
                guard let bounds = scene?.cameras.bounds, let southWest = bounds.first, let northEast = bounds.second else { return true }
                func over(_ value: Double, _ low: Double, _ high: Double) -> Double { max(low - value, value - high, 0) }
                func away(_ at: CLLocationCoordinate2D) -> Double {
                    over(at.latitude, southWest.latitude, northEast.latitude) + over(at.longitude, southWest.longitude, northEast.longitude)
                }
                return away(newCamera.centerCoordinate) <= away(oldCamera.centerCoordinate)
            }
        }

        nonisolated func mapViewRegionIsChanging(_ mapView: MLNMapView) {
            MainActor.assumeIsolated { chrome.turn = turn(of: mapView) }
        }

        nonisolated func mapView(_ mapView: MLNMapView, regionDidChangeAnimated animated: Bool) {
            MainActor.assumeIsolated {
                let turn = turn(of: mapView)
                chrome.turn = turn
                guard let turn, let scene, abs(turn) < Self.settleTurn, mapView.camera.pitch < Self.settlePitch else { return }
                go(to: scene.cameras.upright(current: camera(of: mapView)), in: mapView, duration: Self.settle)
            }
        }

        // MARK: Style

        /// MapLibre loads a style from a file; it is the same for every building.
        private static func styleURL(dark: Bool) -> URL {
            let url = FileManager.default.temporaryDirectory.appendingPathComponent("campus-map\(dark ? "-dark" : "").json")
            let glyphs = "\(Bundle.main.resourceURL?.absoluteString ?? "")map_glyphs/{fontstack}/{range}.pbf"
            try? CampusMapStyle.shared.json(dark: dark, glyphs: glyphs).write(to: url, atomically: true, encoding: .utf8)
            return url
        }

        private static let move: TimeInterval = 0.35
        private static let settle: TimeInterval = 0.18
        private static let settleTurn = 6.0
        private static let settlePitch: CGFloat = 4
        private static let upright = 0.5
    }

    /// Parsed GeoJSON on its way from the thread that read it to the main one; nobody else holds it.
    private struct Shape: @unchecked Sendable {
        let value: MLNShape?

        init(_ geoJson: String) {
            value = try? MLNShape(data: Data(geoJson.utf8), encoding: String.Encoding.utf8.rawValue)
        }
    }
}
