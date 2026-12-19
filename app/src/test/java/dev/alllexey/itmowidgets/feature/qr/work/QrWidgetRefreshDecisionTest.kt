package dev.alllexey.itmowidgets.feature.qr.work

import dev.alllexey.itmowidgets.feature.qr.domain.QrWidgetState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QrWidgetRefreshDecisionTest {

    @Test
    fun `does not interrupt reveal animation`() {
        assertNull(decideQrWidgetRefresh(QrWidgetState.REVEALING, true, true, transitioning = true))
        assertNull(decideQrWidgetRefresh(QrWidgetState.HIDDEN, false, true, transitioning = true))
    }

    @Test
    fun `an interrupted transition restores the spoiler and never reveals a protected pass`() {
        for (state in listOf(QrWidgetState.REVEALING, QrWidgetState.HIDING)) {
            assertEquals(
                QrWidgetRefreshDecision(QrWidgetState.HIDDEN, QrWidgetRefreshContent.SPOILER, cancelAutoHide = true),
                decideQrWidgetRefresh(state, true, true, transitioning = false),
            )
        }
    }

    @Test
    fun `does not cover a visible pass after background refresh`() {
        assertNull(decideQrWidgetRefresh(QrWidgetState.VISIBLE, true, true, transitioning = false))
    }

    @Test
    fun `does not clear a visible pass when refresh has no result`() {
        assertNull(decideQrWidgetRefresh(QrWidgetState.VISIBLE, false, true, transitioning = false))
    }

    @Test
    fun `keeps hidden widget covered when spoiler is enabled`() {
        assertEquals(
            QrWidgetRefreshDecision(
                state = QrWidgetState.HIDDEN,
                content = QrWidgetRefreshContent.SPOILER,
                cancelAutoHide = true
            ),
            decideQrWidgetRefresh(QrWidgetState.HIDDEN, true, true, transitioning = false)
        )
    }

    @Test
    fun `shows refreshed pass when spoiler is disabled`() {
        assertEquals(
            QrWidgetRefreshDecision(
                state = QrWidgetState.VISIBLE,
                content = QrWidgetRefreshContent.QR_CODE,
                cancelAutoHide = true
            ),
            decideQrWidgetRefresh(QrWidgetState.HIDDEN, true, false, transitioning = false)
        )
    }

    @Test
    fun `draws spoiler instead of an empty widget when pass is missing`() {
        assertEquals(
            QrWidgetRefreshDecision(
                state = QrWidgetState.HIDDEN,
                content = QrWidgetRefreshContent.SPOILER,
                cancelAutoHide = true
            ),
            decideQrWidgetRefresh(QrWidgetState.HIDDEN, false, true, transitioning = false)
        )
    }
}
