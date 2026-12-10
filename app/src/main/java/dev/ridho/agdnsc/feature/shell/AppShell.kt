package dev.ridho.agdnsc.feature.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.ridho.agdnsc.di.AppContainer
import dev.ridho.agdnsc.feature.home.HomeScreen
import dev.ridho.agdnsc.feature.home.HomeViewModel
import dev.ridho.agdnsc.feature.session.SessionViewModel
import dev.ridho.agdnsc.feature.settings.SettingsScreen
import dev.ridho.agdnsc.feature.settings.SettingsViewModel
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

    var tab by remember { mutableIntStateOf(0) }
    var menuOpen by remember { mutableStateOf(false) }
    var managerOpen by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val activeServer = servers.firstOrNull { it.id == activeServerId }
    val data = session.data
    val readOnly = data?.accessLevel?.canEdit == false

    val notifyAction: (String, (() -> Unit)?) -> Unit = { message, undo ->
        scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = if (undo != null) "Undo" else null,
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
                    label = { Text("Home") }
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                    label = { Text("Settings") }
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
                            activeServer?.name ?: "Loading server...",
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

                    Box {
                        TextButton(
                            onClick = { menuOpen = true },
                            enabled = !action.busy
                        ) { Text("Switch") }
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false }
                        ) {
                            servers.forEach { server ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            buildString {
                                                if (server.id == activeServerId) append("✓ ")
                                                append(server.name)
                                                if (server.isDefault) append("  · default")
                                            }
                                        )
                                    },
                                    onClick = {
                                        sessionViewModel.selectServer(server.id)
                                        menuOpen = false
                                    }
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Manage servers…") },
                                onClick = {
                                    managerOpen = true
                                    menuOpen = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Refresh data") },
                                onClick = {
                                    sessionViewModel.refresh()
                                    menuOpen = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Sign out") },
                                onClick = {
                                    sessionViewModel.signOut()
                                    menuOpen = false
                                }
                            )
                        }
                    }
                }
            }

            if (readOnly) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Banner("Read-only account: settings cannot be changed.")
                }
            }

            if (tab == 0) {
                HomeScreen(
                    viewModel = homeViewModel,
                    onOpenSettings = { tab = 1 },
                    onNotify = notifyAction,
                    modifier = Modifier.weight(1f)
                )
            } else {
                SettingsScreen(
                    viewModel = settingsViewModel,
                    onMessage = { message -> notifyAction(message, null) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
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
