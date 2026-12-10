package dev.ridho.agdnsc.feature.parental

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.ridho.agdnsc.core.network.ApiResult
import dev.ridho.agdnsc.core.network.ErrorMapper
import dev.ridho.agdnsc.data.mapper.DnsSettingsPatch
import dev.ridho.agdnsc.di.AppContainer
import dev.ridho.agdnsc.domain.model.BlockedService
import dev.ridho.agdnsc.domain.model.ScheduleDay
import dev.ridho.agdnsc.domain.model.SchedulePeriod
import dev.ridho.agdnsc.domain.model.ScheduleTime
import dev.ridho.agdnsc.domain.model.SessionStatus
import dev.ridho.agdnsc.domain.model.WebService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

val WEEK_DAYS = listOf(
    "MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY"
)

data class ParentalUiState(
    val loading: Boolean = true,
    val serverId: String? = null,
    val parentalEnabled: Boolean = false,
    val blockedServices: List<BlockedService> = emptyList(),
    val services: List<WebService> = emptyList(),
    val schedule: List<ScheduleDay> = emptyList(),
    val query: String = "",
    val pendingServices: Set<String> = emptySet(),
    val pendingDays: Set<String> = emptySet(),
    val readOnly: Boolean = false,
    val error: String? = null,
    val catalogEmpty: Boolean = false
) {
    val blockedIds: Set<String>
        get() = blockedServices.filter { it.enabled }.map { it.id }.toSet()

    val visibleServices: List<WebService>
        get() {
            val needle = query.trim()
            if (needle.isEmpty()) return services
            return services.filter { it.name.contains(needle, ignoreCase = true) }
        }

    /** Jadwal selalu berisi 7 hari, urut Senin sampai Minggu. */
    val week: List<ScheduleDay>
        get() = WEEK_DAYS.map { day ->
            schedule.firstOrNull { it.dayOfWeek.equals(day, ignoreCase = true) }
                ?: ScheduleDay(day, emptyList())
        }
}

class ParentalViewModel(private val container: AppContainer) : ViewModel() {

    private val sessionRepo = container.sessionRepository
    private val serverRepo = container.serverRepository

    private val _state = MutableStateFlow(ParentalUiState())
    val state: StateFlow<ParentalUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(sessionRepo.activeServerId, sessionRepo.state) { id, session -> id to session }
                .collectLatest { (serverId, session) ->
                    _state.update {
                        it.copy(
                            serverId = serverId,
                            readOnly = session.data?.accessLevel?.canEdit == false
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
                it.copy(
                    loading = false,
                    parentalEnabled = result.data.parental.enabled,
                    blockedServices = result.data.parental.blockedServices,
                    schedule = result.data.parental.schedule,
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

        when (val catalog = serverRepo.listWebServices()) {
            is ApiResult.Success -> _state.update {
                it.copy(
                    services = catalog.data.sortedBy { service -> service.name.lowercase() },
                    catalogEmpty = catalog.data.isEmpty()
                )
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

    fun clearError() = _state.update { it.copy(error = null) }

    fun toggleService(id: String, enabled: Boolean) {
        val current = _state.value
        val serverId = current.serverId ?: return
        if (current.readOnly || id in current.pendingServices) return

        val previousIds = current.blockedIds
        val previousItems = current.blockedServices
        val ids = if (enabled) previousIds + id else previousIds - id
        val items = mergedServices(current.blockedServices, ids, id)

        _state.update {
            it.copy(
                blockedServices = items,
                pendingServices = it.pendingServices + id,
                error = null
            )
        }

        viewModelScope.launch {
            val patch = DnsSettingsPatch().blockedServices(items).build()
            when (val result = serverRepo.patchSettings(serverId, patch)) {
                is ApiResult.Success -> _state.update {
                    it.copy(pendingServices = it.pendingServices - id)
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        blockedServices = previousItems,
                        pendingServices = it.pendingServices - id,
                        error = ErrorMapper.userMessage(container.appContext, result.error)
                    )
                }
            }
        }
    }

    /** Mengganti periode satu hari, lalu mengirim seminggu penuh. */
    fun setDayPeriods(day: String, periods: List<SchedulePeriod>) {
        val current = _state.value
        val serverId = current.serverId ?: return
        if (current.readOnly || day in current.pendingDays) return

        val previous = current.week
        val week = previous.map { if (it.dayOfWeek == day) it.copy(periods = periods) else it }
        _state.update {
            it.copy(schedule = week, pendingDays = it.pendingDays + day, error = null)
        }

        viewModelScope.launch {
            val patch = DnsSettingsPatch().screenTimeSchedule(week).build()
            when (val result = serverRepo.patchSettings(serverId, patch)) {
                is ApiResult.Success -> _state.update {
                    it.copy(pendingDays = it.pendingDays - day)
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        schedule = previous,
                        pendingDays = it.pendingDays - day,
                        error = ErrorMapper.userMessage(container.appContext, result.error)
                    )
                }
            }
        }
    }

    fun toggleDay(day: String, enabled: Boolean) {
        val periods = if (enabled) {
            listOf(SchedulePeriod(ScheduleTime(0, 0), ScheduleTime(23, 59)))
        } else {
            emptyList()
        }
        setDayPeriods(day, periods)
    }

    private fun mergedServices(
        configured: List<BlockedService>,
        enabledIds: Set<String>,
        touched: String
    ): List<BlockedService> {
        val ids = linkedSetOf<String>()
        configured.forEach { ids += it.id }
        ids += enabledIds
        ids += touched
        return ids.map { BlockedService(it, it in enabledIds) }
    }
}
