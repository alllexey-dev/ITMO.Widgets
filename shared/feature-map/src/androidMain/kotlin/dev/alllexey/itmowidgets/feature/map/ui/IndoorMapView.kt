package dev.alllexey.itmowidgets.feature.map.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.DisplayMetrics
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.map.domain.catalog.MapPoint
import dev.alllexey.itmowidgets.feature.map.presentation.CampusMapStyle
import dev.alllexey.itmowidgets.feature.map.presentation.MapScene
import dev.alllexey.itmowidgets.feature.map.presentation.drawing.MapCamera
import dev.alllexey.itmowidgets.feature.map.presentation.drawing.MapWindow
import dev.alllexey.itmowidgets.shared.compose.strings.Res
import dev.alllexey.itmowidgets.shared.compose.strings.map_title
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.stringResource
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.sources.GeoJsonSource
import kotlin.coroutines.resume
import kotlin.math.abs

/**
 * The native plan (MapLibre Android) of [scene]. The style is loaded once per theme; a floor, a building, a selection
 * or a route only replaces the data of its sources, so the plan never goes blank. The gestures are MapLibre's: a pan
 * with inertia, pinch, double tap, a one-finger zoom, turning and tilting with two fingers; a plan left almost upright
 * settles upright. [onTap] gets the point of the plan and the zoom.
 *
 * The camera survives a recreation (a fold or unfold, a resize, process death) through [MapCameraMemory] in the saved
 * state; the floor and the selection are the view model's. [chrome] says what covers the plan.
 */
@SuppressLint("ClickableViewAccessibility")
@Composable
fun IndoorMapView(scene: MapScene, chrome: MapChrome, onTap: (MapPoint, Double) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val dark = ItmoTheme.colorScheme.background.luminance() < HALF
    val description = stringResource(Res.string.map_title)
    val base = Color(android.graphics.Color.parseColor(CampusMapStyle.background(dark)))
    val mapView = remember {
        MapLibre.getInstance(context)
        // Until its first full frame the view shows this colour; MapLibre's default is a light beige.
        val options = MapLibreMapOptions.createFromAttributes(context).foregroundLoadColor(base.toArgb())
        MapView(context, options).apply { onCreate(null) }
    }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var framed by remember { mutableStateOf<Int?>(null) }
    /** The first plan is on the screen; until then its background covers the view. */
    var shown by remember { mutableStateOf(false) }
    var memory by rememberSaveable(stateSaver = MapCameraMemory.Saver) { mutableStateOf(MapCameraMemory()) }
    val drawn = remember { DrawnSources() }
    val tap by rememberUpdatedState(onTap)
    val current by rememberUpdatedState(scene)

    fun window(): MapWindow {
        val density = context.resources.displayMetrics.density.toDouble()
        return MapWindow(mapView.width / density, mapView.height / density, top = chrome.top, bottom = chrome.bottom, right = chrome.end)
    }

    MapLifecycle(mapView)
    LaunchedEffect(mapView) {
        mapView.getMapAsync { loaded ->
            loaded.uiSettings.apply {
                // The plan's source is in the licences, not on the map (docs/features/map.md).
                isLogoEnabled = false
                isAttributionEnabled = false
                // The screen has a compass of its own: MapLibre's knows north, not the building's upright.
                isCompassEnabled = false
            }
            loaded.addOnCameraMoveListener {
                chrome.turn = turnOf(loaded.cameraPosition, current.cameras.bearing)
            }
            loaded.addOnCameraIdleListener {
                val building = framed ?: return@addOnCameraIdleListener
                val camera = loaded.cameraPosition.toMapCamera() ?: return@addOnCameraIdleListener
                memory = memory.rested(building, camera)
                val turn = turnOf(loaded.cameraPosition, current.cameras.bearing)
                chrome.turn = turn
                if (turn != null && abs(turn) < SETTLE_TURN && camera.pitch < SETTLE_PITCH) {
                    loaded.animateCamera(CameraUpdateFactory.newCameraPosition(current.cameras.upright(camera).toPosition()), SETTLE_MS)
                }
            }
            loaded.addOnMapClickListener { point ->
                tap(MapPoint(point.longitude, point.latitude), loaded.cameraPosition.zoom)
                true
            }
            chrome.straighten = {
                loaded.cameraPosition.toMapCamera()?.let {
                    loaded.animateCamera(CameraUpdateFactory.newCameraPosition(current.cameras.upright(it).toPosition()), MOVE_MS)
                }
            }
            map = loaded
        }
    }
    LaunchedEffect(map, dark) {
        val loaded = map ?: return@LaunchedEffect
        style = null
        val (json, images) = withContext(Dispatchers.Default) { CampusMapStyle.json(dark, GLYPHS) to images(context) }
        loaded.setStyle(images.entries.fold(Style.Builder().fromJson(json)) { builder, (name, image) -> builder.withImage(name, image) }) {
            drawn.clear()
            style = it
        }
    }
    LaunchedEffect(style, scene) {
        val loaded = map ?: return@LaunchedEffect
        val target = style ?: return@LaunchedEffect
        // Another building is framed in the same frame its plan appears in.
        if (framed != scene.buildingId) {
            while (mapView.width == 0) withFrameNanos {}
            loaded.frame(scene, window(), memory)
            memory = memory.served(scene.move)
            framed = scene.buildingId
        }
        drawn.show(scene, target)
        // Reading the sources takes MapLibre a moment more: lifted now, the cover would show an empty ground.
        if (!shown) withTimeoutOrNull(COVER_LIMIT_MS) { mapView.awaitFullFrame() }
        shown = true
    }
    LaunchedEffect(framed, scene.move) {
        val loaded = map ?: return@LaunchedEffect
        if (framed != scene.buildingId) return@LaunchedEffect
        val move = scene.move
        val isNew = memory.isNew(move)
        memory = memory.served(move)
        if (!isNew || move == null) return@LaunchedEffect
        // The panel that opens with the move measures itself first: its height is part of where the camera goes.
        repeat(2) { withFrameNanos {} }
        val from = loaded.cameraPosition.toMapCamera() ?: return@LaunchedEffect
        scene.cameras.after(move, window(), from)?.let {
            loaded.animateCamera(CameraUpdateFactory.newCameraPosition(it.toPosition()), MOVE_MS)
        }
    }
    val cover by animateFloatAsState(if (shown) 0f else 1f, tween(COVER_MS), label = "cover")
    Box(modifier) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize(), update = { it.contentDescription = description })
        if (cover > 0f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = cover }.background(base))
    }
}

/** Reads what every plan needs while the first one is on its way. */
@Composable
internal fun WarmIndoorMap() {
    val context = LocalContext.current.applicationContext
    LaunchedEffect(context) {
        withContext(Dispatchers.Default) { images(context) }
        MapLibre.getInstance(context)
    }
}

/** Until a frame with everything the sources hold is on the screen. */
private suspend fun MapView.awaitFullFrame() = suspendCancellableCoroutine { waiting ->
    val listener = object : MapView.OnDidFinishRenderingFrameListener {
        override fun onDidFinishRenderingFrame(fully: Boolean, frameEncodingTime: Double, frameRenderingTime: Double) {
            if (!fully || !waiting.isActive) return
            removeOnDidFinishRenderingFrameListener(this)
            waiting.resume(Unit)
        }
    }
    addOnDidFinishRenderingFrameListener(listener)
    waiting.invokeOnCancellation { post { removeOnDidFinishRenderingFrameListener(listener) } }
}

@Composable
private fun MapLifecycle(mapView: MapView) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            mapView.onStop()
            mapView.onDestroy()
        }
    }
}

/** Puts the plan of [scene] on the screen without a movement: where the camera was, else the building, else its move. */
private fun MapLibreMap.frame(scene: MapScene, window: MapWindow, memory: MapCameraMemory) {
    val cameras = scene.cameras
    val (southWest, northEast) = cameras.bounds
    setLatLngBoundsForCameraTarget(null)
    setMinZoomPreference(cameras.minZoom(window))
    setMaxZoomPreference(cameras.maxZoom)
    val home = cameras.building(window)
    val camera = memory.cameraFor(scene.buildingId)
        ?: scene.move?.let { cameras.after(it, window, home) }
        ?: home
    cameraPosition = camera.toPosition()
    setLatLngBoundsForCameraTarget(LatLngBounds.from(northEast.latitude, northEast.longitude, southWest.latitude, southWest.longitude))
}

/** What each source of the style shows, so an update hands MapLibre only what has changed. */
private class DrawnSources {
    private val data = HashMap<String, Any>()

    fun clear() = data.clear()

    fun show(scene: MapScene, style: Style) {
        val drawing = scene.drawing
        put(style, CampusMapStyle.AREAS, drawing.key, drawing.areas)
        put(style, CampusMapStyle.WALLS, drawing.key, drawing.walls)
        put(style, CampusMapStyle.THINGS, drawing.key, drawing.things)
        put(style, CampusMapStyle.LABELS, drawing.key, drawing.labels)
        put(style, CampusMapStyle.MATCHES, scene.matches, scene.matches)
        put(style, CampusMapStyle.ROUTE, scene.route, scene.route)
        put(style, CampusMapStyle.SELECTION, scene.selection, scene.selection)
    }

    private fun put(style: Style, source: String, key: String, geoJson: String) {
        if (data[source] == key) return
        data[source] = key
        style.getSourceAs<GeoJsonSource>(source)?.setGeoJson(geoJson)
    }
}

/** The marks from the module's assets at their pixel ratio (the bitmap's density says it), decoded once per process. */
private fun images(context: Context): Map<String, Bitmap> = images ?: CampusMapStyle.IMAGES.associateWith { name ->
    context.assets.open(mapImagePath(name)).use(BitmapFactory::decodeStream)
        .apply { density = DisplayMetrics.DENSITY_DEFAULT * CampusMapStyle.IMAGE_PIXEL_RATIO }
}.also { images = it }

@Volatile
private var images: Map<String, Bitmap>? = null

/** Degrees from upright in -180..180, or null when the plan looks upright. */
private fun turnOf(position: CameraPosition, upright: Double): Float? {
    val turn = ((position.bearing - upright + 540) % 360 - 180).toFloat()
    return turn.takeIf { abs(it) > UPRIGHT || position.tilt > UPRIGHT }
}

private fun CameraPosition.toMapCamera(): MapCamera? =
    target?.let { MapCamera(it.latitude, it.longitude, zoom, bearing, tilt) }

private fun MapCamera.toPosition(): CameraPosition =
    CameraPosition.Builder().target(LatLng(latitude, longitude)).zoom(zoom).bearing(bearing).tilt(pitch).build()

private const val GLYPHS = "asset://map_glyphs/{fontstack}/{range}.pbf"
private const val MOVE_MS = 350
private const val SETTLE_MS = 180
private const val COVER_MS = 160
private const val COVER_LIMIT_MS = 2_000L
private const val SETTLE_TURN = 6f
private const val SETTLE_PITCH = 4.0
private const val UPRIGHT = 0.5
private const val HALF = 0.5f
