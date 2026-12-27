package com.ricebaby.video.ui.home

import androidx.compose.ui.unit.dp
import com.ricebaby.video.ui.theme.Dimens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeHeaderLayoutTest {
    @Test fun actionsStayCompactOnPhonesAndTablets() {
        for (width in listOf(320, 360, 412, 600, 720, 1120)) {
            val header = HomeHeaderLayout(width.dp, 14.dp)
            assertEquals(152.dp, header.controlsWidth)
            assertEquals(36.dp, header.surfaceSize)
            assertFalse(header.stacked)
        }
    }

    @Test fun fullControlsNeverExceedDockAndLeaveThreeTouchTargets() {
        for (width in 240..1120 step 4) {
            val dock = minOf(width.dp - Dimens.lg * 2, Dimens.dockMax)
            for (label in listOf(12, 14, 18, 22, 24, 28)) {
                val header = HomeHeaderLayout(width.dp, label.dp)
                assertTrue(header.controlsWidth <= dock)
                assertTrue(header.controlsWidth >= Dimens.touch * 3 + Dimens.xs)
                assertTrue(header.surfaceSize <= Dimens.touch)
                if (!header.stacked) {
                    val free = width.dp - Dimens.screen - Dimens.md - header.controlsWidth - Dimens.md
                    assertTrue(free >= 96.dp)
                }
            }
        }
    }

    @Test fun accessibilityTextIsGivenRoomBeforeTheWordmarkCanBeClipped() {
        assertTrue(HomeHeaderLayout(320.dp, 28.dp).stacked)
        assertTrue(HomeHeaderLayout(270.dp, 14.dp).stacked)
        assertFalse(HomeHeaderLayout(360.dp, 28.dp).stacked)
    }
}
