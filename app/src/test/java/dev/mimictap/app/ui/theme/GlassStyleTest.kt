package dev.mimictap.app.ui.theme

import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Test

class GlassStyleTest {

    @Test
    fun `supportedOn falls back to richest available style`() {
        assertEquals(GlassStyle.SOLID, GlassStyle.LIQUID.supportedOn(Build.VERSION_CODES.S))
        assertEquals(GlassStyle.FROSTED, GlassStyle.LIQUID.supportedOn(Build.VERSION_CODES.S_V2))
        assertEquals(GlassStyle.LIQUID, GlassStyle.LIQUID.supportedOn(Build.VERSION_CODES.TIRAMISU))
        assertEquals(GlassStyle.FROSTED, GlassStyle.FROSTED.supportedOn(Build.VERSION_CODES.TIRAMISU))
        assertEquals(GlassStyle.SOLID, GlassStyle.SOLID.supportedOn(Build.VERSION_CODES.TIRAMISU))
    }

    @Test
    fun `availableOn lists only supported styles`() {
        assertEquals(listOf(GlassStyle.SOLID), GlassStyle.availableOn(Build.VERSION_CODES.S))
        assertEquals(
            listOf(GlassStyle.SOLID, GlassStyle.FROSTED),
            GlassStyle.availableOn(Build.VERSION_CODES.S_V2),
        )
        assertEquals(
            listOf(GlassStyle.SOLID, GlassStyle.FROSTED, GlassStyle.LIQUID),
            GlassStyle.availableOn(Build.VERSION_CODES.TIRAMISU),
        )
    }

    @Test
    fun `toGlassBlur snaps to steps and clamps range`() {
        assertEquals(0, (-10f).toGlassBlur())
        assertEquals(0, 2.4f.toGlassBlur())
        assertEquals(5, 2.5f.toGlassBlur())
        assertEquals(35, 37f.toGlassBlur())
        assertEquals(40, 38f.toGlassBlur())
        assertEquals(100, 120f.toGlassBlur())
    }
}
