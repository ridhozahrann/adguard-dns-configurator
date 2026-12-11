package dev.ridho.agdnsc.feature.parental

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.ui.components.Banner
import dev.ridho.agdnsc.ui.components.Divider
import dev.ridho.agdnsc.ui.components.SectionCard
import dev.ridho.agdnsc.ui.components.ToggleRow

/**
 * Kategori parental di luar daftar layanan. API v1 hanya mengirim id kategori, dan GET
 * settings belum mengembalikan statusnya untuk semua akun. Karena update array bersifat
 * replace, layar ini tidak menebak status: jika status tidak terbaca, editing dimatikan.
 */
@Composable
fun ParentalCategoriesScreen(
    viewModel: ParentalViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
                Spacer(Modifier.weight(1f))
                if (state.loading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                }
            }
            Text(
                stringResource(R.string.parental_categories_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                stringResource(R.string.parental_categories_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        val error = state.error
        if (error != null) {
            item {
                Column {
                    Banner(error, isError = true)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = viewModel::clearError) {
                            Text(stringResource(R.string.dismiss))
                        }
                    }
                }
            }
        }

        if (state.readOnly) item { Banner(stringResource(R.string.read_only)) }
        if (!state.parentalEnabled) item { Banner(stringResource(R.string.parental_off_banner)) }

        if (!state.categoriesSupported) {
            item {
                SectionCard(
                    title = stringResource(R.string.parental_categories_title),
                    subtitle = stringResource(R.string.parental_categories_unsupported_title)
                ) {
                    Text(
                        stringResource(R.string.parental_categories_unsupported_text),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (state.categoryCatalog.isNotEmpty()) {
                item {
                    SectionCard(
                        title = stringResource(R.string.parental_categories_available),
                        subtitle = stringResource(R.string.parental_categories_available_sub)
                    ) {
                        state.categoryCatalog.forEach { id ->
                            Text(
                                "• ${categoryLabel(id)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 3.dp)
                            )
                        }
                    }
                }
            }
            return@LazyColumn
        }

        item {
            SectionCard(
                title = stringResource(R.string.parental_categories_title),
                subtitle = stringResource(R.string.parental_categories_count, state.blockedCategoryIds.size)
            ) {
                state.visibleCategories.forEachIndexed { index, id ->
                    if (index > 0) Divider()
                    ToggleRow(
                        title = categoryLabel(id),
                        subtitle = null,
                        checked = id in state.blockedCategoryIds,
                        enabled = state.parentalEnabled && !state.readOnly,
                        pending = id in state.pendingCategories,
                        onCheckedChange = { enabled -> viewModel.toggleCategory(id, enabled) }
                    )
                }
            }
        }
    }
}

@Composable
private fun categoryLabel(id: String): String {
    val res = categoryLabelRes(id)
    return if (res != null) {
        stringResource(res)
    } else {
        id.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
}

private fun categoryLabelRes(id: String): Int? = when (id.lowercase()) {
    "adult" -> R.string.category_adult
    "anon" -> R.string.category_anon
    "audio" -> R.string.category_audio
    "bank" -> R.string.category_bank
    "blog" -> R.string.category_blog
    "comm" -> R.string.category_comm
    "dating" -> R.string.category_dating
    "drugs" -> R.string.category_drugs
    "email" -> R.string.category_email
    "finance" -> R.string.category_finance
    "forum" -> R.string.category_forum
    "gambling" -> R.string.category_gambling
    "games" -> R.string.category_games
    "job" -> R.string.category_job
    "news" -> R.string.category_news
    "payment" -> R.string.category_payment
    "profanity" -> R.string.category_profanity
    "religion" -> R.string.category_religion
    "search" -> R.string.category_search
    "social" -> R.string.category_social
    "software" -> R.string.category_software
    "store" -> R.string.category_store
    "video" -> R.string.category_video
    "violence" -> R.string.category_violence
    "weapons" -> R.string.category_weapons
    else -> null
}
