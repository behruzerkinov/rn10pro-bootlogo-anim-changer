package dev.sweetlogostudio.app.ui.editor

import dev.sweetlogostudio.app.ui.nav.NavState
import dev.sweetlogostudio.app.ui.nav.NavStateSaver
import dev.sweetlogostudio.app.ui.nav.Route
import dev.sweetlogostudio.app.ui.nav.isModalEditor
import dev.sweetlogostudio.app.ui.nav.push
import androidx.compose.runtime.saveable.SaverScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditHistoryTest {
    @Test fun pushUndoRedo() {
        val h = EditHistory(0).push(1).push(2)
        assertEquals(1, h.undo().present)
        assertEquals(0, h.undo().undo().present)
        assertEquals(2, h.undo().undo().redo().redo().present)
        assertFalse(h.canRedo)
    }

    @Test fun pushClearsRedoAndIgnoresNoChange() {
        val h = EditHistory(0).push(1).undo()
        assertTrue(h.push(0).canRedo)
        assertFalse(h.push(5).canRedo)
    }

    @Test fun aGestureIsOneStep() {
        val h = EditHistory(0).begin().amend(1).amend(2).amend(3).commit()
        assertEquals(listOf(0), h.past)
        assertEquals(0, h.undo().present)
    }

    @Test fun unchangedGestureRecordsNothingAndKeepsRedo() {
        val h = EditHistory(0).push(1).undo().begin().amend(4).amend(0).commit()
        assertTrue(h.past.isEmpty())
        assertTrue(h.canRedo)
    }

    @Test fun amendOutsideAGestureIsIgnored() = assertEquals(0, EditHistory(0).amend(7).present)

    @Test fun undoDuringAGestureUndoesTheGesture() {
        val h = EditHistory(0).push(1).begin().amend(2).undo()
        assertEquals(1, h.present)
        assertEquals(2, h.redo().present)
    }

    @Test fun cancelRestoresTheStart() = assertEquals(0, EditHistory(0).begin().amend(9).cancel().present)

    @Test fun depthIsBounded() {
        var h = EditHistory(0)
        repeat(HISTORY_LIMIT + 20) { h = h.push(it + 1) }
        assertEquals(HISTORY_LIMIT, h.past.size)
    }

    @Test fun documentDirtiness() {
        assertTrue(EditDoc().isUntouched)
        assertTrue(EditDoc(crop = CropState(aspect = CropAspect.Square)).isUntouched)
        assertFalse(EditDoc(crop = CropState(flip = true)).isUntouched)
        assertFalse(EditDoc(adjust = Adjustments().with(Adjustment.Tint, 0.2f)).isUntouched)
        assertTrue(EditDoc(adjust = Adjustments().with(Adjustment.Tint, 0.2f).with(Adjustment.Tint, 0f)).isUntouched)
        assertFalse(EditDoc(filter = FilterPreset.Noir).isUntouched)
        assertTrue(EditDoc(filter = FilterPreset.Noir, filterIntensity = 0f).isUntouched)
    }

    @Test fun itemIdsStayUnique() {
        val item = MarkItem(4, 0f, 0f, 1f, 0f, ItemContent.Emoji("x"))
        assertEquals(5L, EditDoc(items = listOf(item)).nextItemId())
        assertEquals(1L, EditDoc().nextItemId())
    }

    @Test fun editedNameIsMarkedOnceAndFits() {
        assertEquals("Moon (edited)", editedLogoName("Moon"))
        assertEquals("Moon (edited)", editedLogoName("Moon (edited)"))
        val long = editedLogoName("a".repeat(60))
        assertEquals(40, long.length)
        assertTrue(long.endsWith(" (edited)"))
    }

    @Test fun stickerInputNeverSplitsASurrogatePair() {
        assertEquals("", cleanSticker("   "))
        val cut = cleanSticker("a" + "😀".repeat(30))
        assertEquals(31, cut.length)
        assertFalse(Character.isHighSurrogate(cut.last()))
    }

    @Test fun editRouteSurvivesSaveAndRestore() {
        val original = NavState().push(Route.Edit("image_20260101:ab"))
        val scope = object : SaverScope { override fun canBeSaved(value: Any) = true }
        val saved = with(NavStateSaver) { scope.save(original) }
        assertEquals(original, NavStateSaver.restore(saved!!))
        assertTrue(Route.Edit("a").isModalEditor)
        assertFalse(Route.Studio.isModalEditor)
    }
}
