package dev.ridho.agdnsc.feature.filters

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.ridho.agdnsc.core.network.ApiResult
import dev.ridho.agdnsc.core.network.ErrorMapper
import dev.ridho.agdnsc.data.mapper.DnsSettingsPatch
import dev.ridho.agdnsc.di.AppContainer
import dev.ridho.agdnsc.domain.model.FilterItem
import dev.ridho.agdnsc.domain.model.FilterList
import dev.ridho.agdnsc.domain.model.FilterListType
import dev.ridho.agdnsc.domain.model.LicenseType
import dev.ridho.agdnsc.domain.model.SessionStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class FilterTypeTab { ALL, INTERNAL, CUSTOM }

/** Satu kelompok filter untuk satu kategori; filter tanpa kategori masuk grup `category == null`. */
data class FilterGroup(
    val key: String,
    val category: String?,
    val filters: List<FilterList>,
    val enabledCount: Int
)

data class FilterListsUiState(
    val loading: Boolean = true,
    val serverId: String? = null,
    val globalEnabled: Boolean = false,
    val allFilters: List<FilterList> = emptyList(),
    val enabledIds: Set<String> = emptySet(),
    val configured: List<FilterItem> = emptyList(),
    val query: String = "",
    val typeFilter: FilterTypeTab = FilterTypeTab.ALL,
    val licenseType: LicenseType = LicenseType.UNKNOWN,
    val pending: Set<String> = emptySet(),
    val readOnly: Boolean = false,
    val error: String? = null
) {
    val activeCount: Int get() = enabledIds.size

    val customCount: Int get() = allFilters.count { it.type == FilterListType.CUSTOM }

    val activeRulesCount: Int
        get() = allFilters.asSequence()
            .filter { it.id in enabledIds }
            .sumOf { it.rulesCount }

    val tierRuleThreshold: Int
        get() = if (licenseType == LicenseType.STARTER) 100_000 else 300_000

    val categories: List<String>
        get() = allFilters.flatMap { it.categories }.distinct().sorted()

    /** True bila ada kriteria pencarian atau tipe yang sedang dipakai. */
    val hasActiveCriteria: Boolean
        get() = query.isNotBlank() || typeFilter != FilterTypeTab.ALL

    val visibleFilters: List<FilterList>
        get() {
            val needle = query.trim()
            return allFilters.filter { filter ->
                val matchesType = when (typeFilter) {
                    FilterTypeTab.ALL -> true
                    FilterTypeTab.INTERNAL -> filter.type == FilterListType.INTERNAL
                    FilterTypeTab.CUSTOM -> filter.type == FilterListType.CUSTOM
                }
                val matchesQuery = needle.isEmpty() ||
                    filter.name.contains(needle, ignoreCase = true) ||
                    filter.description?.contains(needle, ignoreCase = true) == true ||
                    filter.categories.any { it.contains(needle, ignoreCase = true) }
                matchesType && matchesQuery
            }
        }

    /**
     * Filter yang lolos kriteria, dikelompokkan per kategori pertama.
     * Filter tanpa kategori masuk grup terakhir. Urutan grup mengikuti nama kategori.
     */
    val groups: List<FilterGroup>
        get() {
            val visible = visibleFilters
            if (visible.isEmpty()) return emptyList()
            val byCategory = visible.groupBy { it.categories.firstOrNull() }
            val named: List<String?> = byCategory.keys.filterNotNull().sorted()
            val keys: List<String?> = if (byCategory.containsKey(null)) named + null else named
            return keys.map { category ->
                val items = byCategory[category].orEmpty()
                FilterGroup(
                    key = category ?: UNCATEGORIZED_KEY,
                    category = category,
                    filters = items,
                    enabledCount = items.count { it.id in enabledIds }
                )
            }
        }

    companion object {
        const val UNCATEGORIZED_KEY = "__uncategorized__"
    }
}

/**
 * Katalog filter akun + status aktif per server.
 *
 * Toggle memakai PUT parsial dengan seluruh array `filter_list`, karena API memperlakukan
 * array sebagai replace. Filter lain yang sudah aktif ikut dikirim agar tidak mati.
 */
class FilterListsViewModel(private val container: AppContainer) : ViewModel() {

    private val sessionRepo = container.sessionRepository
    private val serverRepo = container.serverRepository

    private val _state = MutableStateFlow(FilterListsUiState())
    val state: StateFlow<FilterListsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(sessionRepo.activeServerId, sessionRepo.state) { id, session -> id to session }
                .collectLatest { (serverId, session) ->
                    _state.update {
                        it.copy(
                            serverId = serverId,
                            readOnly = session.data?.accessLevel?.canEdit == false,
                            licenseType = session.data?.license?.type ?: LicenseType.UNKNOWN
                        )
                    }
                    if (session.status == SessionStatus.SIGNED_IN && serverId != null) {
                        load(serverId)
                    }
                }
        }
    }

    private suspend fun load(serverId: String) {
        _state.update { it.copy(loading = true) }

        when (val result = serverRepo.fetchSettings(serverId)) {
            is ApiResult.Success -> _state.update {
                val filters = result.data.filterLists.filters
                it.copy(
                    globalEnabled = result.data.filterLists.enabled,
                    configured = filters,
                    enabledIds = filters.filter { item -> item.enabled }.map { item -> item.filterId }.toSet(),
                    loading = false,
                    error = null
                )
            }
            is ApiResult.Failure -> {
                _state.update {
                    it.copy(
                        loading = false,
                        error = ErrorMapper.userMessage(container.appContext, result.error)
                    )
                }
                return
            }
        }

        when (val catalog = serverRepo.listFilterLists()) {
            is ApiResult.Success -> _state.update {
                it.copy(allFilters = catalog.data.sortedBy { filter -> filter.name.lowercase() })
            }
            is ApiResult.Failure -> _state.update {
                it.copy(error = ErrorMapper.userMessage(container.appContext, catalog.error))
            }
        }
    }

    fun refresh() {
        val serverId = _state.value.serverId ?: return
        viewModelScope.launch { load(serverId) }
    }

    fun setQuery(value: String) = _state.update { it.copy(query = value) }

    fun setTypeFilter(tab: FilterTypeTab) = _state.update { it.copy(typeFilter = tab) }

    /** Kosongkan semua kriteria filter (pencarian dan tipe). */
    fun resetFilters() = _state.update {
        it.copy(query = "", typeFilter = FilterTypeTab.ALL)
    }

    fun clearError() = _state.update { it.copy(error = null) }

    fun toggle(filterId: String, enabled: Boolean) {
        val current = _state.value
        val serverId = current.serverId ?: return
        if (current.readOnly || filterId in current.pending) return

        val previous = current.enabledIds
        val ids = if (enabled) previous + filterId else previous - filterId
        val items = mergedItems(current.configured, ids, filterId)

        _state.update {
            it.copy(enabledIds = ids, pending = it.pending + filterId, error = null)
        }

        viewModelScope.launch {
            val patch = DnsSettingsPatch().filterList(items).build()
            when (val result = serverRepo.patchSettings(serverId, patch)) {
                is ApiResult.Success -> _state.update {
                    it.copy(configured = items, pending = it.pending - filterId)
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        enabledIds = previous,
                        pending = it.pending - filterId,
                        error = ErrorMapper.userMessage(container.appContext, result.error)
                    )
                }
            }
        }
    }

    /**
     * Item yang dikirim: semua filter yang sudah dikenal server (agar tetap aktif) plus
     * filter yang baru disentuh. `enabled` mengikuti set terbaru.
     */
    private fun mergedItems(
        configured: List<FilterItem>,
        enabledIds: Set<String>,
        touched: String
    ): List<FilterItem> {
        val ids = linkedSetOf<String>()
        configured.forEach { ids += it.filterId }
        ids += enabledIds
        ids += touched
        return ids.map { FilterItem(it, it in enabledIds) }
    }
}
