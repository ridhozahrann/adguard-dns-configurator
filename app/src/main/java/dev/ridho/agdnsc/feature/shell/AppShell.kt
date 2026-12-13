package dev.ridho.agdnsc.feature.shell

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import dev.ridho.agdnsc.feature.access.AccessSettingsScreen
import dev.ridho.agdnsc.feature.access.AccessSettingsViewModel
import dev.ridho.agdnsc.feature.backup.BackupViewModel
import dev.ridho.agdnsc.feature.devices.DevicesScreen
import dev.ridho.agdnsc.feature.devices.DevicesViewModel
import dev.ridho.agdnsc.feature.filters.FilterListsScreen
import dev.ridho.agdnsc.feature.filters.FilterListsViewModel
import dev.ridho.agdnsc.feature.home.HomeScreen
import dev.ridho.agdnsc.feature.home.HomeViewModel
import dev.ridho.agdnsc.feature.parental.ParentalCategoriesScreen
import dev.ridho.agdnsc.feature.parental.ParentalScheduleScreen
import dev.ridho.agdnsc.feature.parental.ParentalServicesScreen
import dev.ridho.agdnsc.feature.parental.ParentalViewModel
import dev.ridho.agdnsc.feature.presets.PresetsScreen
import dev.ridho.agdnsc.feature.presets.PresetsViewModel
import dev.ridho.agdnsc.feature.querylog.QueryLogScreen
import dev.ridho.agdnsc.feature.querylog.QueryLogViewModel
import dev.ridho.agdnsc.feature.rules.UserRulesScreen
import dev.ridho.agdnsc.feature.rules.UserRulesViewModel
import dev.ridho.agdnsc.feature.session.SessionViewModel
import dev.ridho.agdnsc.feature.settings.SettingsScreen
import dev.ridho.agdnsc.feature.settings.SettingsViewModel
import dev.ridho.agdnsc.feature.settingsapp.AppSettingsScreen
import dev.ridho.agdnsc.feature.settingsapp.AppSettingsViewModel
import dev.ridho.agdnsc.feature.stats.StatsScreen
import dev.ridho.agdnsc.feature.stats.StatsViewModel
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
    var homePage by rememberSaveable { mutableStateOf(HomePage.MAIN) }
    var logsPage by rememberSaveable { mutableStateOf(LogsPage.LOG) }
    var rulesTab by rememberSaveable { mutableStateOf(RulesTabPage.USER_RULES) }
    var settingsPage by rememberSaveable { mutableStateOf(SettingsPage.SERVER) }
    var switcherOpen by remember { mutableStateOf(false) }
    var readOnlyDismissed by rememberSaveable { mutableStateOf(false) }
    var managerOpen by remember { mutableStateOf(false) }
    var compareOpen by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val undoLabel = stringResource(R.string.undo)

    BackHandler(
        enabled = compareOpen || managerOpen || switcherOpen ||
            homePage != HomePage.MAIN || logsPage != LogsPage.LOG ||
            settingsPage != SettingsPage.SERVER || tab != 0
    ) {
        when {
            compareOpen -> compareOpen = false
            managerOpen -> managerOpen = false
            switcherOpen -> switcherOpen = false
            tab == 0 && homePage != HomePage.MAIN -> homePage = HomePage.MAIN
            tab == 1 && logsPage != LogsPage.LOG -> logsPage = LogsPage.LOG
            tab == 3 && settingsPage != SettingsPage.SERVER -> settingsPage = SettingsPage.SERVER
            else -> {
                tab = 0
                homePage = HomePage.MAIN
                logsPage = LogsPage.LOG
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
                    },
                    icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_home), maxLines = 1) }
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = {
                        tab = 1
                        logsPage = LogsPage.LOG
                    },
                    icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_logs), maxLines = 1) }
                )
                NavigationBarItem(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    icon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_rules), maxLines = 1) }
                )
                NavigationBarItem(
                    selected = tab == 3,
                    onClick = {
                        tab = 3
                        settingsPage = SettingsPage.SERVER
                    },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_settings), maxLines = 1) }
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
                        .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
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

                    IconButton(onClick = {
                        tab = 3
                        settingsPage = SettingsPage.APP
                    }) {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = stringResource(R.string.nav_app)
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
                        queryLogViewModel = queryLogViewModel,
                        onOpenStats = {
                            tab = 1
                            logsPage = LogsPage.STATS
                        },
                        onOpenQueryLog = {
                            tab = 1
                            logsPage = LogsPage.LOG
                        },
                        onOpenDevices = { homePage = HomePage.DEVICES },
                        onOpenPresets = { homePage = HomePage.PRESETS },
                        onOpenFilters = {
                            tab = 2
                            rulesTab = RulesTabPage.FILTERS
                        },
                        onOpenUserRules = {
                            tab = 2
                            rulesTab = RulesTabPage.USER_RULES
                        },
                        onManageServers = { managerOpen = true },
                        onNotify = notifyAction,
                        modifier = Modifier.weight(1f)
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
                            tab = 2
                            rulesTab = RulesTabPage.FILTERS
                        },
                        modifier = Modifier.weight(1f),
                        onMessage = notify
                    )
                }

                1 -> when (logsPage) {
                    LogsPage.LOG -> QueryLogScreen(
                        viewModel = queryLogViewModel,
                        onBack = null,
                        onOpenStats = { logsPage = LogsPage.STATS },
                        modifier = Modifier.weight(1f),
                        onMessage = notify
                    )
                    LogsPage.STATS -> StatsScreen(
                        viewModel = statsViewModel,
                        onBack = { logsPage = LogsPage.LOG },
                        onOpenDomain = { domain ->
                            queryLogViewModel.setFilter(domain)
                            logsPage = LogsPage.LOG
                        },
                        modifier = Modifier.weight(1f),
                        onMessage = notify
                    )
                }

                2 -> Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = rulesTab == RulesTabPage.USER_RULES,
                            onClick = { rulesTab = RulesTabPage.USER_RULES },
                            label = { Text(stringResource(R.string.user_rules_title)) }
                        )
                        FilterChip(
                            selected = rulesTab == RulesTabPage.FILTERS,
                            onClick = { rulesTab = RulesTabPage.FILTERS },
                            label = { Text(stringResource(R.string.filter_lists_title)) }
                        )
                    }
                    when (rulesTab) {
                        RulesTabPage.USER_RULES -> UserRulesScreen(
                            viewModel = userRulesViewModel,
                            onBack = null,
                            modifier = Modifier.weight(1f),
                            onMessage = notify
                        )
                        RulesTabPage.FILTERS -> FilterListsScreen(
                            viewModel = filterListsViewModel,
                            onBack = null,
                            modifier = Modifier.weight(1f),
                            onMessage = notify
                        )
                    }
                }

                else -> when (settingsPage) {
                    SettingsPage.SERVER -> SettingsScreen(
                        viewModel = settingsViewModel,
                        onOpenFilters = {
                            tab = 2
                            rulesTab = RulesTabPage.FILTERS
                        },
                        onOpenRules = {
                            tab = 2
                            rulesTab = RulesTabPage.USER_RULES
                        },
                        onOpenServices = { settingsPage = SettingsPage.SERVICES },
                        onOpenSchedule = { settingsPage = SettingsPage.SCHEDULE },
                        onOpenCategories = { settingsPage = SettingsPage.CATEGORIES },
                        onOpenAccess = { settingsPage = SettingsPage.ACCESS },
                        onOpenAppSettings = { settingsPage = SettingsPage.APP },
                        onMessage = { message -> notifyAction(message, null) },
                        modifier = Modifier.weight(1f)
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
                    SettingsPage.APP -> AppSettingsScreen(
                        viewModel = appSettingsViewModel,
                        backupViewModel = backupViewModel,
                        onSignOut = { sessionViewModel.signOut() },
                        onCompareServers = if (servers.size >= 2) {
                            { compareOpen = true }
                        } else null,
                        onBack = { settingsPage = SettingsPage.SERVER },
                        modifier = Modifier.weight(1f)
                    )
                }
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

    if (compareOpen) {
        ServerCompareDialog(
            servers = servers,
            container = container,
            onDismiss = { compareOpen = false }
        )
    }
}

private enum class SettingsPage { SERVER, SERVICES, SCHEDULE, CATEGORIES, ACCESS, APP }

private enum class HomePage { MAIN, DEVICES, PRESETS }

private enum class LogsPage { LOG, STATS }

private enum class RulesTabPage { USER_RULES, FILTERS }
