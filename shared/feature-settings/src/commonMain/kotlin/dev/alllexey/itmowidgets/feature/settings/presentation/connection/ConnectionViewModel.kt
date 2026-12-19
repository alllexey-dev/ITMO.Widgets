package dev.alllexey.itmowidgets.feature.settings.presentation.connection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alllexey.itmowidgets.core.presentation.EventQueue
import dev.alllexey.itmowidgets.core.recordbook.SheetSyncSettings
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.services.CustomServicesRepository
import dev.alllexey.itmowidgets.feature.settings.domain.SettingsRepository
import dev.alllexey.itmowidgets.feature.settings.domain.SharingSettingsState
import dev.alllexey.itmowidgets.feature.settings.domain.SharingVisibility
import dev.alllexey.itmowidgets.feature.settings.domain.WidgetRefreshRequester
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

/**
 * «Сервер ITMO.Widgets» (DECISIONS.md, Screens): the opt-in and the audiences of «Кто видит» while connected. Turning
 * the connection on reaches here only after the consent sheet; the screen opens it. Connecting reloads the audiences from Backend, masked for at least [MIN_PRIVACY_LOADING_MS] so a fast
 * answer does not flash; disconnecting forgets them at once.
 */
class ConnectionViewModel(
    private val customServices: CustomServicesRepository,
    private val settings: SettingsRepository,
    private val widgetRefreshRequester: WidgetRefreshRequester,
    private val sheetSettings: SheetSyncSettings? = null,
) : ViewModel() {

    private val changeable = MutableStateFlow(true)
    private val sheetSync = MutableStateFlow<ConnectionSheetSync?>(null)
    private var sheetChoice: SheetSyncSettings.Choice? = null
    private var sheetRequest: Job? = null
    private val privacyRefreshing = MutableStateFlow(false)
    private val privacyUpdating = MutableStateFlow(false)
    private val privacyRefreshMutex = Mutex()
    private val eventQueue = EventQueue<ConnectionEvent>()
    val events: Flow<ConnectionEvent> = eventQueue.events

    private val privacy: Flow<SharingSettingsState> = combine(
        settings.observeSharingSettings(),
        privacyRefreshing,
        privacyUpdating,
    ) { sharing, refreshing, updating ->
        when {
            refreshing -> SharingSettingsState.Loading
            updating && sharing is SharingSettingsState.Content -> sharing.copy(updating = true)
            else -> sharing
        }
    }

    val uiState: StateFlow<ConnectionUiState> = combine(
        customServices.observeEnabled(),
        changeable,
        privacy,
        sheetSync,
    ) { connected, canChange, sharing, sync ->
        ConnectionUiState(
            loaded = true,
            connected = connected,
            changeable = canChange,
            privacy = if (connected) sharing.toPrivacy() else ConnectionPrivacy.OnlyYou,
            sheetSync = sync.takeIf { connected && canChange },
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ConnectionUiState())

    init {
        viewModelScope.launch { changeable.value = customServices.isChangeable() }
        viewModelScope.launch {
            customServices.observeEnabled().distinctUntilChanged().collectLatest { enabled ->
                sheetRequest?.cancel()
                sheetChoice = null
                sheetSync.value = null
                if (enabled) {
                    if (sheetSettings != null && customServices.isChangeable()) loadSheetSync()
                    refreshPrivacy()
                } else {
                    privacyRefreshing.value = false
                    settings.disableSharingSettings()
                }
            }
        }
    }

    /** A tap asks first. The switch keeps showing the confirmed value until the server answers. */
    fun requestSheetSync(enabled: Boolean) {
        val ready = sheetSync.value as? ConnectionSheetSync.Ready ?: return
        if (ready.saving || ready.enabled == enabled || sheetChoice == null) return
        sheetSync.value = ready.copy(confirming = true)
    }

    fun dismissSheetSync() {
        val ready = sheetSync.value as? ConnectionSheetSync.Ready ?: return
        if (ready.confirming) sheetSync.value = ready.copy(confirming = false)
    }

    fun confirmSheetSync() {
        val ready = sheetSync.value as? ConnectionSheetSync.Ready ?: return
        if (!ready.confirming || ready.saving) return
        loadSheetSync(previous = sheetChoice ?: return)
    }

    fun retrySheetSync() {
        if (sheetSync.value == ConnectionSheetSync.Failed) loadSheetSync()
    }

    /** A retry only reads: a timeout does not say whether the server already applied the write. */
    private fun loadSheetSync(previous: SheetSyncSettings.Choice? = null) {
        val provider = sheetSettings ?: return
        sheetChoice = null
        sheetSync.value = if (previous == null) ConnectionSheetSync.Loading
        else ConnectionSheetSync.Ready(previous.enabled, saving = true)
        sheetRequest = viewModelScope.launch {
            if (!customServices.isChangeable() || !customServices.isEnabled()) {
                sheetSync.value = null
                return@launch
            }
            val result = try {
                if (previous == null) provider.read() else provider.change(previous, !previous.enabled)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                AppResult.Failure(AppError.Unknown())
            }
            ensureActive()
            when (result) {
                is AppResult.Success -> {
                    sheetChoice = result.value
                    sheetSync.value = ConnectionSheetSync.Ready(result.value.enabled)
                }
                is AppResult.Failure -> {
                    sheetSync.value = ConnectionSheetSync.Failed
                    if (previous != null) eventQueue.send(ConnectionEvent.ShowError(result.error))
                }
            }
        }
    }

    /** The switch: on only after the consent sheet's `Подключить`, off at once. */
    fun setConnected(enabled: Boolean) {
        viewModelScope.launch {
            if (!customServices.isChangeable()) {
                eventQueue.send(ConnectionEvent.ShowError(AppError.DemoUnavailable))
                return@launch
            }
            try {
                customServices.setEnabled(enabled)
                widgetRefreshRequester.refreshAll()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                eventQueue.send(ConnectionEvent.ShowError(AppError.Unknown(error)))
            }
        }
    }

    /** A choice of «Кто видит»; a stale menu (not connected, still loading, already saving) changes nothing. */
    fun setAudience(topic: PrivacyTopic, visibility: SharingVisibility) {
        val audiences = uiState.value.privacy as? ConnectionPrivacy.Audiences ?: return
        if (audiences.updating || privacyUpdating.value) return
        val current: SharingVisibility? = when (topic) {
            PrivacyTopic.SCHEDULE -> audiences.schedule
            PrivacyTopic.SPORT -> audiences.sport
            PrivacyTopic.FRIENDS -> audiences.friends
            PrivacyTopic.BIRTHDAY -> audiences.birthday
        }
        if (visibility !in topic.options) return
        // An unchosen birthday is null here: choosing `Никто` still saves it, which is the owner's answer.
        if (current == visibility) return
        privacyUpdating.value = true
        viewModelScope.launch {
            try {
                val result = when (topic) {
                    PrivacyTopic.SCHEDULE -> settings.setScheduleVisibility(visibility)
                    PrivacyTopic.SPORT -> settings.setSportVisibility(visibility)
                    PrivacyTopic.FRIENDS -> settings.setFriendsVisibility(visibility)
                    PrivacyTopic.BIRTHDAY -> settings.setBirthdayVisibility(visibility)
                }
                if (result is AppResult.Failure) eventQueue.send(ConnectionEvent.ShowError(result.error))
            } finally {
                privacyUpdating.value = false
            }
        }
    }

    /** `Повторить` of «Кто видит» after Backend failed. */
    fun retryPrivacy() {
        viewModelScope.launch { refreshPrivacy() }
    }

    /**
     * `Удалить аккаунт ITMO.Widgets`: the deletion screen, shown with the connection off too, since an account may
     * remain from an earlier connection.
     */
    fun deleteAccount() {
        viewModelScope.launch { eventQueue.send(ConnectionEvent.OpenAccountDeletion) }
    }

    private suspend fun refreshPrivacy() {
        if (!privacyRefreshMutex.tryLock()) return
        privacyRefreshing.value = true
        try {
            coroutineScope {
                // Run together: a slow network response must not pay an extra 300 ms.
                launch { delay(MIN_PRIVACY_LOADING_MS) }
                settings.refreshSharingSettings()
            }
        } finally {
            privacyRefreshing.value = false
            privacyRefreshMutex.unlock()
        }
    }

    private fun SharingSettingsState.toPrivacy(): ConnectionPrivacy = when (this) {
        SharingSettingsState.Disabled, SharingSettingsState.Loading -> ConnectionPrivacy.Loading
        SharingSettingsState.Error -> ConnectionPrivacy.Failed
        is SharingSettingsState.Content -> ConnectionPrivacy.Audiences(
            schedule = this.settings.scheduleVisibility,
            sport = this.settings.sportVisibility,
            friends = this.settings.friendsVisibility,
            birthday = this.settings.birthdayVisibility,
            updating = updating,
        )
    }

    companion object {
        private const val MIN_PRIVACY_LOADING_MS = 300L
    }
}
