package dev.sweetlogostudio.app.ui.nav

import androidx.compose.runtime.saveable.SaverScope
import dev.sweetlogostudio.app.data.model.MainTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavStateTest {
    @Test fun selectTabClearsStack() {
        val s = NavState(MainTab.Logo, listOf(Route.Studio)).selectTab(MainTab.Settings)
        assertEquals(MainTab.Settings, s.tab); assertTrue(s.stack.isEmpty())
    }

    @Test fun pushSameTopIsNoop() = assertEquals(1, NavState().push(Route.Studio).push(Route.Studio).stack.size)

    @Test fun popOnEmptyIsNoop() = assertEquals(NavState(), NavState().pop())

    @Test fun popDuringTransitionLeavesOneTop() {
        val s = NavState(MainTab.Logo).push(Route.Studio).push(Route.Compare("a")).pop().pop().pop()
        assertNull(s.top); assertEquals(MainTab.Logo, s.tab)
    }

    @Test fun saverRoundTrip() {
        val original = NavState(
            MainTab.Animation,
            listOf(Route.Compare("c:1"), Route.Studio, Route.BackupRestore, Route.Credits)
        )
        val scope = object : SaverScope { override fun canBeSaved(value: Any) = true }
        val saved = with(NavStateSaver) { scope.save(original) }
        assertNotNull(saved)
        assertEquals(original, NavStateSaver.restore(saved!!))
    }
}
