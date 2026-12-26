package com.ricebaby.video.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class TabNavigationTest {
    private val detail = "detail?vid={vid}"

    @Test fun reselectingTheHighlightedTabDoesNotDismissDetail() {
        for (parent in listOf("home", "watchlist", "history")) {
            for (searching in listOf(false, true)) {
                assertEquals(parent, activeTab(detail, parent))
                assertEquals(TabAction.Stay, tabAction(detail, parent, parent, searching))
            }
        }
    }

    @Test fun explicitBrowseDoesNotResumeAnOldSearch() {
        for (route in listOf("home", "watchlist", "history")) {
            assertEquals(TabAction.Browse, tabAction(route, null, "home", searching = true))
        }
        assertEquals(TabAction.Browse, tabAction(detail, "watchlist", "home", searching = true))
    }

    @Test fun switchingTabsIsStillPossibleFromEveryDetail() {
        assertEquals(TabAction.Switch, tabAction(detail, "home", "watchlist", true))
        assertEquals(TabAction.Switch, tabAction(detail, "watchlist", "history", true))
        assertEquals(TabAction.Browse, tabAction(detail, "history", "home", false))
    }

    @Test fun inactiveNavigationAndCurrentRootsStayPut() {
        assertEquals(TabAction.Stay, tabAction(null, null, "home", false))
        assertEquals(TabAction.Stay, tabAction("video?vid={vid}", detail, "home", true))
        for (tab in listOf("home", "history", "watchlist")) {
            assertEquals(TabAction.Stay, tabAction(tab, "home", tab, false))
        }
    }
}
