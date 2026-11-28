package org.medleakcheck.record.ui.screens.research

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.medleakcheck.record.R
import org.medleakcheck.record.ui.screens.main.MainViewModel

const val TAB_STUDIES = 0
const val TAB_CONSENTS = 1

/** Research tab with two sub-tabs: studies (with personalised risk) and my consents. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResearchScreen(vm: MainViewModel, initialTab: Int, onStudy: (String) -> Unit) {
    var tab by rememberSaveable(initialTab) { mutableIntStateOf(initialTab) }
    Column(Modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = tab) {
            Tab(selected = tab == TAB_STUDIES, onClick = { tab = TAB_STUDIES }, text = { Text(stringResource(R.string.tab_studies)) })
            Tab(selected = tab == TAB_CONSENTS, onClick = { tab = TAB_CONSENTS }, text = { Text(stringResource(R.string.tab_consents)) })
        }
        if (tab == TAB_STUDIES) StudiesTab(vm, onStudy) else ConsentsTab(vm, onStudy)
    }
}
