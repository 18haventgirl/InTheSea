package com.ricebaby.video.ui.components

import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.ricebaby.video.ui.home.featureSpan
import com.ricebaby.video.ui.theme.AppTypography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PosterGridTest {
    private fun columns(width: Int, scale: Float = 1f, density: Float = 2f): Int =
        with(Density(density, scale)) { posterColumns(width.dp.roundToPx()) }

    @Test
    fun posterCountUsesTheAvailableWindowNotTheDevice() {
        assertEquals(1, columns(120))
        assertEquals(2, columns(280))
        assertEquals(3, columns(320))
        assertEquals(3, columns(360))
        assertEquals(3, columns(412))
        assertEquals(4, columns(452))
        assertEquals(6, columns(686, density = 1.75f))
        assertEquals(10, columns(1086, density = 1.75f))
    }

    @Test
    fun fractionalDensityDoesNotLoseAColumnAtThePhoneBoundary() {
        for (density in listOf(1f, 1.5f, 1.75f, 2f, 2.625f, 2.75f, 3.5f)) {
            assertEquals(3, columns(320, density = density))
        }
    }

    @Test
    fun textScalingGivesTitlesMoreRoom() {
        assertEquals(3, columns(360, 1.1f))
        assertEquals(2, columns(360, 1.3f))
        assertEquals(2, columns(320, 2f))
        assertEquals(4, columns(686, 2f, 1.75f))
        assertEquals(3, columns(360, .85f))
    }

    @Test
    fun posterAndFeatureTitlesUseTheFirstLineBeforeWrapping() {
        // 均衡断行会把窄卡片中本可留在首行的片名提前挪到下一行。
        assertEquals(LineBreak.Simple, AppTypography.titleSmall.lineBreak)
        assertEquals(LineBreak.Simple, AppTypography.titleLarge.lineBreak)
    }

    @Test
    fun featuredItemFitsTheFirstRowAtAllWidths() {
        for (width in 200..1120 step 10) {
            val count = columns(width, density = 2.625f)
            val span = featureSpan(count)
            assertTrue(span in 1..count)
            if (count <= 3) assertEquals(count, span)
            else assertTrue(count - span >= 2)
        }
    }
}
