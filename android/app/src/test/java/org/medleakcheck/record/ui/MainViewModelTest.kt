package org.medleakcheck.record.ui

import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.medleakcheck.record.FakeRepository
import org.medleakcheck.record.Samples
import org.medleakcheck.record.data.SessionStore
import org.medleakcheck.record.data.model.AlertItem
import org.medleakcheck.record.ui.screens.main.MainViewModel
import org.medleakcheck.record.ui.screens.main.UiEvent

// NB: the ViewModel polls forever (every 20 s of virtual time), so these tests use runCurrent()/advanceTimeBy()
// and never advanceUntilIdle().

/** In-memory SharedPreferences (the JVM unit tests have no Android framework). */
class FakePrefs : SharedPreferences {
    private val map = HashMap<String, Any?>()
    override fun getAll(): MutableMap<String, *> = map
    override fun getString(key: String, defValue: String?): String? = map[key] as String? ?: defValue
    override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? = defValues
    override fun getInt(key: String, defValue: Int) = defValue
    override fun getLong(key: String, defValue: Long) = defValue
    override fun getFloat(key: String, defValue: Float) = defValue
    override fun getBoolean(key: String, defValue: Boolean) = defValue
    override fun contains(key: String) = map.containsKey(key)
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        override fun putString(key: String, value: String?) = apply { map[key] = value }
        override fun remove(key: String) = apply { map.remove(key) }
        override fun clear() = apply { map.clear() }
        override fun apply() {}
        override fun commit() = true
        override fun putStringSet(key: String, values: MutableSet<String>?) = this
        override fun putInt(key: String, value: Int) = this
        override fun putLong(key: String, value: Long) = this
        override fun putFloat(key: String, value: Float) = this
        override fun putBoolean(key: String, value: Boolean) = this
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    /** Runs [body] and always stops the ViewModel's endless poll loop: runTest would otherwise spin on it forever. */
    private fun vmTest(
        repo: FakeRepository = FakeRepository(),
        store: SessionStore = signedInStore(),
        body: suspend TestScope.(MainViewModel, FakeRepository, SessionStore) -> Unit,
    ) = runTest {
        val vm = MainViewModel(repo, store)
        try {
            body(vm, repo, store)
        } finally {
            vm.onPause()
            store.signOut() // ends the init collector's polling restarts
            runCurrent()
            vm.onPause()
        }
    }

    private fun signedInStore() = SessionStore(FakePrefs()).also { it.signIn(Samples.authToken) }

    private fun alert(id: String) = AlertItem(id, "consent_risk", "Risk of $id grew", "", "2026-11-28T10:00:00", false, null, "CON-1")

    @Test fun loadsEverythingAfterSignInAndResetsOnSignOut() = vmTest(store = SessionStore(FakePrefs())) { vm, repo, store ->
        runCurrent()
        assertNull(vm.exposure.value.data) // not signed in: nothing loaded
        store.signIn(Samples.authToken)
        runCurrent()
        assertEquals(96, vm.exposure.value.data?.exposureIndex)
        assertEquals(77, vm.records.value.data?.size)
        assertEquals(6, vm.studies.value.data?.size)
        assertEquals(1, vm.consents.value.data?.size)
        assertEquals(Samples.alerts.size, vm.alerts.value.data?.size)
        store.signOut() // e.g. after an HTTP 401
        runCurrent()
        assertNull(vm.exposure.value.data)
        assertNull(vm.alerts.value.data)
        val calls = repo.alertCalls
        advanceTimeBy(100_000) // signed out: no polling any more
        assertEquals(calls, repo.alertCalls)
    }

    @Test fun pollingEveryTwentySecondsAnnouncesNewAlertsAndBumpsTheRiskEpoch() = vmTest { vm, repo, _ ->
        runCurrent()
        val events = mutableListOf<UiEvent>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }
        assertEquals(0, vm.riskEpoch.value)

        // The staff dashboard marks a new leak: new alert + changed exposure.
        repo.alerts = repo.alerts + alert("AL-NEW")
        repo.exposure = repo.exposure.copy(exposureIndex = 99)
        advanceTimeBy(19_000)
        assertTrue(events.isEmpty()) // not yet
        advanceTimeBy(1_500)
        runCurrent()
        val news = events.filterIsInstance<UiEvent.NewAlerts>()
        assertEquals(1, news.size)
        assertEquals(1, news.single().count)
        assertEquals("Risk of AL-NEW grew", news.single().firstTitle)
        assertEquals(Samples.alerts.size + 1, vm.alerts.value.data?.size)
        assertEquals(99, vm.exposure.value.data?.exposureIndex)
        assertEquals(1, vm.riskEpoch.value)

        vm.onPause() // no polling in the background
        repo.alerts = repo.alerts + alert("AL-LATER")
        advanceTimeBy(60_000)
        assertEquals(Samples.alerts.size + 1, vm.alerts.value.data?.size)
        job.cancel()
    }

    @Test fun studyRiskIsLoadedLazilyOncePerLeakEpoch() = vmTest { vm, repo, _ ->
        runCurrent()
        val study = vm.studies.value.data!!.first()
        vm.ensureStudyRisk(study)
        vm.ensureStudyRisk(study) // second call while loading / after loading is a no-op
        runCurrent()
        vm.ensureStudyRisk(study)
        runCurrent()
        assertEquals(1, repo.evaluateCalls.size)
        assertNull(repo.evaluateCalls.single()) // the minimum request: body {}
        assertNotNull(vm.studyRisk.value[study.id]?.resource?.data)

        repo.exposure = repo.exposure.copy(exposureIndex = 50)
        vm.refresh()
        runCurrent()
        assertEquals(1, vm.riskEpoch.value)
        vm.ensureStudyRisk(study) // stale now -> evaluated again, the old chip stays visible meanwhile
        assertNotNull(vm.studyRisk.value[study.id]?.resource?.data)
        runCurrent()
        assertEquals(2, repo.evaluateCalls.size)
    }

    @Test fun markingAnAlertReadIsImmediate() = vmTest { vm, repo, _ ->
        runCurrent()
        val a = vm.alerts.value.data!!.first()
        vm.markAlertRead(a)
        assertTrue(vm.alerts.value.data!!.first().read)
        runCurrent()
        assertEquals(listOf(a.id), repo.readAlertCalls)
    }
}
