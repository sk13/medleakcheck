package org.medleakcheck.record.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.medleakcheck.record.ui.FakePrefs
import org.medleakcheck.record.data.api.BasicAuth

class SessionStoreTest {
    @Test fun freshInstallUsesThePublicServerWithoutCredentials() {
        val store = SessionStore(FakePrefs())
        assertEquals(DEFAULT_SERVER_URL, store.serverUrl.value)
        assertNull(store.basicAuth.value)
    }

    @Test fun serverAndBasicCredentialsAreSavedTogetherAndSurviveARestart() {
        val prefs = FakePrefs()
        SessionStore(prefs).setServer("example.org:8443/", BasicAuth("demo", "s3cret"))
        val reloaded = SessionStore(prefs) // like a new process reading the same preferences
        assertEquals("http://example.org:8443", reloaded.serverUrl.value)
        assertEquals(BasicAuth("demo", "s3cret"), reloaded.basicAuth.value)
    }

    @Test fun blankUserNameOrNullRemovesTheCredentials() {
        val prefs = FakePrefs()
        val store = SessionStore(prefs)
        store.setServer("https://a.example", BasicAuth("demo", "pw"))
        store.setServer("https://a.example", BasicAuth("  ", "pw"))
        assertNull(store.basicAuth.value)
        store.setServer("https://a.example", BasicAuth("demo", "pw"))
        store.setServer("https://a.example") // default: none
        assertNull(store.basicAuth.value)
        assertNull(SessionStore(prefs).basicAuth.value)
        assertNull(prefs.getString("basic_password", null)) // the password is gone from the preferences, not only hidden
    }

    @Test fun emptyPasswordIsAllowed() {
        val store = SessionStore(FakePrefs())
        store.setServer("https://a.example", BasicAuth("demo", ""))
        assertEquals(BasicAuth("demo", ""), store.basicAuth.value)
    }

    @Test fun emptyAddressFallsBackToTheDefaultServer() {
        val store = SessionStore(FakePrefs())
        store.setServer("http://10.0.2.2:8000")
        store.setServer("  ")
        assertEquals(DEFAULT_SERVER_URL, store.serverUrl.value)
    }
}
