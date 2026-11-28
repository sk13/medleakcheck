package org.medleakcheck.record.ui.components

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.medleakcheck.record.R

/**
 * Screen frame used by every screen. Inside the main navigation (with the bottom bar) the bottom inset is
 * owned by the bar, so [hasBottomBar] switches the Scaffold's own bottom inset off.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenScaffold(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    hasBottomBar: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit,
) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = if (hasBottomBar) WindowInsets(0, 0, 0, 0) else ScaffoldInsets,
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    }
                },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = bottomBar,
        content = content,
    )
}

private val ScaffoldInsets: WindowInsets
    @Composable get() = androidx.compose.material3.ScaffoldDefaults.contentWindowInsets

/** Bell with unread badge, refresh and settings: the actions of every main screen. */
@Composable
fun MainActions(
    unreadAlerts: Int,
    refreshing: Boolean,
    onAlerts: () -> Unit,
    onRefresh: () -> Unit,
    onSettings: () -> Unit,
) {
    val bellDescription = if (unreadAlerts > 0) {
        pluralStringResource(R.plurals.alerts_unread_description, unreadAlerts, unreadAlerts)
    } else {
        stringResource(R.string.alerts)
    }
    IconButton(onClick = onAlerts) {
        BadgedBox(
            badge = {
                if (unreadAlerts > 0) Badge { Text(if (unreadAlerts > 9) "9+" else unreadAlerts.toString()) }
            },
            modifier = Modifier.semantics { contentDescription = bellDescription },
        ) {
            Icon(Icons.Filled.Notifications, contentDescription = null)
        }
    }
    IconButton(onClick = onRefresh, enabled = !refreshing) {
        if (refreshing) {
            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
        } else {
            Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.refresh))
        }
    }
    IconButton(onClick = onSettings) {
        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings))
    }
}
