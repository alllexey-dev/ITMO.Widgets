package dev.alllexey.itmowidgets.feature.settings.data

import dev.alllexey.itmowidgets.client.common.UserData
import dev.alllexey.itmowidgets.client.common.UserProfile
import dev.alllexey.itmowidgets.client.users.ConsentRequest
import dev.alllexey.itmowidgets.client.users.IdTokenRequest
import dev.alllexey.itmowidgets.client.users.UserLookupRequest
import dev.alllexey.itmowidgets.client.users.UserLookupResponse
import dev.alllexey.itmowidgets.client.users.UserPrivacySettings
import dev.alllexey.itmowidgets.client.users.UsersApi
import dev.alllexey.itmowidgets.core.notification.FcmTokenSync
import dev.alllexey.itmowidgets.core.session.BackendDeviceSession
import dev.alllexey.itmowidgets.core.session.BackendIdentitySync
import dev.alllexey.itmowidgets.core.storage.BackendUpload
import dev.alllexey.itmowidgets.core.storage.BackendUploadPreferences
import dev.alllexey.itmowidgets.core.storage.ServicesOptInPreferences
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.core.testing.InMemoryPreferencesDataStore
import dev.alllexey.itmowidgets.core.testing.RecordingDiagnostics
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class CustomServicesRepositoryImplTest {
    private val settings = ServicesOptInPreferences(InMemoryPreferencesDataStore())
    private val uploads = BackendUploadPreferences(InMemoryPreferencesDataStore(), Clock.System)
    private val demo = FakeDemoMode()
    private val diagnostics = RecordingDiagnostics()
    private val calls = mutableListOf<String>()
    private var failingCall: String? = null
    private val repository = CustomServicesRepositoryImpl(
        servicesOptIn = settings,
        gate = StoredOptInGate(settings, demo),
        identitySync = object : BackendIdentitySync {
            override suspend fun sync(scheduleRetry: Boolean): Boolean = true.also { record("identity") }
        },
        tokenSync = FcmTokenSync { record("token") },
        devices = object : BackendDeviceSession {
            override suspend fun registerCurrentDevice() = record("register")
            override suspend fun unregisterCurrentDevice() = record("unregister")
        },
        diagnostics = diagnostics,
        demo = demo,
        uploads = uploads,
        users = RecordingUsers()
    )

    @Test
    fun theDemoReadsAsConnectedIsNotChangeableAndCallsNoBackend() = runTest {
        demo.active.value = true

        assertTrue(repository.isEnabled())
        assertTrue(repository.observeEnabled().first())
        assertFalse(repository.isChangeable())

        repository.setEnabled(true)
        repository.setEnabled(false)

        assertFalse(settings.getCustomServicesEnabled())
        assertEquals(emptyList(), calls)
    }

    @Test
    fun outsideTheDemoTheStoredChoiceDecidesAndOptingInConsentsThenConnectsTheDevice() = runTest {
        assertFalse(repository.isEnabled())
        assertTrue(repository.isChangeable())

        repository.setEnabled(true)

        assertTrue(settings.getCustomServicesEnabled())
        assertTrue(repository.observeEnabled().first())
        assertEquals(listOf("consent:1", "identity", "token", "register"), calls)
    }

    @Test
    fun optingOutSendsNoConsent() = runTest {
        settings.setCustomServicesEnabled(true)

        repository.setEnabled(false)

        assertEquals(listOf("unregister"), calls)
    }

    @Test
    fun optingOutUnregistersTheDeviceBeforeTheChoiceIsStored() = runTest {
        settings.setCustomServicesEnabled(true)
        var storedWhenUnregistered: Boolean? = null
        val repository = CustomServicesRepositoryImpl(
            servicesOptIn = settings,
            gate = StoredOptInGate(settings, demo),
            identitySync = object : BackendIdentitySync {
                override suspend fun sync(scheduleRetry: Boolean): Boolean = true
            },
            tokenSync = FcmTokenSync { },
            devices = object : BackendDeviceSession {
                override suspend fun registerCurrentDevice() = Unit
                override suspend fun unregisterCurrentDevice() {
                    storedWhenUnregistered = settings.getCustomServicesEnabled()
                }
            },
            diagnostics = diagnostics,
            demo = demo,
            uploads = uploads,
            users = RecordingUsers()
        )

        repository.setEnabled(false)

        assertEquals(true, storedWhenUnregistered)
        assertFalse(settings.getCustomServicesEnabled())
    }

    @Test
    fun switchingTheConnectionSendsTheNextUploadsInFull() = runTest {
        var sent = 0
        uploads.sendIfChanged(BackendUpload.LESSONS, "lessons") { sent++ }

        repository.setEnabled(true)
        uploads.sendIfChanged(BackendUpload.LESSONS, "lessons") { sent++ }

        assertEquals(2, sent)
    }

    @Test
    fun aFailedSyncGoesToDiagnosticsAndTheOthersStillRun() = runTest {
        failingCall = "token"

        repository.setEnabled(true)

        assertTrue(settings.getCustomServicesEnabled())
        assertEquals(listOf("consent:1", "identity", "token", "register"), calls)
        assertEquals(listOf("WARNING:CustomServices:Device session sync failed"), diagnostics.messages)
    }

    @Test
    fun leavingTheDemoBringsTheStoredChoiceBack() = runTest {
        demo.active.value = true
        assertTrue(repository.observeEnabled().first())

        demo.active.value = false

        assertFalse(repository.observeEnabled().first())
    }

    private fun record(call: String) {
        calls += call
        if (call == failingCall) error("synthetic $call failure")
    }

    /** Records the consent; nothing else of [UsersApi] is called on opting in. */
    private inner class RecordingUsers : UsersApi {
        override suspend fun updateConsent(request: ConsentRequest) = record("consent:${request.version}")
        override suspend fun userProfile(isu: Int): UserProfile = error("unexpected")
        override suspend fun userFriends(isu: Int): List<UserProfile> = error("unexpected")
        override suspend fun lookupUsers(request: UserLookupRequest): UserLookupResponse = error("unexpected")
        override suspend fun myPrivacySettings(): UserPrivacySettings = error("unexpected")
        override suspend fun updateMyPrivacySettings(settings: UserPrivacySettings): UserPrivacySettings =
            error("unexpected")
        override suspend fun updateIdTokenData(request: IdTokenRequest) = error("unexpected")
        override suspend fun myUserData(): UserData = error("unexpected")
        override suspend fun deleteMe(accessToken: String) = error("unexpected")
    }
}
