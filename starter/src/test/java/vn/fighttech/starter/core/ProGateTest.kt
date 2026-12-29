package vn.fighttech.starter.core

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.fighttech.starter.core.ProGate.Access

class ProGateTest {
    private val items = listOf("a" to false, "b" to false, "p" to true, "q" to true)

    @Test fun freeItemsAreOpenToEveryone() {
        assertEquals(Access.OPEN, ProGate.access(itemIsPro = false, itemId = "a", isPro = false, unlocked = emptySet()))
    }

    @Test fun proItemsAreLockedForFreeUsers() {
        assertEquals(Access.LOCKED, ProGate.access(itemIsPro = true, itemId = "p", isPro = false, unlocked = emptySet()))
    }

    @Test fun proOpensEverything() {
        assertEquals(Access.OPEN, ProGate.access(itemIsPro = true, itemId = "p", isPro = true, unlocked = emptySet()))
    }

    @Test fun aRewardedUnlockOpensOnlyThatItem() {
        assertEquals(Access.OPEN, ProGate.access(itemIsPro = true, itemId = "p", isPro = false, unlocked = setOf("p")))
        assertEquals(Access.LOCKED, ProGate.access(itemIsPro = true, itemId = "q", isPro = false, unlocked = setOf("p")))
    }

    @Test fun historyIsLongerWithPro() {
        assertEquals(AppConfig.HISTORY_FREE, ProGate.historyDays(isPro = false))
        assertEquals(AppConfig.HISTORY_PRO, ProGate.historyDays(isPro = true))
    }

    @Test fun selectionIsKeptWhileItIsAllowed() {
        assertEquals("b", ProGate.usable("b", items, isPro = false, unlocked = emptySet()))
        assertEquals("p", ProGate.usable("p", items, isPro = true, unlocked = emptySet()))
        assertEquals("p", ProGate.usable("p", items, isPro = false, unlocked = setOf("p")))
    }

    @Test fun selectionFallsBackToTheFirstFreeItemWhenProEnds() {
        assertEquals("a", ProGate.usable("p", items, isPro = false, unlocked = emptySet()))
        assertEquals("a", ProGate.usable("q", items, isPro = false, unlocked = setOf("p")))
    }

    @Test fun anUnknownSelectionFallsBackToo() {
        assertEquals("a", ProGate.usable("gone", items, isPro = true, unlocked = emptySet()))
    }
}
