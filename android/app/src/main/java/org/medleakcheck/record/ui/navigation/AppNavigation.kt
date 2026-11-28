package org.medleakcheck.record.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.launch
import org.medleakcheck.record.AppContainer
import org.medleakcheck.record.R
import org.medleakcheck.record.data.model.AlertItem
import org.medleakcheck.record.domain.Alerts
import org.medleakcheck.record.ui.UiText
import org.medleakcheck.record.ui.components.MainActions
import org.medleakcheck.record.ui.components.ScreenScaffold
import org.medleakcheck.record.ui.screens.alerts.AlertsScreen
import org.medleakcheck.record.ui.screens.consent.ConsentFlowScreen
import org.medleakcheck.record.ui.screens.consent.ConsentFlowViewModel
import org.medleakcheck.record.ui.screens.home.HomeActions
import org.medleakcheck.record.ui.screens.home.HomeScreen
import org.medleakcheck.record.ui.screens.login.LoginScreen
import org.medleakcheck.record.ui.screens.login.LoginViewModel
import org.medleakcheck.record.ui.screens.main.MainViewModel
import org.medleakcheck.record.ui.screens.main.UiEvent
import org.medleakcheck.record.ui.screens.privacy.PrivacyScreen
import org.medleakcheck.record.ui.screens.record.CategoryScreen
import org.medleakcheck.record.ui.screens.record.RecordScreen
import org.medleakcheck.record.ui.screens.research.ResearchScreen
import org.medleakcheck.record.ui.screens.research.StudyDetailScreen
import org.medleakcheck.record.ui.screens.research.TAB_CONSENTS
import org.medleakcheck.record.ui.screens.research.TAB_STUDIES
import org.medleakcheck.record.ui.screens.settings.SettingsSheet

private class BottomTab(val route: String, val target: String, val labelRes: Int, val icon: ImageVector)

private val bottomTabs = listOf(
    BottomTab(Routes.HOME, Routes.HOME, R.string.nav_home, Icons.Filled.Home),
    BottomTab(Routes.RECORD, Routes.RECORD, R.string.nav_record, Icons.AutoMirrored.Filled.List),
    BottomTab(Routes.RESEARCH, Routes.research(), R.string.nav_research, Icons.Filled.Search),
    BottomTab(Routes.PRIVACY, Routes.privacy(), R.string.nav_privacy, Icons.Filled.Lock),
)

private fun NavController.navigateTopLevel(target: String) = navigate(target) {
    popUpTo(Routes.HOME) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

/** Root composable: session-driven navigation, bottom bar, snackbars, lifecycle-driven refresh and polling. */
@Composable
fun MedLeakCheckRoot(container: AppContainer) {
    val mainVm: MainViewModel = viewModel(factory = viewModelFactory { initializer { MainViewModel(container.repository, container.sessionStore) } })
    val session by mainVm.session.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentDestination = backStack?.destination
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val startDestination = remember { if (container.sessionStore.session.value != null) Routes.HOME else Routes.LOGIN }

    // Freshness: refresh when the app comes back, poll alerts/exposure/consents while it is in the foreground.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { mainVm.onResume() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { mainVm.onPause() }

    // Sign-in / sign-out (including the automatic sign-out on HTTP 401) drives the navigation.
    val signedIn = session != null
    LaunchedEffect(signedIn) {
        val route = navController.currentDestination?.route ?: return@LaunchedEffect
        if (!signedIn && route != Routes.LOGIN) {
            showSettings = false
            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true }; launchSingleTop = true }
        } else if (signedIn && route == Routes.LOGIN) {
            navController.navigate(Routes.HOME) { popUpTo(Routes.LOGIN) { inclusive = true } }
        }
    }

    // Snackbar for one-off events (new alerts while the app is open, withdrawn consent, ...).
    LaunchedEffect(mainVm) {
        mainVm.events.collect { event ->
            scope.launch {
                when (event) {
                    is UiEvent.Message -> snackbar.showSnackbar(event.text.asString(context))
                    is UiEvent.NewAlerts -> {
                        val text = if (event.count == 1) context.getString(R.string.snackbar_new_alert, event.firstTitle)
                        else context.resources.getQuantityString(R.plurals.snackbar_new_alerts, event.count, event.count)
                        val result = snackbar.showSnackbar(text, actionLabel = context.getString(R.string.view), duration = SnackbarDuration.Long)
                        if (result == SnackbarResult.ActionPerformed) navController.navigate(Routes.ALERTS) { launchSingleTop = true }
                    }
                }
            }
        }
    }

    val onAlert: (AlertItem) -> Unit = { alert ->
        mainVm.markAlertRead(alert)
        when (val target = Alerts.target(alert)) {
            is Alerts.Target.Incident -> navController.navigate(Routes.privacy(target.incidentId)) { popUpTo(Routes.HOME); launchSingleTop = true }
            Alerts.Target.Consents -> navController.navigate(Routes.research(Routes.TAB_CONSENTS)) { popUpTo(Routes.HOME); launchSingleTop = true }
        }
    }
    val openConsents: () -> Unit = {
        navController.navigate(Routes.research(Routes.TAB_CONSENTS)) { popUpTo(Routes.HOME); launchSingleTop = true }
    }

    val onMainRoute = currentDestination?.hierarchy?.any { d -> bottomTabs.any { it.route == d.route } } == true

    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            // Main screens: the bottom bar already clears the system navigation bar. Other screens (edge-to-edge) do not,
            // and the consent flow has its own bottom bar that the snackbar must not cover.
            val bottomInset = when {
                onMainRoute -> Modifier
                currentDestination?.route == Routes.CONSENT -> Modifier.navigationBarsPadding().padding(bottom = 72.dp)
                else -> Modifier.navigationBarsPadding()
            }
            SnackbarHost(snackbar, bottomInset)
        },
        bottomBar = {
            if (onMainRoute) {
                NavigationBar {
                    bottomTabs.forEach { tab ->
                        val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = { if (!selected) navController.navigateTopLevel(tab.target) },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(stringResource(tab.labelRes)) },
                        )
                    }
                }
            }
        },
    ) { outerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(outerPadding),
        ) {
            composable(Routes.LOGIN) {
                val vm: LoginViewModel = viewModel(factory = viewModelFactory { initializer { LoginViewModel(container.repository, container.sessionStore) } })
                LoginScreen(vm)
            }

            composable(Routes.HOME) {
                MainFrame(stringResource(R.string.app_name), mainVm, navController, onSettings = { showSettings = true }) {
                    HomeScreen(
                        mainVm,
                        HomeActions(
                            onPrivacy = { navController.navigateTopLevel(Routes.privacy()) },
                            onAlerts = { navController.navigate(Routes.ALERTS) },
                            onAlert = onAlert,
                            onStudies = { navController.navigateTopLevel(Routes.research()) },
                            onRecord = { navController.navigateTopLevel(Routes.RECORD) },
                            onRetryExposure = { mainVm.retryExposure() },
                        ),
                    )
                }
            }

            composable(Routes.RECORD) {
                MainFrame(stringResource(R.string.nav_record), mainVm, navController, onSettings = { showSettings = true }) {
                    RecordScreen(mainVm, onCategory = { navController.navigate(Routes.category(it)) })
                }
            }
            composable(Routes.CATEGORY, arguments = listOf(navArgument(Routes.ARG_CATEGORY) { type = NavType.StringType })) { entry ->
                CategoryScreen(mainVm, entry.arguments?.getString(Routes.ARG_CATEGORY).orEmpty(), onBack = { navController.popBackStack() })
            }

            composable(
                Routes.RESEARCH,
                arguments = listOf(navArgument(Routes.ARG_TAB) { type = NavType.StringType; defaultValue = Routes.TAB_STUDIES }),
            ) { entry ->
                val tab = if (entry.arguments?.getString(Routes.ARG_TAB) == Routes.TAB_CONSENTS) TAB_CONSENTS else TAB_STUDIES
                MainFrame(stringResource(R.string.nav_research), mainVm, navController, onSettings = { showSettings = true }) {
                    ResearchScreen(mainVm, initialTab = tab, onStudy = { navController.navigate(Routes.study(it)) })
                }
            }
            composable(Routes.STUDY, arguments = listOf(navArgument(Routes.ARG_STUDY) { type = NavType.StringType })) { entry ->
                val id = entry.arguments?.getString(Routes.ARG_STUDY).orEmpty()
                StudyDetailScreen(
                    mainVm, id,
                    onBack = { navController.popBackStack() },
                    onReview = { navController.navigate(Routes.consent(id)) },
                    onOpenConsents = openConsents,
                )
            }
            composable(Routes.CONSENT, arguments = listOf(navArgument(Routes.ARG_STUDY) { type = NavType.StringType })) { entry ->
                val id = entry.arguments?.getString(Routes.ARG_STUDY).orEmpty()
                // Scoped to this back stack entry: the state of the 3 steps survives rotation and step changes.
                val vm: ConsentFlowViewModel = viewModel(key = "consent-$id", factory = viewModelFactory { initializer { ConsentFlowViewModel(container.repository, id) } })
                ConsentFlowScreen(
                    vm, mainVm,
                    onExit = { navController.popBackStack() },
                    onFinish = { navController.popBackStack(Routes.RESEARCH, inclusive = false) },
                    onDecline = {
                        mainVm.postMessage(UiText.Res(R.string.declined_message))
                        navController.popBackStack()
                    },
                    onOpenConsents = openConsents,
                )
            }

            composable(
                Routes.PRIVACY,
                arguments = listOf(navArgument(Routes.ARG_INCIDENT) { type = NavType.StringType; nullable = true; defaultValue = null }),
            ) { entry ->
                MainFrame(stringResource(R.string.nav_privacy), mainVm, navController, onSettings = { showSettings = true }) {
                    PrivacyScreen(mainVm, focusIncident = entry.arguments?.getString(Routes.ARG_INCIDENT))
                }
            }
            composable(Routes.ALERTS) {
                AlertsScreen(mainVm, onBack = { navController.popBackStack() }, onAlert = onAlert)
            }
        }
    }

    if (showSettings && signedIn) {
        val serverUrl by mainVm.serverUrl.collectAsStateWithLifecycle()
        val basicAuth by mainVm.basicAuth.collectAsStateWithLifecycle()
        SettingsSheet(
            serverUrl = serverUrl,
            basicAuth = basicAuth,
            patientName = session?.name,
            onSaveServer = mainVm::setServer,
            onSignOut = mainVm::signOut,
            onDismiss = { showSettings = false },
        )
    }
}

/** Frame of the four main screens: top bar with bell badge, refresh and settings; the bottom bar lives in the root. */
@Composable
private fun MainFrame(
    title: String,
    vm: MainViewModel,
    navController: NavController,
    onSettings: () -> Unit,
    content: @Composable () -> Unit,
) {
    val alerts by vm.alerts.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    ScreenScaffold(
        title = title,
        hasBottomBar = true,
        actions = {
            MainActions(
                unreadAlerts = Alerts.unreadCount(alerts.data),
                refreshing = refreshing,
                onAlerts = { navController.navigate(Routes.ALERTS) { launchSingleTop = true } },
                onRefresh = vm::refresh,
                onSettings = onSettings,
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) { content() }
    }
}
