package org.medleakcheck.record.ui.navigation

import android.net.Uri

/** Navigation routes. Query arguments are optional so the bottom bar can navigate to the plain route. */
object Routes {
    const val LOGIN = "login"
    const val HOME = "home"
    const val RECORD = "record"
    const val CATEGORY = "record/{category}"
    const val RESEARCH = "research?tab={tab}"
    const val STUDY = "study/{studyId}"
    const val CONSENT = "consent/{studyId}"
    const val PRIVACY = "privacy?incident={incident}"
    const val ALERTS = "alerts"

    const val ARG_CATEGORY = "category"
    const val ARG_TAB = "tab"
    const val ARG_STUDY = "studyId"
    const val ARG_INCIDENT = "incident"

    const val TAB_STUDIES = "studies"
    const val TAB_CONSENTS = "consents"

    fun category(category: String) = "record/${Uri.encode(category)}"
    fun research(tab: String = TAB_STUDIES) = "research?tab=$tab"
    fun study(id: String) = "study/${Uri.encode(id)}"
    fun consent(id: String) = "consent/${Uri.encode(id)}"
    fun privacy(incidentId: String? = null) = if (incidentId.isNullOrEmpty()) "privacy" else "privacy?incident=${Uri.encode(incidentId)}"
}
