package dev.ridho.agdnsc.feature.parental

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.domain.model.ScheduleDay
import dev.ridho.agdnsc.domain.model.SchedulePeriod
import dev.ridho.agdnsc.domain.model.ScheduleTime
import dev.ridho.agdnsc.ui.components.Banner

@Composable
fun ParentalScheduleScreen(
    viewModel: ParentalViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<ScheduleDay?>(null) }

    editing?.let { day ->
        TimeRangeDialog(
            day = day,
            readOnly = state.readOnly,
            onDismiss = { editing = null },
            onConfirm = { periods ->
                viewModel.setDayPeriods(day.dayOfWeek, periods)
                editing = null
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
            Spacer(Modifier.weight(1f))
            if (state.loading) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        }

        Text(
            stringResource(R.string.screen_time_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            stringResource(R.string.screen_time_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(12.dp))

        val error = state.error
        if (error != null) {
            Banner(error, isError = true)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = viewModel::clearError) { Text(stringResource(R.string.dismiss)) }
                TextButton(onClick = viewModel::refresh) { Text(stringResource(R.string.refresh)) }
            }
            Spacer(Modifier.height(8.dp))
        }
        if (!state.parentalEnabled) {
            Banner(stringResource(R.string.parental_off_banner))
            Spacer(Modifier.height(8.dp))
        }
        if (state.readOnly) {
            Banner(stringResource(R.string.read_only))
            Spacer(Modifier.height(8.dp))
        }

        state.week.forEach { day ->
            val periods = day.periods
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !state.readOnly && day.dayOfWeek !in state.pendingDays) {
                        editing = day
                    }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(dayLabel(day.dayOfWeek)),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        if (periods.isEmpty()) stringResource(R.string.schedule_not_blocked)
                        else ScheduleRules.describeAll(periods),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (day.dayOfWeek in state.pendingDays) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Switch(
                        checked = periods.isNotEmpty(),
                        onCheckedChange = { checked -> viewModel.toggleDay(day.dayOfWeek, checked) },
                        enabled = !state.readOnly
                    )
                }
            }
        }
    }
}

@Composable
private fun TimeRangeDialog(
    day: ScheduleDay,
    readOnly: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (List<SchedulePeriod>) -> Unit
) {
    var periods by remember(day.dayOfWeek) { mutableStateOf(day.periods) }
    var start by remember(day.dayOfWeek) { mutableStateOf("20:00") }
    var end by remember(day.dayOfWeek) { mutableStateOf("06:00") }
    var error by remember(day.dayOfWeek) { mutableStateOf<Int?>(null) }

    val startTime = parseTime(start)
    val endTime = parseTime(end)
    val sameTime = startTime != null && endTime != null && startTime.minutesOfDay == endTime.minutesOfDay
    val isNight = startTime != null && endTime != null && startTime.minutesOfDay > endTime.minutesOfDay
    val canAdd = startTime != null && endTime != null && !sameTime && !readOnly

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.schedule_dialog_title, stringResource(dayLabel(day.dayOfWeek))))
        },
        text = {
            Column {
                Text(
                    stringResource(R.string.schedule_dialog_help),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    stringResource(R.string.schedule_periods_count, periods.size, ScheduleRules.MAX_PERIODS),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )

                Spacer(Modifier.height(8.dp))

                periods.forEachIndexed { index, period ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            ScheduleRules.describe(period),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { periods = ScheduleRules.removeAt(periods, index) },
                            enabled = !readOnly
                        ) { Text(stringResource(R.string.schedule_remove_period)) }
                    }
                }

                Spacer(Modifier.height(4.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = start,
                        onValueChange = {
                            start = it.take(5)
                            error = null
                        },
                        label = { Text(stringResource(R.string.time_from)) },
                        singleLine = true,
                        isError = startTime == null,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = end,
                        onValueChange = {
                            end = it.take(5)
                            error = null
                        },
                        label = { Text(stringResource(R.string.time_to)) },
                        singleLine = true,
                        isError = endTime == null,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            start = "00:00"
                            end = "23:59"
                        }
                    ) { Text(stringResource(R.string.schedule_all_day)) }
                    TextButton(
                        onClick = {
                            val night = ScheduleRules.nightRange()
                            start = night.start.toString()
                            end = night.end.toString()
                        }
                    ) { Text(stringResource(R.string.schedule_night_preset)) }
                }

                when {
                    error != null -> Text(
                        stringResource(error ?: R.string.schedule_overlap),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    sameTime -> Text(
                        stringResource(R.string.schedule_same_time),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    isNight -> Text(
                        stringResource(R.string.schedule_night_split),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(4.dp))

                TextButton(
                    onClick = {
                        val period = SchedulePeriod(startTime!!, endTime!!)
                        val next = ScheduleRules.add(periods, period)
                        if (next == null) {
                            error = if (periods.size >= ScheduleRules.MAX_PERIODS) {
                                R.string.schedule_max_reached
                            } else {
                                R.string.schedule_overlap
                            }
                        } else {
                            periods = next
                            error = null
                        }
                    },
                    enabled = canAdd
                ) { Text(stringResource(R.string.schedule_add_period)) }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(ScheduleRules.sorted(periods)) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

private fun parseTime(value: String): ScheduleTime? {
    val parts = value.trim().split(":")
    if (parts.size != 2) return null
    val hours = parts[0].toIntOrNull() ?: return null
    val minutes = parts[1].toIntOrNull() ?: return null
    if (hours !in 0..23 || minutes !in 0..59) return null
    return ScheduleTime(hours, minutes)
}

private fun dayLabel(day: String): Int = when (day) {
    "MONDAY" -> R.string.day_monday
    "TUESDAY" -> R.string.day_tuesday
    "WEDNESDAY" -> R.string.day_wednesday
    "THURSDAY" -> R.string.day_thursday
    "FRIDAY" -> R.string.day_friday
    "SATURDAY" -> R.string.day_saturday
    else -> R.string.day_sunday
}
