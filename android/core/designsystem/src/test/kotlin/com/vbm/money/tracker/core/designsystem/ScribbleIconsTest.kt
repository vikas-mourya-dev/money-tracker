package com.vbm.money.tracker.core.designsystem

import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons
import com.vbm.money.tracker.core.designsystem.icon.scribbleGlyph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ScribbleIconsTest {
    @Test
    fun sameNameDrawsTheSameEveryTime() {
        val a = scribbleGlyph("home-test") { line(3f, 11f, 12f, 3.5f, 21f, 11f) }
        val b = scribbleGlyph("home-test") { line(3f, 11f, 12f, 3.5f, 21f, 11f) }
        assertEquals(a.strokes, b.strokes)
    }

    @Test
    fun everyIconStaysInsideItsGrid() {
        ScribbleIcons.all.forEach { glyph ->
            assertTrue("${glyph.name} has no strokes", glyph.strokes.isNotEmpty())
            glyph.strokes.flatten().forEach { p ->
                assertTrue("${glyph.name} leaves the grid at $p", p.x in 0.5f..23.5f && p.y in 0.5f..23.5f)
            }
        }
    }

    @Test
    fun iconNamesAreUnique() {
        val names = ScribbleIcons.all.map { it.name }
        assertEquals(names.size, names.toSet().size)
    }

    @Test
    fun backendCategoryKeysMapToIcons() {
        assertSame(ScribbleIcons.Food, ScribbleIcons.forKey("utensils"))
        assertSame(ScribbleIcons.Bank, ScribbleIcons.forKey("landmark"))
        assertSame(ScribbleIcons.More, ScribbleIcons.forKey("unknown-key"))
        assertSame(ScribbleIcons.More, ScribbleIcons.forKey(null))
    }
}
