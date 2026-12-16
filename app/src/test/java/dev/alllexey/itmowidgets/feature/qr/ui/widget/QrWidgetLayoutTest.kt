package dev.alllexey.itmowidgets.feature.qr.ui.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class QrWidgetLayoutTest {

    @Test
    fun aSmallWidgetGetsTheSmallPaddingBelowTheBreakpointOnly() {
        assertEquals(QrWidgetLayout.SMALL_PADDING_DP, QrWidgetLayout.paddingDp(QrWidgetLayout.SMALL_SIDE_DP - 1f))
        assertEquals(QrWidgetLayout.PADDING_DP, QrWidgetLayout.paddingDp(QrWidgetLayout.SMALL_SIDE_DP))
    }

    @Test
    fun theMinimumSizeIsSmallAndALargeWidgetKeepsTheLayoutsPadding() {
        assertEquals(4, QrWidgetLayout.paddingDp(100f))
        assertEquals(8, QrWidgetLayout.paddingDp(180f))
        assertEquals(8, QrWidgetLayout.paddingDp(360f))
    }

    @Test
    fun anUnknownSizeKeepsTheLayoutsPadding() {
        assertEquals(QrWidgetLayout.PADDING_DP, QrWidgetLayout.paddingDp(0f))
    }
}
