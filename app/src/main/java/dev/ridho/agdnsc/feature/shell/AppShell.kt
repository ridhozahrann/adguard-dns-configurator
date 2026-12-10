package dev.ridho.agdnsc.feature.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.di.AppContainer
import dev.ridho.agdnsc.feature.filters.FilterListsScreen
import dev.ridho.agdnsc.feature.filters.FilterListsViewModel
import dev.ridho.agdnsc.feature.access.AccessSettingsScreen
import dev.ridho.agdnsc.feature.access.AccessSettingsViewModel
import dev.ridho.agdnsc.feature.home.HomeScreen
import dev.ridho.agdnsc.feature.home.HomeViewModel
import dev.ridho.agdnsc.feature.parental.ParentalScheduleScreen
import dev.ridho.agdnsc.feature.parental.ParentalServicesScreen
import dev.ridho.agdnsc.feature.parental.ParentalViewModel
import dev.ridho.agdnsc.feature.rules.UserRulesScreen
import dev.ridho.agdnsc.feature.rules.UserRulesViewModel
import dev.ridho.agdnsc.feature.session.SessionViewModel
import dev.ridho.agdnsc.feature.settings.SettingsScreen
import dev.ridho.agdnsc.feature.settings.SettingsViewModel
import dev.ridho.agdnsc.feature.settingsapp.AppSettingsScreen
import dev.ridho.agdnsc.feature.settingsapp.AppSettingsViewModel
import dev.ridho.agdnsc.ui.components.Banner
import kotlinx.coroutines.launch

@Composable
fun AppShell(
    container: AppContainer,
    sessionViewModel: SessionViewModel
) {
    val session by sessionViewModel.state.collectAsStateWithLifecycle()
    val servers by sessionViewModel.servers.collectAsStateWithLifecycle()
    val activeServerId by sessionViewModel.activeServerId.collectAsStateWithLifecycle()
    val action by sessionViewModel.action.collectAsStateWithLifecycle()

    val homeViewModel: HomeViewModel = viewModel(
        key = "home",
        factory = viewModelFactory { initializer { HomeViewModel(container) } }
    )
    val settingsViewModel: SettingsViewModel = viewModel(
        key = "settings",
        factory = viewModelFactory { initializer { SettingsViewModel(container) } }
    )
    val appSettingsViewModel: AppSettingsViewModel = viewModel(
        key = "app-settings",
        factory = viewModelFactory { initializer { AppSettingsViewModel(container) } }
    )
    val filterListsViewModel: FilterListsViewModel = viewModel(
        key = "filter-lists",
        factory = viewModelFactory { initializer { FilterListsViewModel(container) } }
    )
    val userRulesViewModel: UserRulesViewModel = viewModel(
        key = "user-rules",
        factory = viewModelFactory { initializer { UserRulesViewModel(container) } }
    )
    val parentalViewModel: ParentalViewModel = viewModel(
        key = "parental",
        factory = viewModelFactory { initializer { ParentalViewModel(container) } }
    )
    val accessViewModel: AccessSettingsViewModel = viewModel(
        key = "access",
        factory = viewModelFactory { initializer { AccessSettingsViewModel(container) } }
    )

    var tab by remember { mutableIntStateOf(0) }
    var settingsPage by remember { mutableStateOf(SettingsPage.SERVER) }
    var switcherOpen by remember { mutableStateOf(false) }
    var managerOpen by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val undoLabel = stringResource(R.string.undo)

    val activeServer = servers.firstOrNull { it.id == activeServerId }
    val data = session.data
    val readOnly = data?.accessLevel?.canEdit == false

    val notifyAction: (String, (() -> Unit)?) -> Unit = { message, undo ->
        scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = if (undo != null) undoLabel else null,
                withDismissAction = undo == null,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) undo?.invoke()
        }
    }

    LaunchedEffect(action.message, action.error) {
        val text = action.message ?: action.error ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(text)
        sessionViewModel.consumeAction()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_home)) }
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = {
                        tab = 1
                        settingsPage = SettingsPage.SERVER
                    },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_settings)) }
                )
                NavigationBarItem(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    icon = { Icon(Icons.Filled.Person, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_app)) }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Surface(tonalElevation = 2.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            activeServer?.name ?: stringResource(R.string.loading_server),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            buildString {
                                append(data?.license?.type?.name ?: "—")
                                data?.email?.let { append(" · "); append(it) }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    TextButton(
                        onClick = { switcherOpen = true },
                        enabled = !action.busy
                    ) { Text(stringResource(R.string.switch_server)) }
                }
            }

            if (readOnly) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Banner(stringResource(R.string.read_only_account))
                }
            }

            when (tab) {
                0 -> HomeScreen(
                    viewModel = homeViewModel,
                    onOpenSettings = { tab = 1 },
                    onNotify = notifyAction,
                    modifier = Modifier.weight(1f)
                )
                1 -> when (settingsPage) {
                    SettingsPage.SERVER -> SettingsScreen(
                        viewModel = settingsViewModel,
                        onOpenFilters = { settingsPage = SettingsPage.FILTERS },
                        onOpenRules = { settingsPage = SettingsPage.RULES },
                        onOpenServices = { settingsPage = SettingsPage.SERVICES },
                        onOpenSchedule = { settingsPage = SettingsPage.SCHEDULE },
                        onOpenAccess = { settingsPage = SettingsPage.ACCESS },
                        onMessage = { message -> notifyAction(message, null) },
                        modifier = Modifier.weight(1f)
                    )
                    SettingsPage.FILTERS -> FilterListsScreen(
                        viewModel = filterListsViewModel,
                        onBack = { settingsPage = SettingsPage.SERVER },
                        modifier = Modifier.weight(1f)
                    )
                    SettingsPage.RULES -> UserRulesScreen(
                        viewModel = userRulesViewModel,
                        onBack = { settingsPage = SettingsPage.SERVER },
                        modifier = Modifier.weight(1f)
                    )
                    SettingsPage.SERVICES -> ParentalServicesScreen(
                        viewModel = parentalViewModel,
                        onBack = { settingsPage = SettingsPage.SERVER },
                        modifier = Modifier.weight(1f)
                    )
                    SettingsPage.SCHEDULE -> ParentalScheduleScreen(
                        viewModel = parentalViewModel,
                        onBack = { settingsPage = SettingsPage.SERVER },
                        modifier = Modifier.weight(1f)
                    )
                    SettingsPage.ACCESS -> AccessSettingsScreen(
                        viewModel = accessViewModel,
                        onBack = { settingsPage = SettingsPage.SERVER },
                        modifier = Modifier.weight(1f)
                    )
                }
                else -> AppSettingsScreen(
                    viewModel = appSettingsViewModel,
                    onSignOut = { sessionViewModel.signOut() },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (switcherOpen) {
        ServerSwitcherSheet(
            servers = servers,
            activeServerId = activeServerId,
            onSelect = { sessionViewModel.selectServer(it) },
            onManage = {
                switcherOpen = false
                managerOpen = true
            },
            onRefresh = {
                sessionViewModel.refresh()
                switcherOpen = false
            },
            onDismiss = { switcherOpen = false }
        )
    }

    if (managerOpen) {
        ServerManagerDialog(
            servers = servers,
            activeServerId = activeServerId,
            readOnly = readOnly,
            busy = action.busy,
            onDismiss = { managerOpen = false },
            onSelect = { sessionViewModel.selectServer(it) },
            onRename = { id, name -> sessionViewModel.renameServer(id, name) },
            onCreate = { name -> sessionViewModel.createServer(name) },
            onDelete = { id -> sessionViewModel.deleteServer(id) }
        )
    }
}

/** Halaman di dalam tab Settings. */
private enum class SettingsPage { SERVER, FILTERS, RULES, SERVICES, SCHEDULE, ACCESS }
