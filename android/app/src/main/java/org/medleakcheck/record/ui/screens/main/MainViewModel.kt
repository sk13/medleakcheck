package org.medleakcheck.record.ui.screens.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.medleakcheck.record.R
import org.medleakcheck.record.data.RecordRepository
import org.medleakcheck.record.data.SessionStore
import org.medleakcheck.record.data.api.BasicAuth
import org.medleakcheck.record.data.model.AlertItem
import org.medleakcheck.record.data.model.Consent
import org.medleakcheck.record.data.model.ExposureReport
import org.medleakcheck.record.data.model.RecordItem
import org.medleakcheck.record.data.model.RiskEvaluation
import org.medleakcheck.record.data.model.Study
import org.medleakcheck.record.domain.Alerts
import org.medleakcheck.record.ui.Resource
import org.medleakcheck.record.ui.UiText
import org.medleakcheck.record.ui.errorText

/** One-off things the UI shows in the snackbar. */
sealed interface UiEvent {
    data class Message(val text: UiText) : UiEvent
    data class NewAlerts(val count: Int, val firstTitle: String) : UiEvent
}

/** Personalised risk of the minimum request of a study (list chip), tagged with the leak state it was computed for. */
data class StudyRisk(val epoch: Int, val resource: Resource<RiskEvaluation>)

/**
 * Data shared by the main screens (activity-scoped): exposure, records, studies, consents, alerts.
 *
 * Freshness: [onResume] refreshes everything and starts a 20 s poll of alerts + exposure + consents that stops in
 * [onPause], so changes made in the staff console show up within seconds. When the leak state changed, the
 * [riskEpoch] is bumped, which invalidates the cached per-study risk chips and reloads the records.
 */
class MainViewModel(
    private val repo: RecordRepository,
    private val sessionStore: SessionStore,
    private val pollIntervalMs: Long = 20_000,
) : ViewModel() {

    val session = sessionStore.session
    val serverUrl = sessionStore.serverUrl
    val basicAuth = sessionStore.basicAuth

    private val _exposure = MutableStateFlow(Resource<ExposureReport>(loading = true))
    val exposure: StateFlow<Resource<ExposureReport>> = _exposure.asStateFlow()

    private val _records = MutableStateFlow(Resource<List<RecordItem>>(loading = true))
    val records: StateFlow<Resource<List<RecordItem>>> = _records.asStateFlow()

    private val _studies = MutableStateFlow(Resource<List<Study>>(loading = true))
    val studies: StateFlow<Resource<List<Study>>> = _studies.asStateFlow()

    private val _consents = MutableStateFlow(Resource<List<Consent>>(loading = true))
    val consents: StateFlow<Resource<List<Consent>>> = _consents.asStateFlow()

    private val _alerts = MutableStateFlow(Resource<List<AlertItem>>(loading = true))
    val alerts: StateFlow<Resource<List<AlertItem>>> = _alerts.asStateFlow()

    private val _studyRisk = MutableStateFlow<Map<String, StudyRisk>>(emptyMap())
    val studyRisk: StateFlow<Map<String, StudyRisk>> = _studyRisk.asStateFlow()

    private val _riskEpoch = MutableStateFlow(0)

    /** Increases whenever the person's leak state changed (new / retracted leak). */
    val riskEpoch: StateFlow<Int> = _riskEpoch.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _withdrawing = MutableStateFlow<Set<String>>(emptySet())
    val withdrawing: StateFlow<Set<String>> = _withdrawing.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    private var pollJob: Job? = null
    private var lastFullLoad = 0L

    init {
        // Start / reset whenever the signed-in person changes (also covers sign-out by a 401).
        viewModelScope.launch {
            session.map { it?.patientId }.distinctUntilChanged().collectLatest { id ->
                onPause()
                reset()
                if (id != null) {
                    loadAll()
                    startPolling()
                }
            }
        }
    }

    // ------------------------------------------------------------------------------ lifecycle
    fun onResume() {
        if (session.value == null) return
        startPolling()
        if (System.currentTimeMillis() - lastFullLoad > 1_500) viewModelScope.launch { loadAll() }
    }

    fun onPause() {
        pollJob?.cancel()
        pollJob = null
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            while (isActive) {
                delay(pollIntervalMs)
                pollOnce()
            }
        }
    }

    private suspend fun pollOnce() = coroutineScope {
        listOf(async { loadAlerts() }, async { loadExposure() }, async { loadConsents() }).awaitAll()
    }

    /** Manual refresh (top bar action). */
    fun refresh() {
        if (session.value == null || _refreshing.value) return
        viewModelScope.launch {
            _refreshing.value = true
            try {
                loadAll()
            } finally {
                _refreshing.value = false
            }
        }
    }

    private suspend fun loadAll() {
        lastFullLoad = System.currentTimeMillis()
        coroutineScope {
            listOf(
                async { loadExposure() },
                async { loadRecords() },
                async { loadStudies() },
                async { loadConsents() },
                async { loadAlerts() },
            ).awaitAll()
        }
    }

    fun retryExposure() = viewModelScope.launch { loadExposure() }
    fun retryRecords() = viewModelScope.launch { loadRecords() }
    fun retryStudies() = viewModelScope.launch { loadStudies() }
    fun retryConsents() = viewModelScope.launch { loadConsents() }
    fun retryAlerts() = viewModelScope.launch { loadAlerts() }

    private fun reset() {
        _exposure.value = Resource(loading = true)
        _records.value = Resource(loading = true)
        _studies.value = Resource(loading = true)
        _consents.value = Resource(loading = true)
        _alerts.value = Resource(loading = true)
        _studyRisk.value = emptyMap()
        _riskEpoch.value = 0
        _withdrawing.value = emptySet()
    }

    // ------------------------------------------------------------------------------ loading
    private suspend fun <T> MutableStateFlow<Resource<T>>.load(block: suspend () -> T): T? = try {
        val result = block()
        value = Resource(result)
        result
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        update { it.copy(loading = false, error = errorText(e)) }
        null
    }

    private suspend fun loadExposure() {
        val before = _exposure.value.data?.signature
        val report = _exposure.load { repo.exposure() } ?: return
        if (before != null && before != report.signature) {
            _riskEpoch.update { it + 1 } // leak state changed: per-study risk chips are stale ...
            loadRecords() // ... and so are the leaked flags of the records
        }
    }

    private suspend fun loadRecords() {
        _records.load { repo.records() }
    }

    private suspend fun loadStudies() {
        _studies.load { repo.studies() }
    }

    private suspend fun loadConsents() {
        _consents.load { repo.consents() }
    }

    private suspend fun loadAlerts() {
        val before = _alerts.value.data
        val updated = _alerts.load { repo.alerts() } ?: return
        val news = Alerts.newUnread(before, updated)
        if (news.isNotEmpty()) _events.tryEmit(UiEvent.NewAlerts(news.size, news.first().title))
    }

    // ------------------------------------------------------------------------------ study risk chips
    /** Loads (once per leak epoch) the personalised risk of the study's minimum request for the list chip. */
    fun ensureStudyRisk(study: Study, force: Boolean = false) {
        val epoch = _riskEpoch.value
        val existing = _studyRisk.value[study.id]
        val upToDate = existing != null && existing.epoch == epoch &&
            (existing.resource.loading || existing.resource.data != null)
        if (upToDate && !force) return
        _studyRisk.update { it + (study.id to StudyRisk(epoch, Resource(existing?.resource?.data, loading = true))) }
        viewModelScope.launch {
            val old = existing?.resource?.data
            val result = try {
                Resource(repo.evaluate(study.id, null))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Resource(old, error = errorText(e))
            }
            _studyRisk.update { it + (study.id to StudyRisk(epoch, result)) }
        }
    }

    // ------------------------------------------------------------------------------ alerts
    fun markAlertRead(alert: AlertItem) {
        if (alert.read) return
        _alerts.update { r -> r.copy(data = r.data?.map { if (it.id == alert.id) it.copy(read = true) else it }) }
        viewModelScope.launch {
            try {
                repo.markAlertRead(alert.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                loadAlerts() // revert to what the server says
            }
        }
    }

    fun markAllAlertsRead() {
        _alerts.update { r -> r.copy(data = r.data?.map { it.copy(read = true) }) }
        viewModelScope.launch {
            try {
                repo.markAllAlertsRead()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                loadAlerts()
            }
        }
    }

    // ------------------------------------------------------------------------------ consents
    fun withdraw(consent: Consent) {
        if (consent.id in _withdrawing.value) return
        _withdrawing.update { it + consent.id }
        viewModelScope.launch {
            try {
                repo.withdraw(consent.id)
                _events.tryEmit(UiEvent.Message(UiText.Res(R.string.consent_withdrawn_message, listOf(consent.studyTitle))))
                loadConsents()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.tryEmit(UiEvent.Message(errorText(e)))
            } finally {
                _withdrawing.update { it - consent.id }
            }
        }
    }

    /** Called after the consent flow stored a new consent. */
    fun onConsentGiven() {
        viewModelScope.launch { loadConsents() }
    }

    fun postMessage(text: UiText) {
        _events.tryEmit(UiEvent.Message(text))
    }

    // ------------------------------------------------------------------------------ session / settings
    fun signOut() = sessionStore.signOut()

    fun setServer(url: String, basicAuth: BasicAuth?) {
        sessionStore.setServer(url, basicAuth)
        if (session.value != null) refresh()
    }
}
