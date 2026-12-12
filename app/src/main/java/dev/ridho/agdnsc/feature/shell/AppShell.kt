package dev.ridho.agdnsc.feature.shell

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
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
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import dev.ridho.agdnsc.feature.backup.BackupViewModel
import dev.ridho.agdnsc.feature.access.AccessSettingsViewModel
import dev.ridho.agdnsc.feature.devices.DevicesScreen
import dev.ridho.agdnsc.feature.devices.DevicesViewModel
import dev.ridho.agdnsc.feature.home.HomeScreen
import dev.ridho.agdnsc.feature.home.HomeViewModel
import dev.ridho.agdnsc.feature.parental.ParentalCategoriesScreen
import dev.ridho.agdnsc.feature.parental.ParentalScheduleScreen
import dev.ridho.agdnsc.feature.presets.PresetsScreen
import dev.ridho.agdnsc.feature.presets.PresetsViewModel
import dev.ridho.agdnsc.feature.querylog.QueryLogScreen
import dev.ridho.agdnsc.feature.querylog.QueryLogViewModel
import dev.ridho.agdnsc.feature.parental.ParentalServicesScreen
import dev.ridho.agdnsc.feature.parental.ParentalViewModel
import dev.ridho.agdnsc.feature.rules.UserRulesScreen
import dev.ridho.agdnsc.feature.rules.UserRulesViewModel
import dev.ridho.agdnsc.feature.session.SessionViewModel
import dev.ridho.agdnsc.feature.settings.SettingsScreen
import dev.ridho.agdnsc.feature.stats.StatsScreen
import dev.ridho.agdnsc.feature.stats.StatsViewModel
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
    val statsViewModel: StatsViewModel = viewModel(
        key = "stats",
        factory = viewModelFactory { initializer { StatsViewModel(container) } }
    )
    val queryLogViewModel: QueryLogViewModel = viewModel(
        key = "query-log",
        factory = viewModelFactory { initializer { QueryLogViewModel(container) } }
    )
    val devicesViewModel: DevicesViewModel = viewModel(
        key = "devices",
        factory = viewModelFactory { initializer { DevicesViewModel(container) } }
    )
    val presetsViewModel: PresetsViewModel = viewModel(
        key = "presets",
        factory = viewModelFactory { initializer { PresetsViewModel(container) } }
    )
    val backupViewModel: BackupViewModel = viewModel(
        key = "backup",
        factory = viewModelFactory { initializer { BackupViewModel(container) } }
    )

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var settingsPage by rememberSaveable { mutableStateOf(SettingsPage.SERVER) }
    var homePage by rememberSaveable { mutableStateOf(HomePage.MAIN) }
    var switcherOpen by remember { mutableStateOf(false) }
    var readOnlyDismissed by rememberSaveable { mutableStateOf(false) }
    var managerOpen by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val undoLabel = stringResource(R.string.undo)

    BackHandler(
        enabled = managerOpen || switcherOpen ||
            homePage != HomePage.MAIN || settingsPage != SettingsPage.SERVER || tab != 0
    ) {
        when {
            managerOpen -> managerOpen = false
            switcherOpen -> switcherOpen = false
            tab == 0 && homePage != HomePage.MAIN -> homePage = HomePage.MAIN
            tab == 1 && settingsPage != SettingsPage.SERVER -> settingsPage = SettingsPage.SERVER
            else -> {
                // Kembali ke root dengan bersih, termasuk saat nested page
                // tertinggal dari tab lain.
                tab = 0
                homePage = HomePage.MAIN
                settingsPage = SettingsPage.SERVER
            }
        }
    }

    LaunchedEffect(tab, homePage) {
        if (tab == 0 && homePage == HomePage.MAIN) homeViewModel.refreshIfStale()
    }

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
    val notify: (String) -> Unit = { message -> notifyAction(message, null) }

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
                    onClick = {
                        tab = 0
                        homePage = HomePage.MAIN
                        settingsPage = SettingsPage.SERVER
                    },
                    icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_home)) }
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = {
                        tab = 1
                        homePage = HomePage.MAIN
                        settingsPage = SettingsPage.SERVER
                    },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_settings)) }
                )
                NavigationBarItem(
                    selected = tab == 2,
                    onClick = {
                        tab = 2
                        homePage = HomePage.MAIN
                        settingsPage = SettingsPage.SERVER
                    },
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
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(enabled = !action.busy) { switcherOpen = true }
                    ) {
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
                    ) {
                        Text(stringResource(R.string.switch_server))
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = null
                        )
                    }
                }
            }

            if (readOnly && !readOnlyDismissed) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Banner(
                        stringResource(R.string.read_only_account),
                        onDismiss = { readOnlyDismissed = true }
                    )
                }
            }

            when (tab) {
                0 -> when (homePage) {
                    HomePage.MAIN -> HomeScreen(
                        viewModel = homeViewModel,
                        onOpenStats = { homePage = HomePage.STATS },
                        onOpenQueryLog = { homePage = HomePage.LOG },
                        onOpenDevices = { homePage = HomePage.DEVICES },
                        onOpenPresets = { homePage = HomePage.PRESETS },
                        onOpenFilters = {
                            tab = 1
                            settingsPage = SettingsPage.FILTERS
                        },
                        onOpenUserRules = {
                            tab = 1
                            settingsPage = SettingsPage.RULES
                        },
                        onManageServers = { managerOpen = true },
                        onNotify = notifyAction,
                        modifier = Modifier.weight(1f)
                    )
                    HomePage.STATS -> StatsScreen(
                        viewModel = statsViewModel,
                        onBack = { homePage = HomePage.MAIN },
                        onOpenDomain = { domain ->
                            queryLogViewModel.setFilter(domain)
                            homePage = HomePage.LOG
                        },
                        modifier = Modifier.weight(1f),
                        onMessage = notify
                    )
                    HomePage.LOG -> QueryLogScreen(
                        viewModel = queryLogViewModel,
                        onBack = { homePage = HomePage.MAIN },
                        modifier = Modifier.weight(1f),
                        onMessage = notify
                    )
                    HomePage.DEVICES -> DevicesScreen(
                        viewModel = devicesViewModel,
                        onBack = { homePage = HomePage.MAIN },
                        modifier = Modifier.weight(1f),
                        onMessage = notify
                    )
                    HomePage.PRESETS -> PresetsScreen(
                        viewModel = presetsViewModel,
                        onBack = { homePage = HomePage.MAIN },
                        onOpenFilters = {
                            homePage = HomePage.MAIN
                            tab = 1
                            settingsPage = SettingsPage.FILTERS
                        },
                        modifier = Modifier.weight(1f),
                        onMessage = notify
                    )
                }
                1 -> when (settingsPage) {
                    SettingsPage.SERVER -> SettingsScreen(
                        viewModel = settingsViewModel,
                        onOpenFilters = { settingsPage = SettingsPage.FILTERS },
                        onOpenRules = { settingsPage = SettingsPage.RULES },
                        onOpenServices = { settingsPage = SettingsPage.SERVICES },
                        onOpenSchedule = { settingsPage = SettingsPage.SCHEDULE },
                        onOpenCategories = { settingsPage = SettingsPage.CATEGORIES },
                        onOpenAccess = { settingsPage = SettingsPage.ACCESS },
                        onOpenAppSettings = { tab = 2 },
                        onMessage = { message -> notifyAction(message, null) },
                        modifier = Modifier.weight(1f)
                    )
                    SettingsPage.FILTERS -> FilterListsScreen(
                        viewModel = filterListsViewModel,
                        onBack = { settingsPage = SettingsPage.SERVER },
                        modifier = Modifier.weight(1f),
                        onMessage = notify
                    )
                    SettingsPage.RULES -> UserRulesScreen(
                        viewModel = userRulesViewModel,
                        onBack = { settingsPage = SettingsPage.SERVER },
                        modifier = Modifier.weight(1f),
                        onMessage = notify
                    )
                    SettingsPage.SERVICES -> ParentalServicesScreen(
                        viewModel = parentalViewModel,
                        onBack = { settingsPage = SettingsPage.SERVER },
                        modifier = Modifier.weight(1f),
                        onMessage = notify
                    )
                    SettingsPage.SCHEDULE -> ParentalScheduleScreen(
                        viewModel = parentalViewModel,
                        onBack = { settingsPage = SettingsPage.SERVER },
                        modifier = Modifier.weight(1f),
                        onMessage = notify
                    )
                    SettingsPage.CATEGORIES -> ParentalCategoriesScreen(
                        viewModel = parentalViewModel,
                        onBack = { settingsPage = SettingsPage.SERVER },
                        modifier = Modifier.weight(1f),
                        onMessage = notify
                    )
                    SettingsPage.ACCESS -> AccessSettingsScreen(
                        viewModel = accessViewModel,
                        onBack = { settingsPage = SettingsPage.SERVER },
                        modifier = Modifier.weight(1f),
                        onMessage = notify
                    )
                }
                else -> AppSettingsScreen(
                    viewModel = appSettingsViewModel,
                    backupViewModel = backupViewModel,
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
            onDelete = { id -> sessionViewModel.deleteServer(id) },
            onDuplicate = { id -> sessionViewModel.duplicateServer(id) }
        )
    }
}

/** Halaman di dalam tab Settings. */
private enum class SettingsPage { SERVER, FILTERS, RULES, SERVICES, SCHEDULE, CATEGORIES, ACCESS }

/** Halaman di dalam tab Home. */
private enum class HomePage { MAIN, STATS, LOG, DEVICES, PRESETS }
