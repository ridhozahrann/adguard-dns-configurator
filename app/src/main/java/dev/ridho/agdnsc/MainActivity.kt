package dev.ridho.agdnsc

import android.app.Activity
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.ridho.agdnsc.di.AppContainer
import dev.ridho.agdnsc.domain.model.SessionStatus
import dev.ridho.agdnsc.domain.model.ThemeMode
import dev.ridho.agdnsc.feature.onboarding.OnboardingScreen
import dev.ridho.agdnsc.feature.session.SessionViewModel
import androidx.compose.ui.platform.LocalContext
import dev.ridho.agdnsc.feature.shell.AppShell
import dev.ridho.agdnsc.ui.theme.AdgnscTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val container = (application as App).container

        setContent {
            val themeMode by container.themeMode.collectAsStateWithLifecycle()
            AdgnscTheme(
                darkTheme = when (themeMode) {
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                    ThemeMode.SYSTEM -> isSystemInDarkTheme()
                }
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppRoot(container)
                }
            }
        }
    }
}

@Composable
private fun AppRoot(container: AppContainer) {
    val context = LocalContext.current
    val biometric by container.biometricLock.collectAsStateWithLifecycle()
    var unlocked by rememberSaveable { mutableStateOf(!container.prefs.biometricLock) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) unlocked = true
    }

    LaunchedEffect(biometric) {
        if (biometric && !unlocked) {
            val km = context.getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
            val intent = km.createConfirmDeviceCredentialIntent(
                context.getString(R.string.biometric_prompt_title),
                context.getString(R.string.biometric_prompt_text)
            )
            if (intent == null) {
                container.setBiometricLock(false)
                unlocked = true
            } else {
                launcher.launch(intent)
            }
        } else if (!biometric) {
            unlocked = true
        }
    }

    if (!unlocked) {
        LoadingScreen()
        return
    }

    val sessionViewModel: SessionViewModel = viewModel(
        factory = viewModelFactory {
            initializer { SessionViewModel(container) }
        }
    )
    val state by sessionViewModel.state.collectAsStateWithLifecycle()

    when (state.status) {
        SessionStatus.LOADING -> LoadingScreen()
        SessionStatus.SIGNED_OUT -> OnboardingScreen(
            viewModel = sessionViewModel,
            initialError = state.error
        )
        SessionStatus.SIGNED_IN -> AppShell(
            container = container,
            sessionViewModel = sessionViewModel
        )
    }
}

@Composable
private fun LoadingScreen() {
    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator(modifier = Modifier.size(32.dp))
            Text(
                stringResource(R.string.main_loading_account),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 12.dp)
            )
        }
    }
}
