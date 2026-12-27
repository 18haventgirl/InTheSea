package com.ricebaby.video.ui

import androidx.activity.BackEventCompat
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationMotionTest {
    private val detail = "detail?vid={vid}"
    private val player = "video?vid={vid}&ep={ep}"
    private val lists = listOf("home", "watchlist", "history")

    @Test fun detailAndEachListSlideInOppositeDirectionsOnOpenAndReturn() {
        for (list in lists) {
            assertEquals(NavigationMotion.FromRight, navigationMotion(list, detail))
            assertEquals(NavigationMotion.FromLeft, navigationMotion(detail, list, back = true))
        }
    }

    @Test fun predictiveBackRevealsTheListFromTheTouchedEdge() {
        for (list in lists) {
            assertEquals(NavigationMotion.FromLeft, navigationMotion(detail, list, true, BackEventCompat.EDGE_LEFT))
            assertEquals(NavigationMotion.FromRight, navigationMotion(detail, list, true, BackEventCompat.EDGE_RIGHT))
        }
    }

    @Test fun playerSurfaceAlwaysSwitchesWithoutAnAnimatedDetailUnderneath() {
        assertEquals(EnterTransition.None, navigationMotion(detail, player).enter)
        assertEquals(ExitTransition.None, navigationMotion(detail, player).exit)
        for (edge in listOf(null, BackEventCompat.EDGE_LEFT, BackEventCompat.EDGE_RIGHT)) {
            assertEquals(NavigationMotion.Instant, navigationMotion(player, detail, back = true, edge = edge))
        }
    }

    @Test fun tabNavigationKeepsItsOwnTransitions() {
        assertEquals(NavigationMotion.Tab, navigationMotion("home", "history"))
        assertEquals(NavigationMotion.TabBack, navigationMotion("history", "home", back = true))
        assertEquals(NavigationMotion.TabGesture, navigationMotion("history", "home", true, BackEventCompat.EDGE_LEFT))
        assertEquals(NavigationMotion.FromRight, navigationMotion("history", "home", true, BackEventCompat.EDGE_RIGHT))
    }

    @Test fun searchAndTabSwitchesDoNotDrawTwoTransparentPagesTogether() {
        for (motion in listOf(NavigationMotion.Search, NavigationMotion.SearchBack, NavigationMotion.Tab, NavigationMotion.TabBack)) {
            assertEquals(fadeOut(snap()), motion.exit)
            assertEquals(motion.enter, motion.enter + fadeIn(snap()))
        }
    }
}
