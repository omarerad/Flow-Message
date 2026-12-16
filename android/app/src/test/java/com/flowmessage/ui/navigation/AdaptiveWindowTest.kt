package com.flowmessage.ui.navigation

import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveWindowTest {
    @Test
    fun representativeWindowSizesChooseUsablePaneCounts() {
        val compact = listOf(320 to 640, 360 to 800, 412 to 915, 600 to 800)
        val expanded = listOf(673 to 841, 720 to 840, 841 to 701, 1024 to 640,
            1280 to 800, 1600 to 900, 1920 to 1080)
        for ((width, height) in compact) {
            assertNull("${width}x$height", window(width, height).placement(PaneUse.Messaging).master)
        }
        for ((width, height) in expanded) {
            assertNotNull("${width}x$height", window(width, height).placement(PaneUse.Messaging).master)
        }
    }

    @Test
    fun mediumWindowSplitsOnlyWhenBothPanesFit() {
        assertNull(window(599).placement(PaneUse.Messaging).master)
        assertNull(window(608).placement(PaneUse.Messaging).master)
        assertEquals(264, window(609).placement(PaneUse.Messaging).master?.width)
        assertEquals(280, window(673).placement(PaneUse.Messaging).master?.width)
        assertNotNull(window(673).placement(PaneUse.Settings).master)
    }

    @Test
    fun respectsFontScaleInsetsAndShortWindows() {
        assertNull(window(673, fontScale = 1.3f).placement(PaneUse.Messaging).master)
        assertNull(window(840, height = 319).placement(PaneUse.Messaging).master)
        assertNull(window(673, leftInset = 50, rightInset = 17).placement(PaneUse.Messaging).master)
        assertNotNull(window(1024, fontScale = 1.3f).placement(PaneUse.Messaging).master)
    }

    @Test
    fun bookHingeUsesExactRegionBoundsInBothDirections() {
        val fold = WindowFold(IntRect(400, 0, 428, 720), vertical = true)
        val leftToRight = window(850, folds = listOf(fold)).placement(PaneUse.Settings)
        val rightToLeft = window(850, rtl = true, folds = listOf(fold)).placement(PaneUse.Settings)
        assertEquals(IntRect(0, 0, 400, 720), leftToRight.master)
        assertEquals(IntRect(428, 0, 850, 720), leftToRight.detail)
        assertEquals(leftToRight.master, rightToLeft.detail)
        assertEquals(leftToRight.detail, rightToLeft.master)
        assertNull(leftToRight.divider)
    }

    @Test
    fun tabletopAndAsymmetricHingesFallBackToUsableRegion() {
        val horizontal = WindowFold(IntRect(0, 390, 846, 412), vertical = false)
        val tabletop = window(846, folds = listOf(horizontal)).placement(PaneUse.Messaging)
        assertNull(tabletop.master)
        assertEquals(IntRect(0, 0, 846, 390), tabletop.detail)

        val vertical = WindowFold(IntRect(230, 0, 256, 720), vertical = true)
        val book = window(850, folds = listOf(vertical)).placement(PaneUse.Messaging)
        assertNull(book.master)
        assertEquals(IntRect(256, 0, 850, 720), book.detail)
    }

    @Test
    fun multipleHingesKeepBothPanesInUsableRegions() {
        val first = WindowFold(IntRect(200, 0, 220, 720), vertical = true)
        val second = WindowFold(IntRect(630, 0, 660, 720), vertical = true)
        val spans = window(1120, folds = listOf(first, second)).placement(PaneUse.Messaging)
        assertEquals(IntRect(220, 0, 630, 720), spans.master)
        assertEquals(IntRect(660, 0, 1120, 720), spans.detail)

        val desktop = window(1920).placement(PaneUse.Messaging)
        assertEquals(420, desktop.master?.width)
        assertTrue(desktop.detail.width > 1200)
    }

    @Test
    fun flatCreaseDoesNotForceAPaneBoundary() {
        val crease = WindowFold(IntRect(430, 0, 430, 720), vertical = true, separating = false)
        val panes = window(840, folds = listOf(crease)).placement(PaneUse.Messaging)
        assertEquals(328, panes.master?.width)
        assertNotNull(panes.divider)
    }

    private fun window(
        width: Int,
        height: Int = 720,
        fontScale: Float = 1f,
        rtl: Boolean = false,
        leftInset: Int = 0,
        rightInset: Int = 0,
        folds: List<WindowFold> = emptyList()
    ) = AdaptiveWindow(IntSize(width, height), IntRect(leftInset, 0, width - rightInset, height),
        density = 1f, fontScale = fontScale, rtl = rtl, folds = folds)
}
