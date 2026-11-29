package dev.sweetlogostudio.app.ui.nav

import org.junit.Assert.assertEquals
import org.junit.Test

class StackHostLogicTest {
    @Test fun librariesAtBottomMorph() {
        assertEquals(StackTransition.PlusMorph, transitionFor(listOf(Route.LogoLibrary), 0))
        assertEquals(StackTransition.PlusMorph, transitionFor(listOf(Route.AnimLibrary, Route.AnimPreview("a")), 0))
    }

    @Test fun deeperAndOtherPagesSlide() {
        assertEquals(StackTransition.Slide, transitionFor(listOf(Route.LogoLibrary, Route.LogoPreview("a")), 1))
        assertEquals(StackTransition.Slide, transitionFor(listOf(Route.Studio), 0))
        assertEquals(StackTransition.Slide, transitionFor(listOf(Route.Studio, Route.LogoLibrary), 1))
        assertEquals(StackTransition.Slide, transitionFor(emptyList(), -1))
    }

    @Test fun classifiesChanges() {
        val a = listOf<Route>(Route.LogoLibrary)
        val ab = a + Route.LogoPreview("x")
        assertEquals(StackChange.Same, classifyStackChange(ab, ab))
        assertEquals(StackChange.Push, classifyStackChange(a, ab))
        assertEquals(StackChange.Push, classifyStackChange(emptyList(), a))
        assertEquals(StackChange.Pop, classifyStackChange(ab, a))
        assertEquals(StackChange.Pop, classifyStackChange(ab, emptyList()))
        assertEquals(StackChange.Replace, classifyStackChange(ab, a + Route.LogoPreview("y")))
        assertEquals(StackChange.Replace, classifyStackChange(emptyList(), ab))
    }

    @Test fun slideGestureFollowsFinger() {
        assertEquals(0.4f, gestureDismissProgress(0f, 0.4f, StackTransition.Slide), 1e-6f)
        assertEquals(1f, gestureDismissProgress(0.5f, 0.9f, StackTransition.Slide), 1e-6f)
        assertEquals(0.2f, gestureDismissProgress(0.2f, -0.3f, StackTransition.Slide), 1e-6f)
    }

    @Test fun morphGestureMapsToReverseT() {
        // t = 1 - progress * k on a settled page
        val p = gestureDismissProgress(0f, 0.5f, StackTransition.PlusMorph)
        assertEquals(1f - 0.5f * MORPH_GESTURE_K, 1f - p, 1e-6f)
        assertEquals(MORPH_GESTURE_K, gestureDismissProgress(0f, 1f, StackTransition.PlusMorph), 1e-6f)
        // Starting mid-expand continues from where the morph was, no jump.
        assertEquals(0.3f, gestureDismissProgress(0.3f, 0f, StackTransition.PlusMorph), 1e-6f)
    }

    @Test fun barOffsetFollowsTabExit() {
        assertEquals(0f, plusBarOffsetFraction(0f), 1e-6f)
        assertEquals(1f, plusBarOffsetFraction(160f / 350f), 1e-4f)
        assertEquals(1f, plusBarOffsetFraction(1f), 1e-6f)
        assertEquals(1f, plusTabAlpha(0f), 1e-6f)
        assertEquals(0f, plusTabAlpha(0.5f), 1e-6f)
    }

    @Test fun inputBlockedWhileAnimatingOrLagging() {
        val a = listOf<Route>(Route.LogoLibrary)
        val ab = a + Route.LogoPreview("x")
        assertEquals(false, stackInputBlocked(false, ab, ab))
        assertEquals(true, stackInputBlocked(true, ab, ab))
        assertEquals(true, stackInputBlocked(false, ab, a))
        assertEquals(true, stackInputBlocked(false, a, ab))
        assertEquals(false, stackInputBlocked(false, emptyList(), emptyList()))
    }
}
