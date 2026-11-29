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
        val s = NavState(MainTab.Logo, listOf(Route.LogoLibrary)).selectTab(MainTab.Settings)
        assertEquals(MainTab.Settings, s.tab); assertTrue(s.stack.isEmpty())
    }

    @Test fun pushSameTopIsNoop() = assertEquals(1, NavState().push(Route.Studio).push(Route.Studio).stack.size)

    @Test fun popOnEmptyIsNoop() = assertEquals(NavState(), NavState().pop())

    @Test fun popDuringTransitionLeavesOneTop() {
        val s = NavState(MainTab.Logo).push(Route.LogoLibrary).push(Route.LogoPreview("a")).pop().pop().pop()
        assertNull(s.top); assertEquals(MainTab.Logo, s.tab)
    }

    @Test fun plusTargets() {
        assertEquals(Route.LogoLibrary, plusTargetFor(MainTab.Logo))
        assertEquals(Route.AnimLibrary, plusTargetFor(MainTab.Animation))
        assertNull(plusTargetFor(MainTab.Home)); assertNull(plusTargetFor(MainTab.Settings))
    }

    @Test fun saverRoundTrip() {
        val original = NavState(
            MainTab.Animation,
            listOf(Route.AnimLibrary, Route.AnimPreview("x"), Route.Compare("c:1"), Route.Studio, Route.BackupRestore, Route.Credits)
        )
        val scope = object : SaverScope { override fun canBeSaved(value: Any) = true }
        val saved = with(NavStateSaver) { scope.save(original) }
        assertNotNull(saved)
        assertEquals(original, NavStateSaver.restore(saved!!))
    }
}
