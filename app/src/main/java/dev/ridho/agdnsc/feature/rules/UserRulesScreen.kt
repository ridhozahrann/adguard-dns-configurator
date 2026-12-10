package dev.ridho.agdnsc.feature.rules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.ui.components.Banner

@Composable
fun UserRulesScreen(
    viewModel: UserRulesViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
            Spacer(Modifier.weight(1f))
            if (state.pending || state.loading) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        }

        Text(
            stringResource(R.string.user_rules_screen_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            stringResource(R.string.user_rules_screen_subtitle, state.rules.size, MAX_RULES),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(12.dp))

        val error = state.error
        if (error != null) {
            Banner(error, isError = true)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = viewModel::clearError) { Text(stringResource(R.string.dismiss)) }
                TextButton(onClick = viewModel::refresh) { Text(stringResource(R.string.refresh)) }
            }
            Spacer(Modifier.height(8.dp))
        }

        if (!state.rulesEnabled) {
            Banner(stringResource(R.string.user_rules_off_banner))
            Spacer(Modifier.height(8.dp))
        }
        if (state.readOnly) {
            Banner(stringResource(R.string.read_only))
            Spacer(Modifier.height(8.dp))
        }

        OutlinedTextField(
            value = state.draft,
            onValueChange = viewModel::setDraft,
            label = { Text(stringResource(R.string.user_rules_hint)) },
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            minLines = 12,
            isError = state.invalidLine != null,
            enabled = !state.readOnly,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(8.dp))

        when {
            state.invalidLine != null -> Text(
                stringResource(R.string.user_rules_invalid_line, state.invalidLine ?: 0),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
            state.rules.size > MAX_RULES -> Text(
                stringResource(R.string.user_rules_too_many, state.rules.size, MAX_RULES),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
            state.message != null -> Text(
                stringResource(R.string.user_rules_saved),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
            else -> Text(
                stringResource(R.string.user_rules_format_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Button(
                onClick = viewModel::save,
                enabled = state.canSave && !state.pending && !state.readOnly
            ) {
                Text(stringResource(R.string.save))
            }
        }
    }
}
