package com.caisse.vlm.ui.manage

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.caisse.vlm.R
import com.caisse.vlm.data.Classification
import com.caisse.vlm.data.ClassificationKind
import com.caisse.vlm.data.Event
import com.caisse.vlm.data.ViewFilter
import com.caisse.vlm.ui.AppViewModelProvider
import com.caisse.vlm.ui.Nav
import com.caisse.vlm.ui.components.EmptyState
import com.caisse.vlm.ui.components.HIDDEN_AMOUNT
import com.caisse.vlm.ui.components.ScreenHeader
import com.caisse.vlm.ui.components.Tag
import com.caisse.vlm.ui.components.formatAriary
import com.caisse.vlm.ui.components.formatDate
import com.caisse.vlm.ui.theme.Cash
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

fun kindLabel(kind: ClassificationKind): Int = when (kind) {
    ClassificationKind.IN -> R.string.kind_in
    ClassificationKind.OUT -> R.string.kind_out
    ClassificationKind.BOTH -> R.string.kind_both
}

@Composable
private fun ManageScaffold(title: String, nav: Nav, onAdd: () -> Unit, addLabel: String, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            ScreenHeader(title, onBack = { nav.back() })
            content()
        }
        ExtendedFloatingActionButton(
            onClick = onAdd, icon = { Icon(Icons.Outlined.Add, null) }, text = { Text(addLabel) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
}

@Composable
fun ClassificationsScreen(nav: Nav, viewModel: ManageViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val items by viewModel.classifications.collectAsStateWithLifecycle()
    val hidden by viewModel.hideAmounts.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Classification?>(null) }

    ManageScaffold(stringResource(R.string.classifications), nav, { editing = Classification(name = "", kind = ClassificationKind.BOTH, position = (items.maxOfOrNull { it.classification.position } ?: 0) + 1) },
        stringResource(R.string.add)) {
        Text(stringResource(R.string.classifications_help), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
            if (items.isEmpty()) item { EmptyState(stringResource(R.string.empty_classifications)) }
            items(items, key = { it.classification.uid }) { u ->
                Row(
                    Modifier.fillMaxWidth().clickable { nav.journal(ViewFilter(classificationId = u.classification.id)) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(u.classification.name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Tag(
                                stringResource(kindLabel(u.classification.kind)),
                                when (u.classification.kind) {
                                    ClassificationKind.IN -> Cash.colors.income
                                    ClassificationKind.OUT -> Cash.colors.expense
                                    ClassificationKind.BOTH -> MaterialTheme.colorScheme.primary
                                },
                            )
                            val money: (Long) -> String = { if (hidden) HIDDEN_AMOUNT else formatAriary(it) }
                            val t = u.totals
                            val amounts = when {
                                t.totalIn > 0 && t.totalOut > 0 -> stringResource(R.string.in_out_detail, money(t.totalIn), money(t.totalOut))
                                t.totalOut > 0 -> money(t.totalOut)
                                else -> money(t.totalIn)
                            }
                            Text(
                                pluralCount(u.count) + " · " + amounts,
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    IconButton(onClick = { editing = u.classification }) { Icon(Icons.Outlined.Edit, stringResource(R.string.edit)) }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
        }
    }

    editing?.let { c ->
        ClassificationDialog(
            initial = c,
            usedBy = items.firstOrNull { it.classification.id == c.id }?.count ?: 0,
            onDismiss = { editing = null },
            onSave = { viewModel.save(it); editing = null },
            onDelete = { viewModel.delete(c); editing = null },
        )
    }
}

@Composable
private fun pluralCount(count: Int): String = pluralStringResource(R.plurals.n_movements, count, count)

@Composable
private fun ClassificationDialog(
    initial: Classification,
    usedBy: Int,
    onDismiss: () -> Unit,
    onSave: (Classification) -> Unit,
    onDelete: () -> Unit,
) {
    var name by remember { mutableStateOf(initial.name) }
    var kind by remember { mutableStateOf(initial.kind) }
    var confirmDelete by remember { mutableStateOf(false) }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_classification_title, initial.name)) },
            text = { Text(stringResource(R.string.delete_classification_text, usedBy)) },
            confirmButton = { TextButton(onClick = onDelete) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial.id == 0L) R.string.new_classification else R.string.edit_classification)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    name, { name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                Text(stringResource(R.string.used_for), style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    val kinds = listOf(ClassificationKind.IN, ClassificationKind.OUT, ClassificationKind.BOTH)
                    kinds.forEachIndexed { i, k ->
                        SegmentedButton(
                            selected = kind == k, onClick = { kind = k },
                            shape = SegmentedButtonDefaults.itemShape(i, kinds.size),
                            label = { Text(stringResource(kindLabel(k)), maxLines = 1) },
                        )
                    }
                }
                if (initial.id != 0L) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(initial.copy(name = name.trim(), kind = kind)) }, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun EventsScreen(nav: Nav, viewModel: ManageViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val items by viewModel.events.collectAsStateWithLifecycle()
    val hidden by viewModel.hideAmounts.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Event?>(null) }
    val money: (Long) -> String = { if (hidden) HIDDEN_AMOUNT else formatAriary(it) }

    ManageScaffold(stringResource(R.string.events), nav, { editing = Event(name = "", date = LocalDate.now()) }, stringResource(R.string.add)) {
        Text(stringResource(R.string.events_help), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
            if (items.isEmpty()) item { EmptyState(stringResource(R.string.empty_events)) }
            items(items, key = { it.event.uid }) { t ->
                Row(
                    Modifier.fillMaxWidth().clickable { nav.journal(ViewFilter(eventId = t.event.id)) }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(t.event.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false))
                            if (t.event.closed) Tag(stringResource(R.string.closed), MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            listOfNotNull(t.event.date?.let(::formatDate), pluralCount(t.count)).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            stringResource(R.string.in_out_detail, money(t.totals.totalIn), money(t.totals.totalOut)),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(stringResource(R.string.result), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            if (hidden) HIDDEN_AMOUNT else formatAriary(t.totals.net, signed = true), fontWeight = FontWeight.Bold,
                            color = if (t.totals.net >= 0) Cash.colors.income else Cash.colors.expense,
                        )
                    }
                    IconButton(onClick = { editing = t.event }) { Icon(Icons.Outlined.Edit, stringResource(R.string.edit)) }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
        }
    }

    editing?.let { e ->
        EventDialog(
            initial = e,
            usedBy = items.firstOrNull { it.event.id == e.id }?.count ?: 0,
            onDismiss = { editing = null },
            onSave = { viewModel.save(it); editing = null },
            onDelete = { viewModel.delete(e); editing = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventDialog(initial: Event, usedBy: Int, onDismiss: () -> Unit, onSave: (Event) -> Unit, onDelete: () -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var date by remember { mutableStateOf(initial.date) }
    var closed by remember { mutableStateOf(initial.closed) }
    var pickDate by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    if (pickDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (date ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    date = state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    pickDate = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state) }
        return
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_event_title, initial.name)) },
            text = { Text(stringResource(R.string.delete_event_text, usedBy)) },
            confirmButton = { TextButton(onClick = onDelete) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial.id == 0L) R.string.new_event else R.string.edit_event)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    name, { name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                OutlinedButton(onClick = { pickDate = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.CalendarMonth, null)
                    Spacer(Modifier.width(8.dp))
                    Text(date?.let { stringResource(R.string.date_value, formatDate(it)) } ?: stringResource(R.string.no_date))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.event_closed))
                        Text(stringResource(R.string.event_closed_help), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(closed, { closed = it })
                }
                if (initial.id != 0L) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(initial.copy(name = name.trim(), date = date, closed = closed)) }, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
