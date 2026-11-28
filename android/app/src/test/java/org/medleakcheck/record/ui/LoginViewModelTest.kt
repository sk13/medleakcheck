package org.medleakcheck.record.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.medleakcheck.record.FakeRepository
import org.medleakcheck.record.R
import org.medleakcheck.record.Samples
import org.medleakcheck.record.data.SessionStore
import org.medleakcheck.record.data.api.ApiException
import org.medleakcheck.record.data.api.BasicAuth
import org.medleakcheck.record.data.model.Persona
import org.medleakcheck.record.ui.screens.login.LoginViewModel

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    /** Behaves like a site behind HTTP Basic auth: the persona list is only served once the right credentials are in the store. */
    private class BasicProtectedRepository(private val store: SessionStore, private val expected: BasicAuth) : FakeRepository() {
        override suspend fun personas(): List<Persona> {
            if (store.basicAuth.value != expected) throw ApiException(ApiException.Kind.BASIC_AUTH, 401, "Basic")
            return super.personas()
        }
    }

    @Test fun basicChallengeAsksForTheServerLoginAndTheCredentialsFixIt() {
        val store = SessionStore(FakePrefs())
        val vm = LoginViewModel(BasicProtectedRepository(store, BasicAuth("demo", "pw")), store)

        // first load: the proxy says 401 + WWW-Authenticate: Basic
        assertTrue(vm.state.value.serverLoginRequired)
        assertEquals(UiText.Res(R.string.error_server_login), vm.state.value.personas.error)
        assertTrue(vm.state.value.personas.isInitialError)

        // wrong credentials: still asked (so the login screen keeps the editor open)
        vm.setServer("https://a.example", BasicAuth("demo", "nope"))
        assertTrue(vm.state.value.serverLoginRequired)

        // right credentials: persona list loads, the hint is gone, credentials are stored
        vm.setServer("https://a.example", BasicAuth("demo", "pw"))
        assertFalse(vm.state.value.serverLoginRequired)
        assertEquals(Samples.personas, vm.state.value.personas.data)
        assertEquals(BasicAuth("demo", "pw"), vm.basicAuth.value)
        assertEquals("https://a.example", vm.serverUrl.value)
    }

    @Test fun otherLoadErrorsDoNotAskForCredentials() {
        val store = SessionStore(FakePrefs())
        val repo = object : FakeRepository() {
            override suspend fun personas(): List<Persona> = throw ApiException(ApiException.Kind.NETWORK, 0, "offline")
        }
        val vm = LoginViewModel(repo, store)
        assertFalse(vm.state.value.serverLoginRequired)
        assertEquals(UiText.Res(R.string.error_network), vm.state.value.personas.error)
        assertNull(vm.basicAuth.value)
    }
}
