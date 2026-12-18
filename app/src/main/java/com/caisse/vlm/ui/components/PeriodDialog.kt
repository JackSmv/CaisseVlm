package com.caisse.vlm.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.caisse.vlm.R
import com.caisse.vlm.data.DateFilter
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Calendar for one day. Its "month year" header jumps straight to a year, its arrows change the month,
 * its pencil lets the date be typed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayPickerDialog(initial: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } },
                enabled = state.selectedDateMillis != null,
            ) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) { DatePicker(state) }
}

/**
 * First and last day to show ("From … To …"). Each date opens [DayPickerDialog]: no long scrolling through
 * the months. Dates given the wrong way round are swapped.
 */
@Composable
fun PeriodDialog(title: String, initial: DateFilter.Range?, onDismiss: () -> Unit, onPick: (DateFilter.Range) -> Unit) {
    val today = LocalDate.now()
    var from by remember { mutableStateOf(initial?.from ?: today.withDayOfYear(1)) }
    var to by remember { mutableStateOf(initial?.to ?: today) }
    // Which end is being chosen in the calendar (true: the first day).
    var editing by remember { mutableStateOf<Boolean?>(null) }

    editing?.let { isFrom ->
        DayPickerDialog(if (isFrom) from else to, onDismiss = { editing = null }) { d ->
            if (isFrom) from = d else to = d
            editing = null
        }
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { editing = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.CalendarMonth, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.events_from, formatDate(from)))
                }
                OutlinedButton(onClick = { editing = false }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.CalendarMonth, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.events_to, formatDate(to)))
                }
                Text(stringResource(R.string.events_period_hint), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(DateFilter.Range(minOf(from, to), maxOf(from, to))) }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
