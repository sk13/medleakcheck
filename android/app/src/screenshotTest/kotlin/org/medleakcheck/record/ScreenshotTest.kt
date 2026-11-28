package org.medleakcheck.record

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import kotlinx.serialization.decodeFromString
import org.junit.Rule
import org.junit.Test
import org.medleakcheck.record.data.DEFAULT_SERVER_URL
import org.medleakcheck.record.data.api.ApiJson
import org.medleakcheck.record.data.model.RiskEvaluation
import org.medleakcheck.record.domain.ConsentSelections
import org.medleakcheck.record.ui.Resource
import org.medleakcheck.record.ui.screens.alerts.AlertsContent
import org.medleakcheck.record.ui.screens.consent.ConsentFlowActions
import org.medleakcheck.record.ui.screens.consent.ConsentFlowContent
import org.medleakcheck.record.ui.screens.consent.ConsentFlowState
import org.medleakcheck.record.ui.screens.consent.Improvement
import org.medleakcheck.record.ui.screens.home.HomeActions
import org.medleakcheck.record.ui.screens.home.HomeContent
import org.medleakcheck.record.ui.screens.home.HomeUiState
import org.medleakcheck.record.ui.screens.login.LoginContent
import org.medleakcheck.record.ui.screens.login.LoginUiState
import org.medleakcheck.record.ui.screens.main.StudyRisk
import org.medleakcheck.record.ui.screens.privacy.PrivacyContent
import org.medleakcheck.record.ui.screens.record.RecordContent
import org.medleakcheck.record.ui.screens.research.ConsentsContent
import org.medleakcheck.record.ui.screens.research.StudiesContent
import org.medleakcheck.record.ui.screens.research.StudyDetailContent
import org.medleakcheck.record.ui.theme.MedLeakCheckTheme

/**
 * Renders the main screens from the real sample JSON (docs/samples) with Paparazzi (no emulator needed).
 * Run via `SCREENSHOTS=1 ./build-apk.sh`; PNGs end up in docs/screenshots/.
 */
class ScreenshotTest {
    private companion object {
        // 412 x 1000 px at 160 dpi = 412 x 1000 dp rendered 1:1. Paparazzi scales every image down to at most
        // 1000 px, so this keeps text readable while showing about 1.5 phone screens per image.
        val Phone = DeviceConfig.PIXEL_5.copy(softButtons = false, screenWidth = 412, screenHeight = 1000, xdpi = 160, ydpi = 160, density = Density.MEDIUM)
    }

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = Phone,
        theme = "android:Theme.Material.Light.NoActionBar",
        showSystemUi = false,
    )

    private val diab = Samples.study("STUDY-DIAB")
    private val minimum: RiskEvaluation = Samples.evaluation
    private val allItems: RiskEvaluation = ApiJson.decodeFromString(Samples.text("evaluate_diab_lena_all"))

    private fun snap(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        paparazzi.snapshot(name) {
            MedLeakCheckTheme(darkTheme = dark, animationsEnabled = false) {
                Surface(color = MaterialTheme.colorScheme.background) { content() }
            }
        }
    }

    private fun flowState(step: Int, extra: List<String> = emptyList(), evaluation: RiskEvaluation = minimum): ConsentFlowState {
        var choices = ConsentSelections.initial(diab)
        extra.forEach { choices = ConsentSelections.setEnabled(diab, choices, it, true) }
        val request = ConsentSelections.toRequest(diab, choices)
        val ev = evaluation.copy(selections = request)
        return ConsentFlowState(
            study = Resource(diab),
            step = step,
            choices = choices,
            itemInfo = allItems.items.associateBy { it.category } + ev.items.associateBy { it.category },
            evaluation = ev,
        )
    }

    // ------------------------------------------------------------------------------ screens
    @Test fun login() {
        snap("login") { LoginContent(LoginUiState(personas = Resource(Samples.personas)), DEFAULT_SERVER_URL, { _, _ -> }, {}, {}) }
    }

    @Test fun home() {
        snap("home") {
            HomeContent(
                HomeUiState("Lena", Resource(Samples.exposure), Resource(Samples.alerts), Resource(Samples.studies), Resource(Samples.records)),
                HomeActions({}, {}, {}, {}, {}, {}),
            )
        }
    }

    @Test fun record() {
        snap("record") { RecordContent(Resource(Samples.records), {}, {}) }
    }

    @Test fun studies() {
        val risks = Samples.studies.associate { it.id to StudyRisk(0, Resource(minimum)) }
        snap("studies") { StudiesContent(Resource(Samples.studies), risks, 0, {}, {}, {}, {}) }
    }

    @Test fun studyDetail() {
        snap("study_detail") { StudyDetailContent(diab, StudyRisk(0, Resource(minimum)), null, {}, {}, {}) }
    }

    @Test fun consentStep1() {
        snap("consent_step1_choose") { ConsentFlowContent(flowState(0, extra = listOf("wearable_activity", "genetic")), ConsentFlowActions()) }
    }

    @Test fun consentStep2() {
        val state = flowState(1).copy(improvement = Improvement(100, 85))
        snap("consent_step2_risk") { ConsentFlowContent(state, ConsentFlowActions()) }
    }

    @Test fun consentStep2Page2() {
        snap("consent_step2_risk_p2") { ConsentFlowContent(flowState(1), ConsentFlowActions(), initialScrollIndex = 4) }
    }

    @Test fun consentStep2Page3() {
        snap("consent_step2_risk_p3") { ConsentFlowContent(flowState(1), ConsentFlowActions(), initialScrollIndex = 9) }
    }

    @Test fun consentStep1Page2() {
        snap("consent_step1_choose_p2") { ConsentFlowContent(flowState(0, extra = listOf("wearable_activity", "genetic")), ConsentFlowActions(), initialScrollIndex = 5) }
    }

    @Test fun consentStep3() {
        snap("consent_step3_decide") { ConsentFlowContent(flowState(2, extra = listOf("genetic")).copy(understood = true), ConsentFlowActions()) }
    }

    @Test fun myConsents() {
        snap("my_consents") { ConsentsContent(Resource(Samples.consents), emptySet(), {}, {}, {}) }
    }

    @Test fun privacy() {
        snap("privacy") { PrivacyContent(Resource(Samples.exposure), "INC-2025-04", {}) }
    }

    @Test fun privacyPage2() {
        snap("privacy_p2") { PrivacyContent(Resource(Samples.exposure), "INC-2025-04", {}, initialScrollIndex = 4) }
    }

    @Test fun privacyPage3() {
        snap("privacy_p3") { PrivacyContent(Resource(Samples.exposure), null, {}, initialScrollIndex = 8) }
    }

    @Test fun alerts() {
        snap("alerts") { AlertsContent(Resource(Samples.alerts), {}, {}, {}, {}) }
    }

    @Test fun consentStep2Dark() {
        snap("consent_step2_risk_dark", dark = true) { ConsentFlowContent(flowState(1), ConsentFlowActions()) }
    }

    @Test fun launcherIcon() {
        snap("launcher_icon") {
            Box(Modifier.size(216.dp).background(Color(0xFF00796B)), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, modifier = Modifier.fillMaxSize())
            }
        }
    }
}
