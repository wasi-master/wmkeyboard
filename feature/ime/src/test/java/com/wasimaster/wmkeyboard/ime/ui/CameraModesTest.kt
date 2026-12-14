package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.ime.PanelMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The camera's scanner modes (#1156). */
class CameraModesTest {

    private val everyBuild: (ToolbarTool) -> Boolean = { true }

    @Test
    fun `every mode whose tool is on is offered, in rail order`() {
        val enabled = listOf(ToolbarTool.DOC_SCAN, ToolbarTool.OCR, ToolbarTool.CAMERA, ToolbarTool.QR_SCAN)
        assertEquals(
            CameraMode.entries.toList(),
            CameraMode.available(enabled, CameraMode.PHOTO, everyBuild),
        )
    }

    @Test
    fun `a tool turned off leaves the rail, but the mode on screen stays`() {
        val enabled = listOf(ToolbarTool.QR_SCAN)
        assertEquals(
            listOf(CameraMode.PHOTO, CameraMode.QR),
            CameraMode.available(enabled, CameraMode.PHOTO, everyBuild),
        )
        assertEquals(listOf(CameraMode.TEXT), CameraMode.available(emptyList(), CameraMode.TEXT, everyBuild))
    }

    @Test
    fun `a tool this build lacks is never offered`() {
        val enabled = CameraMode.entries.map { it.tool }
        assertEquals(
            listOf(CameraMode.PHOTO, CameraMode.QR, CameraMode.DOCUMENT),
            CameraMode.available(enabled, CameraMode.PHOTO) { it != ToolbarTool.OCR },
        )
    }

    @Test
    fun `each mode opens its tool's panel, and the document scanner has none`() {
        assertEquals(PanelMode.CAMERA, CameraMode.PHOTO.panel)
        assertEquals(PanelMode.QR_SCAN, CameraMode.QR.panel)
        assertEquals(PanelMode.OCR, CameraMode.TEXT.panel)
        assertNull(CameraMode.DOCUMENT.panel)
    }

    @Test
    fun `the rail stands up only where it clears the shutter row`() {
        // #1457's phone: its camera is about 219 dp tall, and four modes
        // standing up with the space kept around them need 271.
        assertEquals(CameraRailPlace(upright = false, bottom = 68.dp), cameraRailPlace(219.dp, 4, 68.dp))
        assertEquals(CameraRailPlace(upright = false, bottom = 68.dp), cameraRailPlace(270.dp, 4, 68.dp))
        assertEquals(CameraRailPlace(upright = true, bottom = 68.dp), cameraRailPlace(271.dp, 4, 68.dp))
        // Two are short enough to stand there.
        assertEquals(CameraRailPlace(upright = true, bottom = 68.dp), cameraRailPlace(219.dp, 2, 68.dp))
    }

    @Test
    fun `a scanner taller than the photo camera has its rail the same way`() {
        // The scanners reach up over the toolbar's row: 271 dp on the phone
        // whose photo camera has 219.
        assertEquals(
            CameraRailPlace(upright = false, bottom = 68.dp),
            cameraRailPlace(271.dp, 4, 68.dp, shortest = 219.dp),
        )
        assertEquals(
            CameraRailPlace(upright = true, bottom = 68.dp),
            cameraRailPlace(330.dp, 4, 68.dp, shortest = 280.dp),
        )
    }

    @Test
    fun `the rail clears the stamp's line and stays on a very short panel`() {
        assertEquals(CameraRailPlace(upright = false, bottom = 109.dp), cameraRailPlace(300.dp, 4, 109.dp))
        // Lying down it is 40 dp tall.
        assertEquals(CameraRailPlace(upright = false, bottom = 80.dp), cameraRailPlace(120.dp, 4, 109.dp))
        assertEquals(CameraRailPlace(upright = false, bottom = 0.dp), cameraRailPlace(30.dp, 4, 68.dp))
    }
}
