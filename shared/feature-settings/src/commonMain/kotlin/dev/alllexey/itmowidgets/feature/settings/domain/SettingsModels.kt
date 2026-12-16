package dev.alllexey.itmowidgets.feature.settings.domain

import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.settings.QrAnimationType
import dev.alllexey.itmowidgets.core.settings.WidgetTextSize
import dev.alllexey.itmowidgets.core.settings.QrWidgetSettings
import dev.alllexey.itmowidgets.core.settings.ScheduleWidgetSettings
import dev.alllexey.itmowidgets.core.settings.ThemeSpec
import kotlinx.coroutines.flow.Flow

data class LocalSettings(
    val customServicesEnabled: Boolean = false,
    val scheduleWidget: ScheduleWidgetSettings = ScheduleWidgetSettings(),
    val qrWidget: QrWidgetSettings = QrWidgetSettings(),
    val sport: SportDisplaySettings = SportDisplaySettings(),
    val showSportAutoSign: Boolean = true,
    /** `Брони аудиторий`: the own room bookings as rows of the own schedule and its widgets. */
    val showRoomBookings: Boolean = true,
    val scheduleChangesEnabled: Boolean = true,
    val myItmoMarksEnabled: Boolean = true,
    /** Null until the account's first BARS answer: the switch is hidden then. */
    val barsMarksEnabled: Boolean? = null,
    val sheetMarksEnabled: Boolean = true,
    /** The one-time dialog about background work was offered on this device. */
    val backgroundWorkHintShown: Boolean = false,
    /** The QR pass tile is in the quick settings, as far as the app saw; a flag of the device. */
    val qrTileAdded: Boolean = false,
    /** The app's colours: accent, palette style, contrast and the black dark background. */
    val theme: ThemeSpec = ThemeSpec(),
    /** «Виджеты в цвет темы»: the widgets draw with [theme]'s scheme instead of their own colours. */
    val widgetsFollowTheme: Boolean = true,
    val homePassVisible: Boolean = true,
    /** The push channels whose notifications the user turned off in the app. */
    val disabledPushes: Set<String> = emptySet(),
    /** `Общежитие и оплата`: the notifications of the dormitory and payments check, which runs either way. */
    val dormitoryPaymentsEnabled: Boolean = true,
    /** `Заявки и справки`: the notifications of a request's status change, a part of the same check. */
    val requestsEnabled: Boolean = true,
)

/** Stored as `hide*` to preserve the existing preference keys. */
data class SportDisplaySettings(
    val hideTeacherSelector: Boolean = true,
    val hideTimeSelector: Boolean = true
)

/** The owner's audience; the viewer's own choice never restricts access. */
enum class SharingVisibility { ALL, FRIENDS, NOBODY }

data class SharingSettings(
    val scheduleVisibility: SharingVisibility = SharingVisibility.FRIENDS,
    val sportVisibility: SharingVisibility = SharingVisibility.FRIENDS,
    val friendsVisibility: SharingVisibility = SharingVisibility.ALL,
    /** FRIENDS or NOBODY, never ALL; null until the owner chooses, and nobody sees the birthday until then. */
    val birthdayVisibility: SharingVisibility? = null,
)

sealed interface SharingSettingsState {
    data object Disabled : SharingSettingsState
    data object Loading : SharingSettingsState
    data class Content(
        val settings: SharingSettings,
        val updating: Boolean = false
    ) : SharingSettingsState
    data object Error : SharingSettingsState
}

interface SettingsRepository {

    fun observeLocalSettings(): Flow<LocalSettings>

    fun observeSharingSettings(): Flow<SharingSettingsState>

    suspend fun refreshSharingSettings()

    fun disableSharingSettings()

    suspend fun setScheduleVisibility(visibility: SharingVisibility): AppResult<Unit>

    suspend fun setFriendsVisibility(visibility: SharingVisibility): AppResult<Unit>

    suspend fun setSportVisibility(visibility: SharingVisibility): AppResult<Unit>

    /** FRIENDS or NOBODY; Backend refuses ALL. */
    suspend fun setBirthdayVisibility(visibility: SharingVisibility): AppResult<Unit>

    suspend fun setScheduleSportAutoSignEnabled(enabled: Boolean)

    suspend fun setScheduleRoomBookingsEnabled(enabled: Boolean)

    suspend fun setBackgroundWorkHintShown()

    suspend fun setQrTileAdded(added: Boolean)

    /** The app's switch of one push category (a push channel id). */
    suspend fun setPushEnabled(channel: String, enabled: Boolean)

    /** `Общежитие и оплата`: only its notifications; the check keeps the bell and `Нужно сделать` fresh either way. */
    suspend fun setDormitoryPaymentsEnabled(enabled: Boolean)

    /** `Заявки и справки`: only its notifications; the check keeps the bell fresh either way. */
    suspend fun setRequestsEnabled(enabled: Boolean)

    /** Changes the stored appearance from its current value in one write. */
    suspend fun updateTheme(change: (ThemeSpec) -> ThemeSpec)

    suspend fun setWidgetsFollowTheme(enabled: Boolean)

    suspend fun setHomePassVisible(visible: Boolean)

    suspend fun setCompactWidgetNextLessonEarlyEnabled(enabled: Boolean)

    suspend fun setFullWidgetTeacherHidden(hidden: Boolean)

    suspend fun setFullWidgetPastLessonsHidden(hidden: Boolean)

    suspend fun setFullWidgetTomorrowEnabled(enabled: Boolean)

    suspend fun setCompactWidgetTextSize(size: WidgetTextSize)

    suspend fun setFullWidgetTextSize(size: WidgetTextSize)

    suspend fun setQrDynamicColorsEnabled(enabled: Boolean)

    suspend fun setQrSpoilerEnabled(enabled: Boolean)

    suspend fun setQrAnimationType(type: QrAnimationType)

    suspend fun setTeacherSelectorHidden(hidden: Boolean)

    suspend fun setTimeSelectorHidden(hidden: Boolean)
}
