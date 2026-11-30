package dev.sweetlogostudio.app.ui.nav

import org.junit.Assert.assertEquals
import org.junit.Test

class StackHostLogicTest {
    @Test fun classifiesChanges() {
        val a = listOf<Route>(Route.Studio)
        val ab = a + Route.Compare("x")
        assertEquals(StackChange.Same, classifyStackChange(ab, ab))
        assertEquals(StackChange.Push, classifyStackChange(a, ab))
        assertEquals(StackChange.Push, classifyStackChange(emptyList(), a))
        assertEquals(StackChange.Pop, classifyStackChange(ab, a))
        assertEquals(StackChange.Pop, classifyStackChange(ab, emptyList()))
        assertEquals(StackChange.Replace, classifyStackChange(ab, a + Route.Compare("y")))
        assertEquals(StackChange.Replace, classifyStackChange(emptyList(), ab))
    }

    @Test fun slideGestureFollowsFinger() {
        assertEquals(0.4f, gestureDismissProgress(0f, 0.4f), 1e-6f)
        assertEquals(1f, gestureDismissProgress(0.5f, 0.9f), 1e-6f)
        assertEquals(0.2f, gestureDismissProgress(0.2f, -0.3f), 1e-6f)
    }

    @Test fun inputBlockedWhileAnimatingOrLagging() {
        val a = listOf<Route>(Route.Studio)
        val ab = a + Route.Compare("x")
        assertEquals(false, stackInputBlocked(false, ab, ab))
        assertEquals(true, stackInputBlocked(true, ab, ab))
        assertEquals(true, stackInputBlocked(false, ab, a))
        assertEquals(true, stackInputBlocked(false, a, ab))
        assertEquals(false, stackInputBlocked(false, emptyList(), emptyList()))
    }
}
