package dev.alllexey.itmowidgets.feature.settings.data.bell

import dev.alllexey.itmowidgets.core.bell.BellKind
import dev.alllexey.itmowidgets.core.model.Birthday
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.navigation.AppTab
import dev.alllexey.itmowidgets.core.navigation.EntryRoute
import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.testing.FakeCustomServicesRepository
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.settings.domain.LocalSettings
import dev.alllexey.itmowidgets.feature.settings.domain.SharingSettings
import dev.alllexey.itmowidgets.feature.settings.domain.SharingSettingsState
import dev.alllexey.itmowidgets.feature.settings.domain.SharingVisibility
import dev.alllexey.itmowidgets.feature.settings.presentation.FakeSettingsRepository
import dev.alllexey.itmowidgets.shared.feature.settings.SettingsStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class BirthdayAudienceBellSourceTest {

    private val me = CurrentUser(
        isu = 100001,
        name = "Иванов Иван",
        pictureUrl = null,
        familyName = "Иванов",
        givenName = "Иван",
        birthday = Birthday(3, 12),
    )

    private class User(var user: CurrentUser?) : CurrentUserProvider {
        override suspend fun getCurrentUser(): CurrentUser? = user
    }

    private fun settings(state: SharingSettingsState) =
        FakeSettingsRepository(LocalSettings(customServicesEnabled = true), state, true, MutableStateFlow(true))

    private fun content(birthday: SharingVisibility?) = SharingSettingsState.Content(SharingSettings(birthdayVisibility = birthday))

    @Test
    fun anUnchosenAudienceIsOneLeadingQuestionThatOpensWhoSees() = runTest {
        val source = BirthdayAudienceBellSource(settings(content(null)), FakeCustomServicesRepository(enabled = true), User(me))

        val item = source.observe().first().single()

        assertEquals(BirthdayAudienceBellSource.ID, item.id)
        assertEquals(BellKind.BIRTHDAY, item.kind)
        assertEquals(UiText.Res(SettingsStrings.birthday_ask_title), item.title)
        assertEquals(UiText.Res(SettingsStrings.birthday_ask_text, listOf("12 марта")), item.text)
        assertEquals(EntryRoute(AppTab.HOME, overlay = AppRoutes.Settings("SERVICES")), item.target)
        assertEquals("ИИ", item.initials)
        assertEquals(null, item.request)
        assertTrue(item.leading)
    }

    @Test
    fun aNewAccountAlreadyHasAnAudienceAndGetsNoQuestion() = runTest {
        val source = BirthdayAudienceBellSource(
            settings(content(SharingVisibility.FRIENDS)), FakeCustomServicesRepository(enabled = true), User(me),
        )
        assertEquals(emptyList(), source.observe().first())
    }

    @Test
    fun theQuestionGoesWithEitherAnswer() = runTest {
        val repository = settings(content(null))
        val source = BirthdayAudienceBellSource(repository, FakeCustomServicesRepository(enabled = true), User(me))
        assertEquals(1, source.observe().first().size)

        repository.setBirthdayVisibility(SharingVisibility.NOBODY)
        assertEquals(emptyList(), source.observe().first())
        repository.setBirthdayVisibility(SharingVisibility.FRIENDS)
        assertEquals(emptyList(), source.observe().first())
    }

    @Test
    fun nothingToAskWithoutABirthdateOrBeforeTheAudiencesAreKnown() = runTest {
        val services = FakeCustomServicesRepository(enabled = true)
        assertEquals(emptyList(), BirthdayAudienceBellSource(settings(content(null)), services, User(me.copy(birthday = null))).observe().first())
        assertEquals(emptyList(), BirthdayAudienceBellSource(settings(content(null)), services, User(null)).observe().first())
        for (state in listOf(SharingSettingsState.Disabled, SharingSettingsState.Loading, SharingSettingsState.Error)) {
            assertEquals(emptyList(), BirthdayAudienceBellSource(settings(state), services, User(me)).observe().first())
        }
    }

    @Test
    fun refreshingAsksBackendOnlyWithTheConnection() = runTest {
        val off = settings(SharingSettingsState.Disabled)
        BirthdayAudienceBellSource(off, FakeCustomServicesRepository(enabled = false), User(me)).refresh()
        assertEquals(0, off.refreshSharingCount)

        val on = settings(content(null))
        BirthdayAudienceBellSource(on, FakeCustomServicesRepository(enabled = true), User(me)).refresh()
        assertEquals(1, on.refreshSharingCount)
    }
}
