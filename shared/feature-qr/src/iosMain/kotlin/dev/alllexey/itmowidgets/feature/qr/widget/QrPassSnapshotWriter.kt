package dev.alllexey.itmowidgets.feature.qr.widget

import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.diagnostics.AppLog
import dev.alllexey.itmowidgets.core.settings.QrAnimationType
import dev.alllexey.itmowidgets.core.settings.WidgetPalette
import dev.alllexey.itmowidgets.core.settings.widgetPalette
import dev.alllexey.itmowidgets.core.storage.AppGroupSnapshotWriter
import dev.alllexey.itmowidgets.core.storage.AppearancePreferences
import dev.alllexey.itmowidgets.core.storage.QrSettingsPreferences
import dev.alllexey.itmowidgets.core.storage.SnapshotFile
import dev.alllexey.itmowidgets.feature.qr.data.demo.DemoQr
import dev.alllexey.itmowidgets.feature.qr.domain.QrCodeRepository
import dev.alllexey.itmowidgets.feature.qr.domain.QrCodeSnapshot
import dev.alllexey.itmowidgets.feature.qr.ui.rendering.QrCodeGenerator
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * What the QR widget draws, `qr-pass-v1.json` in the App Group container: the widget extension links no
 * Kotlin, so it gets the modules of the shared [QrCodeGenerator] (version 1, ECC LOW), the very code the pass
 * screen and Android's widget draw, and never encodes a QR code itself.
 */
@Serializable
data class QrPassSnapshot(
    /** When this snapshot was written, on the wall clock. */
    @SerialName("generatedAt") @Serializable(with = IsoInstantSerializer::class) val generatedAt: Instant,
    /**
     * When the pass went stale under our cache rule ([QrCodeSnapshot.FRESH_MILLIS] after [savedAt]), a hint only: the
     * widget draws the pass at any age, as Android's does.
     */
    @SerialName("expiresAt") @Serializable(with = IsoInstantSerializer::class) val expiresAt: Instant,
    /** The demo session's pass: a code no turnstile accepts. */
    @SerialName("demo") val demo: Boolean,
    /** One string per row from the top, one character per module from the left: `1` dark, `0` light. */
    @SerialName("matrix") val matrix: List<String>,
    /** `settings_qr_spoiler_title`: the widget shows the code only after a tap. */
    @SerialName("spoiler") val spoiler: Boolean,
    /** `settings_qr_dynamic_colors_title`: the widget draws the code and the spoiler in the app's scheme. */
    @SerialName("dynamicColors") val dynamicColors: Boolean,
    /** `settings_qr_animation_title`, a [QrAnimationType] name (a stable identifier). */
    @SerialName("animation") val animation: String,
    /**
     * The app's colours while «Виджеты в цвет темы» is on, absent otherwise; additive in version 1, so an older widget
     * ignores it. They replace the brand scheme of [dynamicColors]; without [dynamicColors] the code stays black on
     * white.
     */
    @SerialName("palette") val palette: WidgetPalette? = null,
    /** When the app loaded the pass from My ITMO; additive in version 1, absent in files of older builds. */
    @SerialName("savedAt") @Serializable(with = IsoInstantSerializer::class) val savedAt: Instant? = null,
)

/**
 * The QR widget options of the settings page. Android keeps them global, so one value serves every placed widget;
 * the widget extension reads them from the pass snapshot.
 */
data class QrWidgetAppearance(
    val spoiler: Boolean,
    val dynamicColors: Boolean,
    val animation: QrAnimationType,
    /** The app's colours while the widgets follow the theme, null for the brand scheme. */
    val palette: WidgetPalette? = null,
) {
    companion object {
        /** The options while nothing is stored: Android's defaults. */
        val Default = QrWidgetAppearance(spoiler = true, dynamicColors = true, animation = QrAnimationType.CIRCLE)
    }
}

/**
 * Keeps [FILE] on the last pass that [QrCodeRepository] holds, whatever its age (`lastQr()`, as Android's widget reads
 * `currentQrHex(allowExpired = true)`), on the QR widget options of [settings] and on the widget theme of
 * [appearance]: every new pass and every changed option is written with the pass's load time and the QR widget kind
 * is reloaded, so a changed switch reaches placed widgets at once, a stale pass included. Nothing is written while
 * there is no pass; on sign-out the App Group cleaner removes the file and the cleared cache emits nothing new, so
 * the file stays gone until the next pass. Times come from the wall [clock].
 */
class QrPassSnapshotWriter(
    private val repository: QrCodeRepository,
    private val settings: QrSettingsPreferences,
    private val appearance: AppearancePreferences,
    private val writer: AppGroupSnapshotWriter,
    private val demo: DemoMode,
    private val clock: Clock,
    private val log: AppLog,
) {
    private val generator = QrCodeGenerator()

    /** Follows the repository's pass and the widget options in [scope] until the scope ends. */
    fun launchIn(scope: CoroutineScope): Job = combine(passes(), appearance(), ::Pair)
        .onEach { (hex, appearance) -> publish(hex, appearance) }
        .launchIn(scope)

    /**
     * Writes the repository's last pass, at any age, with the widget options as they are now, and reloads the QR
     * widget; nothing while there is no pass. The background refresh calls it after a new pass, so the widget has it
     * before the run ends rather than whenever [launchIn]'s collector gets to it.
     */
    suspend fun publish() {
        val pass = repository.lastQr() ?: return
        publish(pass.hex, appearance().first())
    }

    /** Writes the snapshot of [hex] with [appearance] when [hex] is still the repository's last pass, at any age. */
    suspend fun publish(hex: String, appearance: QrWidgetAppearance) {
        val pass = repository.lastQr()?.takeIf { it.hex == hex } ?: return
        val snapshot = try {
            QrPassSnapshot(
                generatedAt = clock.now(),
                expiresAt = Instant.fromEpochMilliseconds(pass.expiresAtMillis),
                savedAt = Instant.fromEpochMilliseconds(pass.savedAtMillis),
                demo = demo.isActive(),
                matrix = matrixOf(pass.hex),
                spoiler = appearance.spoiler,
                dynamicColors = appearance.dynamicColors,
                animation = appearance.animation.name,
                palette = appearance.palette,
            )
        } catch (error: IllegalArgumentException) {
            // A pass longer than a version 1 code holds: the screen shows its error state, the widget keeps nothing.
            log.warn(TAG, "The pass does not fit a version 1 code", error)
            return
        }
        try {
            writer.write(FILE, snapshot, listOf(QR_WIDGET_KIND))
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            log.warn(TAG, "Could not write the QR pass snapshot", error)
        }
    }

    /**
     * Every new pass; first the stale one the cache already holds, which `observeQrHex()` does not emit, so a changed
     * option still reaches a widget that shows an old pass.
     */
    private fun passes(): Flow<String> = repository.observeQrHex().onStart {
        if (repository.currentQr() == null) repository.lastQr()?.let { emit(it.hex) }
    }

    private fun appearance(): Flow<QrWidgetAppearance> = combine(
        settings.observeQrSpoilerEnabled(),
        settings.observeQrDynamicColorsEnabled(),
        settings.observeQrSpoilerAnimationType(),
        appearance.observeWidgetTheme().map { it?.widgetPalette() },
        ::QrWidgetAppearance,
    ).distinctUntilChanged()

    private fun matrixOf(hex: String): List<String> = generator.matrixOf(hex)

    companion object {
        val FILE = SnapshotFile(name = "qr-pass", version = 1, serializer = QrPassSnapshot.serializer())

        /** The QR widget's WidgetKit kind, a stable identifier. */
        const val QR_WIDGET_KIND = "dev.alllexey.itmowidgets.widget.qr"

        private const val TAG = "QrPassSnapshot"

        /**
         * The widgets gallery's pass at [at] with [appearance]: the demo session's code (`DemoQr`), which no turnstile
         * accepts, fresh for a day; never the user's pass.
         */
        fun sample(appearance: QrWidgetAppearance, at: Instant): QrPassSnapshot = QrPassSnapshot(
            generatedAt = at,
            expiresAt = at + 1.days,
            savedAt = at,
            demo = false,
            matrix = QrCodeGenerator().matrixOf(DemoQr.HEX),
            spoiler = appearance.spoiler,
            dynamicColors = appearance.dynamicColors,
            animation = appearance.animation.name,
            palette = appearance.palette,
        )
    }
}

/** One string per row from the top, `1` for a dark module. */
private fun QrCodeGenerator.matrixOf(hex: String): List<String> {
    val code = generate(hex)
    return List(code.size) { y ->
        buildString(code.size) {
            repeat(code.size) { x -> append(if (code.getModule(x, y)) '1' else '0') }
        }
    }
}

/** `Instant.toString()` and back: ISO 8601 in UTC, as `schedule-timeline-v1.json` writes its times. */
internal object IsoInstantSerializer : KSerializer<Instant> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("dev.alllexey.itmowidgets.feature.qr.widget.IsoInstant", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: Instant) = encoder.encodeString(value.toString())

    override fun deserialize(decoder: Decoder): Instant = Instant.parse(decoder.decodeString())
}
