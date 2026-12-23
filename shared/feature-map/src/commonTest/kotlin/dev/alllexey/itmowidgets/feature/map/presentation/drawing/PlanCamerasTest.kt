package dev.alllexey.itmowidgets.feature.map.presentation.drawing

import dev.alllexey.itmowidgets.feature.map.domain.catalog.MapPoint
import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanBox
import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanFrame
import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanPoint
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlanCamerasTest {
    private val frame = PlanFrame(MapPoint(30.3, 59.95), bearing = 160.0)
    private val scale = PlanScale(59.95)
    private val cameras = PlanCameras(frame, PlanBox(20.0, 10.0, 120.0, 60.0))
    private val window = MapWindow(400.0, 800.0, top = 120.0, bottom = 200.0, right = 60.0)

    /** Where a point in upright metres is on the screen, from the middle of the view. */
    private fun screen(point: PlanPoint, camera: MapCamera): PlanPoint {
        val target = frame.upright(frame.toPlan(MapPoint(camera.longitude, camera.latitude)))
        val s = scale.pointsPerMetre(camera.zoom)
        return (point - target).turned(-(camera.bearing - frame.bearing)).let { PlanPoint(it.x * s, it.y * s) }
    }

    private fun isUncovered(box: PlanBox, camera: MapCamera): Boolean {
        val corners = listOf(-1 to -1, 1 to 1).map { (x, y) -> screen(PlanPoint(box.x + x * box.width / 2, box.y + y * box.height / 2), camera) }
        return corners.all { abs(it.x - window.offsetX) <= window.freeWidth / 2 && abs(it.y - window.offsetY) <= window.freeHeight / 2 }
    }

    private fun move(kind: CameraMove.Kind, box: PlanBox) = CameraMove(1, kind, box)

    @Test
    fun theWholeBuildingFitsTheUncoveredPartUpright() {
        val camera = cameras.building(window)

        assertEquals(160.0, camera.bearing)
        assertTrue(isUncovered(PlanBox(20.0, 10.0, 120.0, 60.0), camera))
        val middle = screen(PlanPoint(20.0, 10.0), camera)
        assertEquals(window.offsetX, middle.x, 0.1)
        assertEquals(window.offsetY, middle.y, 0.1)
        assertTrue(cameras.minZoom(window) < camera.zoom && camera.zoom < cameras.maxZoom)
    }

    @Test
    fun aTapNeverChangesTheZoomAndMovesOnlyForACoveredRoom() {
        val close = cameras.building(window).copy(zoom = 19.0)
        val inSight = frame.upright(frame.toPlan(MapPoint(close.longitude, close.latitude)))

        assertNull(cameras.after(move(CameraMove.Kind.TAPPED, PlanBox(inSight.x, inSight.y, 4.0, 4.0)), window, close))

        // Under the panel at the bottom.
        val below = PlanBox(inSight.x, inSight.y + 380 / scale.pointsPerMetre(19.0), 4.0, 4.0)
        val moved = assertNotNull(cameras.after(move(CameraMove.Kind.TAPPED, below), window, close))
        assertEquals(close.zoom, moved.zoom)
        assertEquals(close.bearing, moved.bearing)
        assertTrue(isUncovered(below, moved))
    }

    @Test
    fun aTapOnATurnedPlanKeepsTheTurn() {
        val turned = cameras.building(window).copy(zoom = 19.0, bearing = 205.0)
        val box = PlanBox(20.0, 40.0, 4.0, 4.0)

        val moved = assertNotNull(cameras.after(move(CameraMove.Kind.TAPPED, box), window, turned))

        assertEquals(205.0, moved.bearing)
        assertTrue(isUncovered(box, moved))
    }

    @Test
    fun aRoomFoundFromAfarIsZoomedToAndAReadableOneIsOnlyRevealed() {
        val room = PlanBox(60.0, 30.0, 8.0, 6.0)
        val far = cameras.building(window)

        val found = assertNotNull(cameras.after(move(CameraMove.Kind.PLACE, room), window, far))
        assertTrue(found.zoom > far.zoom)
        assertTrue(isUncovered(room, found))
        // The same room again: the camera is where it should be.
        assertNull(cameras.after(move(CameraMove.Kind.PLACE, room), window, found))
    }

    @Test
    fun theCompassTurnsThePlanUprightInPlace() {
        val turned = MapCamera(59.95, 30.3, 18.0, 30.0, 40.0)

        assertEquals(turned.copy(bearing = 160.0, pitch = 0.0), cameras.upright(turned))
    }

    @Test
    fun theMiddleOfTheScreenMayGoALittlePastTheWalls() {
        val (southWest, northEast) = cameras.bounds
        val corner = frame.toMap(frame.fromUpright(PlanPoint(20.0 + 60.0, 10.0 + 30.0)))

        assertTrue(corner.longitude in southWest.longitude..northEast.longitude && corner.latitude in southWest.latitude..northEast.latitude)
    }

    @Test
    fun aPointOfThePlanSurvivesTheWayToTheMapAndBack() {
        val point = PlanPoint(123.4, -56.7)
        val back = frame.toPlan(frame.toMap(point))

        assertEquals(0.0, back.distanceTo(point), 1e-6)
        assertEquals(0.0, frame.fromUpright(frame.upright(point)).distanceTo(point), 1e-9)
    }
}
