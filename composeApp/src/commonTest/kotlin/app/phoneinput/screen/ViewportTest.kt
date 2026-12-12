package app.phoneinput.screen

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ViewportTest {
    private val v = Viewport().resized(2100f, 1080f, 1920f, 1080f)

    @Test
    fun fitsAndMapsTheWholePicture() {
        assertEquals(1f, v.scale)
        assertEquals(960f, v.toVideoX(1050f))
        assertEquals(0f, v.toVideoX(10f)) // black bar left of the picture
        assertEquals(1919f, v.toVideoX(2100f))
        assertEquals(90f, v.toBoxX(0f))
    }

    @Test
    fun zoomKeepsThePointUnderTheFingers() {
        val x = 1500f
        val y = 400f
        val before = v.toVideoX(x) to v.toVideoY(y)
        val z = v.zoomBy(3f, x, y)
        assertEquals(before.first, z.toVideoX(x), 0.5f)
        assertEquals(before.second, z.toVideoY(y), 0.5f)
        assertEquals(x, z.toBoxX(before.first), 0.5f)
    }

    @Test
    fun neverShowsPastTheEdgesOrTheLimits() {
        val corner = v.zoomBy(100f, 90f, 0f)
        assertEquals(Viewport.MAX_ZOOM, corner.zoom)
        val far = corner.panBy(99_999f, 99_999f)
        assertEquals(far.visibleW / 2, far.centerX, 0.01f)
        assertEquals(0f, far.toVideoY(0f), 0.01f)
        assertEquals(1f, far.zoomBy(0.0001f).zoom)
        assertEquals(960f, far.reset().centerX)
    }

    @Test
    fun zoomsToASelectedArea() {
        // The top right corner of the screen, dragged from bottom right to top left.
        val z = v.zoomTo(2010f, 270f, 1530f, 0f)
        assertEquals(4f, z.zoom, 0.05f)
        assertEquals(1680f, z.centerX, 30f)
        assertTrue(z.toVideoX(z.boxW) > 1900f)
        assertTrue(z.toVideoY(0f) < 1f)
    }

    @Test
    fun followsThePointerOnlyNearTheEdges() {
        val z = v.zoomBy(4f)
        assertEquals(z, z.following(960f, 540f))
        val f = z.following(1800f, 540f)
        assertTrue(f.toBoxX(1800f) in 0f..f.boxW)
        assertTrue(f.centerX > z.centerX)
        assertEquals(1f, v.following(0f, 0f).zoom)
        assertEquals(v, v.following(0f, 0f))
    }
}
