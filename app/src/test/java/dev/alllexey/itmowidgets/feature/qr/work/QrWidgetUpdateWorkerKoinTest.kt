package dev.alllexey.itmowidgets.feature.qr.work

import android.app.Application
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.graphics.drawable.BitmapDrawable
import android.widget.ImageView
import android.widget.RemoteViews
import androidx.work.ListenableWorker.Result
import dev.alllexey.itmowidgets.R
import dev.alllexey.itmowidgets.core.diagnostics.AppLog
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.settings.WidgetThemeSource
import dev.alllexey.itmowidgets.core.storage.QrSettingsPreferences
import dev.alllexey.itmowidgets.core.testing.InMemoryPreferencesDataStore
import dev.alllexey.itmowidgets.core.work.buildWorker
import dev.alllexey.itmowidgets.core.work.startWorkerGraph
import dev.alllexey.itmowidgets.core.work.unusedPort
import dev.alllexey.itmowidgets.di.androidQrModule
import dev.alllexey.itmowidgets.di.bridge.StopKoinRule
import dev.alllexey.itmowidgets.feature.qr.data.QrWidgetStateStoreImpl
import dev.alllexey.itmowidgets.feature.qr.data.repository.QrAppearancePreferencesImpl
import dev.alllexey.itmowidgets.feature.qr.domain.QrAppearancePreferences
import dev.alllexey.itmowidgets.feature.qr.domain.QrCodeRepository
import dev.alllexey.itmowidgets.feature.qr.domain.QrWidgetState
import dev.alllexey.itmowidgets.feature.qr.domain.QrWidgetStateStore
import dev.alllexey.itmowidgets.feature.qr.ui.widget.QrCodeWidgetProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The QR widget worker reads the pass from Koin, built as WorkManager builds it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class QrWidgetUpdateWorkerKoinTest {

    @get:Rule
    val stopKoin = StopKoinRule()

    @Test
    fun `without a widget the worker succeeds before it reads the graph`() = runTest {
        // An empty graph: the repository, the state store and the bitmaps are resolved only when a widget exists.
        val context = startWorkerGraph(module { })

        assertEquals(Result.success(), buildWorker<QrWidgetUpdateWorker>(context).doWork())
    }

    @Test
    fun `a cold worker restores a tappable spoiler after an interrupted reveal even offline`() = runTest {
        val storage = InMemoryPreferencesDataStore()
        val states = QrWidgetStateStoreImpl(storage)
        val settings = QrSettingsPreferences(storage)
        settings.setQrDynamicColorsEnabled(false)
        val context = startWorkerGraph(module {
            includes(androidQrModule)
            single<AppLog> { unusedPort() }
            single<WidgetThemeSource> { unusedPort() }
            single<QrWidgetStateStore> { states }
            single<QrAppearancePreferences> { QrAppearancePreferencesImpl(settings) }
            single<QrCodeRepository> {
                object : QrCodeRepository by unusedPort<QrCodeRepository>() {
                    override suspend fun refreshQrHex(force: Boolean) = AppResult.Failure(AppError.Network)
                    override suspend fun currentQrHex(allowExpired: Boolean): String? = null
                }
            }
        })
        val id = 42
        val manager = AppWidgetManager.getInstance(context)
        val host = shadowOf(manager)
        host.addBoundWidget(id, AppWidgetProviderInfo().apply {
            provider = ComponentName(context, QrCodeWidgetProvider::class.java)
            initialLayout = R.layout.widget_qr_code
        })
        // A launcher rebuilt from the initial layout, with no pending intent left from the previous process.
        manager.updateAppWidget(id, RemoteViews(context.packageName, R.layout.widget_qr_code))
        assertNotNull(host.getViewFor(id).findViewById<ImageView>(R.id.qr_code_image).drawable)
        states.setState(id, QrWidgetState.REVEALING)

        assertEquals(Result.success(), buildWorker<QrWidgetUpdateWorker>(context).doWork())

        val image = host.getViewFor(id).findViewById<ImageView>(R.id.qr_code_image)
        assertTrue(image.drawable is BitmapDrawable)
        assertTrue(image.hasOnClickListeners())
        assertEquals(QrWidgetState.HIDDEN, states.getState(id))
    }
}
