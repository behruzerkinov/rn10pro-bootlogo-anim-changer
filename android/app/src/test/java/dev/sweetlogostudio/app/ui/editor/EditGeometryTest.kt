package dev.sweetlogostudio.app.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val W = 1080f
private const val H = 2400f

private fun geometry(crop: CropState = CropState(), srcW: Float = W, srcH: Float = H) =
    EditGeometry(srcW, srcH, crop, W, H)

private fun assertPt(expected: Pt, actual: Pt, tolerance: Float = 0.01f) {
    assertEquals("x", expected.x, actual.x, tolerance)
    assertEquals("y", expected.y, actual.y, tolerance)
}

private fun assertRect(expected: RectN, actual: RectN, tolerance: Float = 0.001f) {
    assertEquals("left", expected.left, actual.left, tolerance)
    assertEquals("top", expected.top, actual.top, tolerance)
    assertEquals("right", expected.right, actual.right, tolerance)
    assertEquals("bottom", expected.bottom, actual.bottom, tolerance)
}

class EditGeometryTest {
    @Test fun untouchedPictureMapsPixelForPixel() {
        val g = geometry()
        assertPt(Pt(0f, 0f), g.toOutput(Pt(0f, 0f)))
        assertPt(Pt(W, H), g.toOutput(Pt(1f, 1f)))
        assertRect(RectN(0f, 0f, W, H), g.imageRect, 0.01f)
        assertEquals(1f, g.zoom, 0f)
        assertEquals(1f, g.outScale, 1e-5f)
    }

    @Test fun smallerSourceStillFillsTheLogoFrame() {
        val g = geometry(srcW = 270f, srcH = 600f)
        assertPt(Pt(W, H), g.toOutput(Pt(1f, 1f)))
    }

    @Test fun outputAndNormalisedAreInverse() {
        val crop = CropState(flip = true, quarterTurns = 3, straighten = 12f, rect = RectN(0.1f, 0.2f, 0.8f, 0.7f))
        val g = geometry(crop)
        val p = Pt(0.31f, 0.77f)
        assertPt(p, g.toNormalised(g.toOutput(p)), 1e-4f)
    }

    @Test fun squareCropGetsBlackBarsAboveAndBelow() {
        val rect = largestCrop(RectN.Full, 1f, W, H)
        val g = geometry(CropState(rect = rect))
        assertRect(RectN(0f, (H - W) / 2f, W, (H + W) / 2f), g.imageRect, 0.01f)
    }

    @Test fun quarterTurnFitsLandscapeInsidePortraitOutput() {
        val g = geometry(CropState().rotatedLeft())
        assertEquals(H, g.orientedW, 0f)
        assertEquals(W, g.imageRect.width, 0.01f)
        assertEquals(W * W / H, g.imageRect.height, 0.01f)
    }

    @Test fun rotateLeftMovesTopRightToTopLeft() {
        val g = geometry(CropState().rotatedLeft())
        assertPt(Pt(g.imageRect.left, g.imageRect.top), g.toOutput(Pt(1f, 0f)))
    }

    @Test fun fourLeftTurnsAreIdentity() {
        val start = CropState(rect = RectN(0.1f, 0.2f, 0.6f, 0.9f))
        var c = start
        repeat(4) { c = c.rotatedLeft() }
        assertEquals(start.quarterTurns, c.quarterTurns)
        assertRect(start.rect, c.rect)
    }

    @Test fun flipMirrorsWhatIsOnScreenAtAnyRotation() {
        val crop = CropState(quarterTurns = 1, straighten = 7f, rect = RectN(0.1f, 0.2f, 0.7f, 0.9f))
        val before = geometry(crop)
        val after = geometry(crop.flippedHorizontally())
        for (p in listOf(Pt(0.3f, 0.4f), Pt(0.9f, 0.1f))) {
            val a = before.toOutput(p)
            assertPt(Pt(W - a.x, a.y), after.toOutput(p), 0.05f)
        }
    }

    @Test fun flipTwiceIsIdentity() {
        val crop = CropState(quarterTurns = 3, straighten = -4f, rect = RectN(0.1f, 0.2f, 0.7f, 0.9f))
        val twice = crop.flippedHorizontally().flippedHorizontally()
        assertEquals(crop.quarterTurns, twice.quarterTurns)
        assertEquals(crop.flip, twice.flip)
        assertEquals(crop.straighten, twice.straighten, 0f)
        assertRect(crop.rect, twice.rect)
    }

    @Test fun straightenZoomKeepsEveryCropCornerOnThePicture() {
        for (degrees in listOf(-45f, -13f, 1f, 30f)) {
            val g = geometry(CropState(straighten = degrees))
            val inverse = g.sourceToOriented.inverse()
            for (corner in listOf(Pt(0f, 0f), Pt(W, 0f), Pt(0f, H), Pt(W, H))) {
                val s = inverse.map(corner)
                assertTrue("x $s", s.x > -0.5f && s.x < W + 0.5f)
                assertTrue("y $s", s.y > -0.5f && s.y < H + 0.5f)
            }
            assertTrue(g.zoom > 1f)
        }
    }

    @Test fun smallCentredCropNeedsNoStraightenZoom() {
        assertEquals(1f, requiredZoom(RectN(0.4f, 0.4f, 0.6f, 0.6f), 10f, W, H), 0f)
    }

    @Test fun placedItemIsUprightAndSameSizeUnderAnyCrop() {
        val crop = CropState(flip = true, quarterTurns = 1, straighten = 9f, rect = RectN(0.2f, 0.2f, 0.7f, 0.6f))
        val g = geometry(crop)
        val item = g.placeItem(1, ItemContent.Emoji("x"), Pt(540f, 1200f))
        val pose = g.poseOf(item)
        assertPt(Pt(540f, 1200f), pose.center, 0.05f)
        assertEquals(0f, normaliseAngle(pose.angle), 0.001f)
        assertEquals(1f, pose.scale, 0.001f)
    }

    @Test fun poseRoundTrips() {
        val g = geometry(CropState(flip = true, quarterTurns = 2, rect = RectN(0f, 0f, 0.5f, 0.5f)))
        val pose = ItemPose(Pt(100f, 900f), 33f, 1.7f)
        val back = g.poseOf(g.withPose(MarkItem(1, 0f, 0f, 1f, 0f, ItemContent.Emoji("x")), pose))
        assertPt(pose.center, back.center, 0.05f)
        assertEquals(0f, normaliseAngle(back.angle - pose.angle), 0.001f)
        assertEquals(pose.scale, back.scale, 0.001f)
    }

    @Test fun snapping() {
        assertEquals(Snap(540f, true), snapTo(545f, 540f, 8f))
        assertEquals(Snap(560f, false), snapTo(560f, 540f, 8f))
        assertEquals(Snap(90f, true), snapAngle(87f))
        assertEquals(Snap(-180f, true), snapAngle(-178f))
        assertEquals(Snap(45f, false), snapAngle(45f))
    }

    @Test fun rotatedBoxHitTest() {
        val c = Pt(100f, 100f)
        assertTrue(insideRotatedBox(Pt(100f, 140f), c, 50f, 10f, 90f))
        assertTrue(!insideRotatedBox(Pt(140f, 100f), c, 50f, 10f, 90f))
    }

    @Test fun handleScalesAndTurnsAboutTheCentre() {
        val pose = ItemPose(Pt(0f, 0f), 10f, 2f)
        val next = handleScaleRotate(pose, Pt(10f, 0f), Pt(0f, 20f))
        assertEquals(4f, next.scale, 0.001f)
        assertEquals(100f, next.angle, 0.001f)
    }

    @Test fun lineHandleSetsLengthAndSnapsDirection() {
        val line = ItemContent.Shape(ShapeKind.Arrow, 0, 0.5f, 0.1f, 0.02f)
        val (shape, angle) = dragShapeHandle(line, Pt(0f, 0f), 0f, unit = 1000f, mirrored = false, pad = 0f, now = Pt(0f, 255f))
        assertEquals(0.49f, shape.width, 0.001f)
        assertEquals(90f, angle, 0.001f)
        val mirrored = dragShapeHandle(line, Pt(0f, 0f), 0f, 1000f, true, 0f, Pt(-255f, 0f))
        assertEquals(0f, normaliseAngle(mirrored.second), 0.001f)
    }

    @Test fun boxHandleResizesBothSides() {
        val box = ItemContent.Shape(ShapeKind.Rectangle, 0, 0.5f, 0.3f, 0.02f)
        val (shape, angle) = dragShapeHandle(box, Pt(0f, 0f), 0f, 1000f, false, pad = 10f, now = Pt(210f, 110f))
        assertEquals(0.38f, shape.width, 0.001f)
        assertEquals(0.18f, shape.height, 0.001f)
        assertEquals(0f, angle, 0f)
    }
}

class CropDragTest {
    private val start = RectN(0.2f, 0.2f, 0.8f, 0.8f)

    @Test fun freeCornerMovesTwoEdges() =
        assertRect(RectN(0.3f, 0.1f, 0.8f, 0.8f), dragCrop(start, CropHandle.TopLeft, 0.1f, -0.1f, null, 0.1f, 0.1f))

    @Test fun edgesStopAtThePictureAndAtMinimumSize() {
        assertRect(RectN(0f, 0.2f, 0.8f, 0.8f), dragCrop(start, CropHandle.Left, -1f, 0f, null, 0.1f, 0.1f))
        assertRect(RectN(0.7f, 0.2f, 0.8f, 0.8f), dragCrop(start, CropHandle.Left, 1f, 0f, null, 0.1f, 0.1f))
    }

    @Test fun movingKeepsTheSizeAndStaysInside() =
        assertRect(RectN(0.4f, 0f, 1f, 0.6f), dragCrop(start, CropHandle.Move, 0.9f, -0.9f, null, 0.1f, 0.1f))

    @Test fun lockedCornerKeepsTheRatioWithTheOppositeCornerFixed() {
        val r = dragCrop(start, CropHandle.BottomRight, 0.1f, 0f, 1f, 0.1f, 0.1f)
        assertEquals(r.width, r.height, 0.0001f)
        assertEquals(0.2f, r.left, 0.0001f)
        assertEquals(0.2f, r.top, 0.0001f)
        assertEquals(0.7f, r.width, 0.0001f)
    }

    @Test fun lockedDragNeverLeavesThePicture() {
        for (handle in CropHandle.entries) {
            for (d in listOf(-2f, -0.13f, 0.13f, 2f)) {
                val r = dragCrop(start, handle, d, d, 0.5f, 0.05f, 0.05f)
                assertTrue("$handle $d $r", r.left >= -1e-4f && r.top >= -1e-4f && r.right <= 1.0001f && r.bottom <= 1.0001f)
                if (handle != CropHandle.Move) assertEquals("$handle $d", 0.5f, r.width / r.height, 0.001f)
            }
        }
    }

    @Test fun handleHitTest() {
        val box = RectN(100f, 100f, 300f, 500f)
        assertEquals(CropHandle.TopLeft, cropHandleAt(Pt(95f, 105f), box, 20f))
        assertEquals(CropHandle.Right, cropHandleAt(Pt(305f, 300f), box, 20f))
        assertEquals(CropHandle.Move, cropHandleAt(Pt(200f, 300f), box, 20f))
        assertNull(cropHandleAt(Pt(10f, 10f), box, 20f))
    }

    @Test fun aspectPresetUsesPixelShape() {
        val c = CropState().withAspect(CropAspect.Square, false, W, H)
        assertEquals(c.rect.width * W, c.rect.height * H, 0.01f)
        val wide = CropState().withAspect(CropAspect.NineSixteen, true, W, H)
        assertEquals(16f / 9f, wide.rect.width * W / (wide.rect.height * H), 0.001f)
    }

    @Test fun originalAspectFollowsTheRotation() {
        val c = CropState().rotatedLeft().withAspect(CropAspect.Original, false, W, H)
        assertRect(RectN.Full, c.rect)
    }
}
