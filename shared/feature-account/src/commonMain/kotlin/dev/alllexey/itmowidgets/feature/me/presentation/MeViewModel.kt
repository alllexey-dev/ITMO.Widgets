package dev.alllexey.itmowidgets.feature.me.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alllexey.itmowidgets.core.connections.DevicesOverview
import dev.alllexey.itmowidgets.core.connections.DevicesSummary
import dev.alllexey.itmowidgets.core.model.UserProfile
import dev.alllexey.itmowidgets.core.model.StudyGroup
import dev.alllexey.itmowidgets.core.model.UserSummary
import dev.alllexey.itmowidgets.core.model.primaryGroup
import dev.alllexey.itmowidgets.core.presentation.RefreshMode
import dev.alllexey.itmowidgets.core.profile.ProfileEntry
import dev.alllexey.itmowidgets.core.profile.ProfileEntrySource
import dev.alllexey.itmowidgets.core.presentation.RefreshTracker
import dev.alllexey.itmowidgets.core.result.LoadState
import dev.alllexey.itmowidgets.core.services.CustomServicesRepository
import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.SessionRepository
import dev.alllexey.itmowidgets.core.session.SessionState
import dev.alllexey.itmowidgets.core.session.ownGroups
import dev.alllexey.itmowidgets.core.social.FriendRequests
import dev.alllexey.itmowidgets.core.social.PersonContactKind
import dev.alllexey.itmowidgets.core.social.PersonContactsRepository
import dev.alllexey.itmowidgets.core.social.SocialRepository
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.personInitials
import dev.alllexey.itmowidgets.shared.feature.account.AccountStrings
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The Me tab's state. The social summary refreshes once, on creation (the tab's first show), and again on every
 * opt-in change; nothing in composition triggers it, so returning from a pushed screen or another tab costs nothing.
 *
 * The kinds of the user's own contacts come from [personContacts], the My ITMO directory read on the device that the
 * person card uses: never Backend, and in the demo session its fixture. They are read once the ISU is known, on a
 * refresh the user asks for and on the return from the screen that edits them ([contactsEditorOpened], [shown]).
 * A pending or failed read leaves what the row showed; the rest of the tab never waits for it.
 */
class MeViewModel(
    private val sessionRepository: SessionRepository,
    private val socialRepository: SocialRepository,
    private val customServices: CustomServicesRepository,
    private val devicesOverview: DevicesOverview,
    /** The rows features add (`Общежитие`); each is shown while its source has one. */
    private val entrySources: List<ProfileEntrySource> = emptyList(),
    /** Null where no feature reads the directory: `Мои контакты` then shows no marks. */
    private val personContacts: PersonContactsRepository? = null,
) : ViewModel() {

    private val signOutInProgress = MutableStateFlow(false)
    private val contactKinds = MutableStateFlow<List<PersonContactKind>?>(null)
    private var contactsRead: Job? = null
    private var contactsMayHaveChanged = false
    private val refreshes = RefreshTracker(viewModelScope)

    /** A pull's or a retry's refresh is in flight; the iOS host's pull-to-refresh reads it while its spinner shows. */
    val isRefreshing: Boolean get() = refreshes.refreshing.value

    val uiState: StateFlow<MeUiState> = combine(
        sessionRepository.state,
        socialRepository.observeCurrentUser(),
        socialRepository.observeFriends(),
        socialRepository.observeRequests(),
        combine(signOutInProgress, devicesOverview.observe(), observeEntries(), contactKinds, ::Rest),
    ) { session, backendUser, friends, requests, rest ->
        MeUiState(
            header = header((session as? SessionState.SignedIn)?.user, backendUser),
            contacts = MeContacts(rest.contactKinds),
            friends = summarize(friends, requests),
            signOutInProgress = rest.signingOut,
            devices = rest.devices,
            entries = rest.entries,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, MeUiState())

    /** The ISU the header shows, once it is a real one. */
    private val ownIsu: StateFlow<Int?> = combine(sessionRepository.state, socialRepository.observeCurrentUser()) { session, backend ->
        ((session as? SessionState.SignedIn)?.user?.isu ?: backend?.isu)?.takeIf { it > 0 }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        refresh(RefreshMode.Silent)
        // Re-enabling services from settings must fill the card without reopening the tab; a refresh still in
        // flight began under the old setting, so this one replaces it instead of joining it.
        customServices.observeEnabled()
            .drop(1)
            .onEach { refresh(RefreshMode.Force) }
            .launchIn(viewModelScope)
        if (personContacts != null) {
            // Another account's marks never stay: a new ISU starts from what the session already knows about it.
            ownIsu
                .onEach { isu ->
                    contactKinds.value = isu?.let(personContacts::cachedContactKinds)
                    readContacts()
                }
                .launchIn(viewModelScope)
        }
    }

    fun refresh(mode: RefreshMode) {
        refreshes.launch(mode) { socialRepository.refresh() }
        // The first show reads the contacts as soon as the ISU is known; only a refresh the user asked for repeats it.
        if (mode != RefreshMode.Silent) readContacts()
    }

    /** The user left for the screen that edits the contacts; the next [shown] reads them again. */
    fun contactsEditorOpened() {
        contactsMayHaveChanged = true
    }

    /** The tab is on screen again (a return from a pushed screen, another tab). */
    fun shown() {
        // The own card may have refreshed after ISU's change reached the directory. Reuse its answer on return
        // without polling or treating the private editor's contacts as publicly visible.
        ownIsu.value?.let { isu ->
            personContacts?.cachedContactKinds(isu)?.let { contactKinds.value = it }
        }
        if (!contactsMayHaveChanged) return
        contactsMayHaveChanged = false
        readContacts()
    }

    private fun readContacts() {
        val contacts = personContacts ?: return
        contactsRead?.cancel()
        val isu = ownIsu.value ?: return
        contactsRead = viewModelScope.launch {
            val fresh = contacts.contactKinds(isu) ?: return@launch
            ensureActive()
            if (ownIsu.value == isu) contactKinds.value = fresh
        }
    }

    fun signOut() {
        if (signOutInProgress.value) return

        signOutInProgress.value = true
        viewModelScope.launch {
            sessionRepository.signOut()
            signOutInProgress.value = false
        }
    }

    private fun observeEntries(): Flow<List<ProfileEntry>> =
        if (entrySources.isEmpty()) {
            flowOf(emptyList())
        } else {
            combine(entrySources.map { it.observe() }) { rows -> rows.filterNotNull().sortedBy { it.id } }
        }

    /**
     * Name, avatar and group from the ID token, else from Backend; the ISU from either. The group is the primary one
     * of [ownGroups]: the token's, so it shows without the ITMO.Widgets server, and Backend's when the token has none.
     */
    private fun header(user: CurrentUser?, backend: UserSummary?): MeHeader {
        val name = user?.name ?: backend?.name?.takeIf { it.isNotBlank() }
        return MeHeader(
            name = name?.let(UiText::Dynamic) ?: UiText.Res(AccountStrings.me_unknown_user),
            initials = name?.let {
                personInitials(it, user?.familyName ?: backend?.familyName, user?.givenName ?: backend?.givenName)
            },
            pictureUrl = user?.pictureUrl ?: backend?.pictureUrl,
            group = ownGroups(user, backend).primaryGroup()?.let(::groupLine),
            isu = user?.isu ?: backend?.isu,
        )
    }

    /** `P3219, 2 курс, ФПИиКТ`; only the name for a token group that lacks the course or the faculty. */
    private fun groupLine(group: StudyGroup): UiText {
        val course = group.course
        val faculty = group.facultyShortName
        return if (course == null || faculty == null) {
            UiText.Dynamic(group.name)
        } else {
            UiText.Res(AccountStrings.me_group_format, listOf(group.name, course, faculty))
        }
    }

    private data class Rest(
        val signingOut: Boolean,
        val devices: DevicesSummary,
        val entries: List<ProfileEntry>,
        val contactKinds: List<PersonContactKind>?,
    )

    private fun summarize(
        friends: LoadState<List<UserProfile>>,
        requests: LoadState<FriendRequests>
    ): MeFriendsSummary = when {
        friends == LoadState.Disabled -> MeFriendsSummary.Disabled
        friends is LoadState.Content -> MeFriendsSummary.Content(
            friends = friends.value.size,
            incomingRequests = (requests as? LoadState.Content)?.value?.incoming?.size ?: 0
        )
        friends is LoadState.Error -> MeFriendsSummary.Error
        else -> MeFriendsSummary.Loading
    }
}
