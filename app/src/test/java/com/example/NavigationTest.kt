package com.example

import com.example.agent.nav.*
import org.junit.Assert.*
import org.junit.Test

class NavigationTest {
    private fun el(id: Int, label: String) = UiElement(id, label, true)

    @Test fun masksAddressesAndDropsContent() {
        val out = UiSanitizer.sanitize(
            listOf(el(1, "Name a@gmail.com"), el(2, "b@gmail.com"), el(3, "Funny cat video"), el(4, "Settings")),
            "a@gmail.com")
        assertEquals(listOf("[TARGET_ACCOUNT]", "[OTHER_ACCOUNT]", "Settings"), out.map { it.label })
    }

    @Test fun rejectsUnknownAndDangerousTaps() {
        val screen = listOf(el(1, "Sign out of account"))
        assertEquals(NavAction.GiveUp, NavigationGuard().approve(NavAction.Tap(9), screen))
        assertEquals(NavAction.GiveUp, NavigationGuard().approve(NavAction.Tap(1), screen))
    }

    @Test fun limitsSteps() {
        val guard = NavigationGuard(1)
        assertEquals(NavAction.Scroll, guard.approve(NavAction.Scroll, emptyList()))
        assertEquals(NavAction.GiveUp, guard.approve(NavAction.Scroll, emptyList()))
    }
}
