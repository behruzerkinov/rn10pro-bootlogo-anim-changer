package dev.sweetlogostudio.app.ui.component.kit

import org.junit.Assert.assertEquals
import org.junit.Test

class PopupBlurMathTest {
    private fun coverage(contentTop: Float) =
        sheetCoverage(hostHeight = 2000f, contentTop = contentTop, contentHeight = 940f, handleHeight = 60f)

    private fun top(vararg progresses: Float, from: Int = 0) =
        topPopupProgress(progresses.size, from) { progresses[it] }

    @Test fun restingSheetIsFullyCovered() = assertEquals(1f, coverage(1060f), 0f)

    @Test fun halfSlidSheetIsHalfCovered() = assertEquals(0.5f, coverage(1560f), 1e-4f)

    @Test fun sheetBelowTheScreenIsNotCovered() {
        assertEquals(0f, coverage(2060f), 0f)
        assertEquals(0f, coverage(4000f), 0f)
    }

    @Test fun overscrollAndKeyboardLiftStayAtOne() = assertEquals(1f, coverage(600f), 0f)

    @Test fun unmeasuredSheetIsNotCovered() {
        assertEquals(0f, sheetCoverage(0f, 0f, 940f, 60f), 0f)
        assertEquals(0f, sheetCoverage(2000f, 0f, 0f, 60f), 0f)
        assertEquals(0f, coverage(Float.NaN), 0f)
    }

    @Test fun popupsAreKeptInZOrderWhateverOrderTheyOpen() {
        val open = mutableListOf<Long>()
        for (z in longArrayOf(5L, 2L, 9L, 3L)) open.add(zOrderInsertIndex(open.size, z) { open[it] }, z)
        assertEquals(listOf(2L, 3L, 5L, 9L), open)
    }

    @Test fun noPopupMeansNoProgress() = assertEquals(0f, top(), 0f)

    @Test fun stackedPopupsUseTheMostVisibleAndNeverAdd() {
        assertEquals(1f, top(1f, 0.6f), 0f)
        assertEquals(0.7f, top(0.4f, 0.7f), 0f)
    }

    @Test fun closingTheTopPopupKeepsTheOneBelow() = assertEquals(1f, top(1f, 0f), 0f)

    @Test fun onlyPopupsOnTopBlurASheet() {
        assertEquals(0.3f, top(1f, 0.3f, from = 1), 0f)
        assertEquals(0f, top(1f, 0.3f, from = 2), 0f)
    }

    @Test fun radiusFollowsProgress() {
        assertEquals(25f, popupBlurRadius(0.5f, 50f), 0f)
        assertEquals(50f, popupBlurRadius(1f, 50f), 0f)
    }

    @Test fun invisibleRadiusMeansNoEffect() {
        assertEquals(0f, popupBlurRadius(0f, 50f), 0f)
        assertEquals(0f, popupBlurRadius(0.005f, 50f), 0f)
    }

    @Test fun springOvershootIsClamped() {
        assertEquals(50f, popupBlurRadius(1.02f, 50f), 0f)
        assertEquals(0f, popupBlurRadius(-0.02f, 50f), 0f)
    }
}
