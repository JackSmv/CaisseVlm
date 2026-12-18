package com.caisse.vlm.ui.manage

import com.caisse.vlm.ui.components.PeriodDialog
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.saveable.rememberSaveable
import com.caisse.vlm.data.DateFilter
import com.caisse.vlm.data.EventSearch
import com.caisse.vlm.ui.components.CollapsibleFilters
import com.caisse.vlm.ui.components.Refreshable
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.automirrored.outlined.CallReceived
import androidx.compose.material.icons.automirrored.outlined.CallMade
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.History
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
import com.caisse.vlm.data.HistoryEntity
import com.caisse.vlm.data.ViewFilter
import com.caisse.vlm.ui.AppViewModelProvider
import com.caisse.vlm.ui.Nav
import com.caisse.vlm.ui.components.DialogActions
import com.caisse.vlm.ui.components.EmptyState
import com.caisse.vlm.ui.components.HIDDEN_AMOUNT
import com.caisse.vlm.ui.components.RoundIconButton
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
private fun ManageScaffold(
    title: String, nav: Nav, history: HistoryEntity, onAdd: () -> Unit, addLabel: String, content: @Composable () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        Refreshable {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                ScreenHeader(title, onBack = { nav.back() }) {
                    RoundIconButton(onClick = { nav.history(history) }) { Icon(Icons.Outlined.History, stringResource(R.string.history)) }
                }
                content()
            }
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

    ManageScaffold(stringResource(R.string.classifications), nav, HistoryEntity.CLASSIFICATION, { editing = Classification(name = "", kind = ClassificationKind.BOTH, position = (items.maxOfOrNull { it.classification.position } ?: 0) + 1) },
        stringResource(R.string.add)) {
        Text(stringResource(R.string.classifications_help), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        val newIn = { kind: ClassificationKind ->
            editing = Classification(name = "", kind = kind, position = (items.maxOfOrNull { it.classification.position } ?: 0) + 1)
        }
        val money: (Long) -> String = { if (hidden) HIDDEN_AMOUNT else formatAriary(it) }
        LazyColumn(
            contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (items.isEmpty()) item { EmptyState(stringResource(R.string.empty_classifications)) }
            else {
                // One card per kind: income, expenses, then those used for both.
                listOf(ClassificationKind.IN, ClassificationKind.OUT, ClassificationKind.BOTH).forEach { kind ->
                    item(key = "section-$kind") {
                        KindCard(
                            kind = kind,
                            rows = items.filter { it.classification.kind == kind },
                            money = money,
                            onAdd = { newIn(kind) },
                            onOpen = { nav.journal(ViewFilter(classificationId = it.id)) },
                            onEdit = { editing = it },
                        )
                    }
                }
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
            onHistory = { editing = null; nav.history(HistoryEntity.CLASSIFICATION, c.uid, c.name) },
        )
    }
}

@Composable
private fun kindColor(kind: ClassificationKind): Color = when (kind) {
    ClassificationKind.IN -> Cash.colors.income
    ClassificationKind.OUT -> Cash.colors.expense
    ClassificationKind.BOTH -> MaterialTheme.colorScheme.primary
}

private fun kindIcon(kind: ClassificationKind): ImageVector = when (kind) {
    ClassificationKind.IN -> Icons.AutoMirrored.Outlined.CallReceived
    ClassificationKind.OUT -> Icons.AutoMirrored.Outlined.CallMade
    ClassificationKind.BOTH -> Icons.Outlined.SwapVert
}

/**
 * Card of a kind: tinted header (icon, title, "4 classifications · 37 movements", "+" adding one of that
 * kind), then one row per classification with its initial, its movements and its amount.
 */
@Composable
private fun KindCard(
    kind: ClassificationKind,
    rows: List<ClassificationUsage>,
    money: (Long) -> String,
    onAdd: () -> Unit,
    onOpen: (Classification) -> Unit,
    onEdit: (Classification) -> Unit,
) {
    val color = kindColor(kind)
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            // Header: soft gradient of the kind's color.
            Row(
                Modifier.fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.18f), color.copy(alpha = 0.04f))))
                    .padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(listOf(color.copy(alpha = 0.85f), color))),
                    contentAlignment = Alignment.Center,
                ) { Icon(kindIcon(kind), null, tint = Color.White, modifier = Modifier.size(22.dp)) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(kindSectionTitle(kind)), style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        pluralStringResource(R.plurals.n_classifications, rows.size, rows.size) + " · " +
                            pluralCount(rows.sumOf { it.count }),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FilledTonalIconButton(
                    onClick = onAdd,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = color.copy(alpha = 0.16f), contentColor = color),
                ) { Icon(Icons.Outlined.Add, stringResource(R.string.new_classification)) }
            }
            if (rows.isEmpty()) {
                Row(
                    Modifier.fillMaxWidth().clickable(onClick = onAdd).padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.empty_kind_hint), Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            rows.forEachIndexed { i, u ->
                if (i > 0) HorizontalDivider(Modifier.padding(start = 66.dp, end = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                ClassificationRow(u, color, money, onOpen = { onOpen(u.classification) }, onEdit = { onEdit(u.classification) })
            }
            if (rows.isNotEmpty()) Spacer(Modifier.height(4.dp))
        }
    }
}

/** A classification: initial in a tinted circle, name, movements, amount (net for both kinds), edit. */
@Composable
private fun ClassificationRow(u: ClassificationUsage, color: Color, money: (Long) -> String, onOpen: () -> Unit, onEdit: () -> Unit) {
    val c = u.classification
    val t = u.totals
    val (amount, amountColor) = when (c.kind) {
        ClassificationKind.IN -> money(t.totalIn) to Cash.colors.income
        ClassificationKind.OUT -> money(t.totalOut) to Cash.colors.expense
        ClassificationKind.BOTH -> money(t.net) to (if (t.net >= 0) Cash.colors.income else Cash.colors.expense)
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(color.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Text(c.name.trim().take(1).uppercase(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = color)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(c.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (c.kind == ClassificationKind.BOTH && (t.totalIn > 0 || t.totalOut > 0))
                    pluralCount(u.count) + " · " + stringResource(R.string.in_out_detail, money(t.totalIn), money(t.totalOut))
                else pluralCount(u.count),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(amount, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = amountColor, maxLines = 1)
        IconButton(onClick = onEdit) {
            Icon(Icons.Outlined.Edit, stringResource(R.string.edit), tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp))
        }
    }
}

private fun kindSectionTitle(kind: ClassificationKind): Int = when (kind) {
    ClassificationKind.IN -> R.string.section_kind_in
    ClassificationKind.OUT -> R.string.section_kind_out
    ClassificationKind.BOTH -> R.string.section_kind_both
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
    onHistory: () -> Unit,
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
        title = {
            DialogTitle(stringResource(if (initial.id == 0L) R.string.new_classification else R.string.edit_classification),
                onHistory = onHistory.takeIf { initial.id != 0L })
        },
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
            }
        },
        confirmButton = {
            DialogActions(
                onCancel = onDismiss,
                onSave = { onSave(initial.copy(name = name.trim(), kind = kind)) },
                saveEnabled = name.isNotBlank(),
                onDelete = if (initial.id != 0L) ({ confirmDelete = true }) else null,
            )
        },
    )
}

@Composable
fun EventsScreen(nav: Nav, viewModel: ManageViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val items by viewModel.events.collectAsStateWithLifecycle()
    val visible by viewModel.visibleEvents.collectAsStateWithLifecycle()
    val search by viewModel.eventSearch.collectAsStateWithLifecycle()
    val years by viewModel.eventYears.collectAsStateWithLifecycle()
    val hidden by viewModel.hideAmounts.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Event?>(null) }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var pickPeriod by remember { mutableStateOf(false) }
    val money: (Long) -> String = { if (hidden) HIDDEN_AMOUNT else formatAriary(it) }

    ManageScaffold(stringResource(R.string.events), nav, HistoryEntity.EVENT, { editing = Event(name = "", date = LocalDate.now()) }, stringResource(R.string.add)) {
        Text(stringResource(R.string.events_help), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        // Way to the simulations: plan an activity before it happens.
        Surface(
            onClick = { nav.simulations() },
            shape = RoundedCornerShape(20.dp),
            color = Cash.colors.accent.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, Cash.colors.accent.copy(alpha = 0.3f)),
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        ) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Cash.colors.accent), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Science, null, tint = Cash.colors.onAccent, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.simulate_activity), fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.simulations_subtitle), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null)
            }
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
            if (items.isEmpty()) item { EmptyState(stringResource(R.string.empty_events)) }
            else item {
                EventFilters(search, years.first, years.second, showFilters, { showFilters = !showFilters },
                    onText = viewModel::setEventText, onDates = viewModel::setEventDates, onPickPeriod = { pickPeriod = true })
            }
            if (items.isNotEmpty() && visible.isEmpty()) item { EmptyState(stringResource(R.string.events_no_result)) }
            items(visible, key = { it.event.uid }) { t ->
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

    if (pickPeriod) {
        PeriodDialog(
            title = stringResource(R.string.events_period_title),
            initial = search.dates as? DateFilter.Range,
            onDismiss = { pickPeriod = false },
            onPick = { viewModel.setEventDates(it); pickPeriod = false },
        )
    }

    editing?.let { e ->
        EventDialog(
            initial = e,
            usedBy = items.firstOrNull { it.event.id == e.id }?.count ?: 0,
            onDismiss = { editing = null },
            onSave = { viewModel.save(it); editing = null },
            onDelete = { viewModel.delete(e); editing = null },
            onHistory = { editing = null; nav.history(HistoryEntity.EVENT, e.uid, e.name) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventDialog(
    initial: Event, usedBy: Int, onDismiss: () -> Unit, onSave: (Event) -> Unit, onDelete: () -> Unit, onHistory: () -> Unit,
) {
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
        title = {
            DialogTitle(stringResource(if (initial.id == 0L) R.string.new_event else R.string.edit_event),
                onHistory = onHistory.takeIf { initial.id != 0L })
        },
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
            }
        },
        confirmButton = {
            DialogActions(
                onCancel = onDismiss,
                onSave = { onSave(initial.copy(name = name.trim(), date = date, closed = closed)) },
                saveEnabled = name.isNotBlank(),
                onDelete = if (initial.id != 0L) ({ confirmDelete = true }) else null,
            )
        },
    )
}

/** Title of an edit dialog, with a button to the item's history (existing items only). */
@Composable
private fun DialogTitle(title: String, onHistory: (() -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        if (onHistory != null) {
            IconButton(onClick = onHistory) { Icon(Icons.Outlined.History, stringResource(R.string.history)) }
        }
    }
}

/** Search field, always in sight, and the date filter folded under one line. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EventFilters(
    search: EventSearch,
    years: List<Int>,
    someUndated: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onText: (String) -> Unit,
    onDates: (DateFilter) -> Unit,
    onPickPeriod: () -> Unit,
) {
    val dates = search.dates
    val datesLabel = when (dates) {
        DateFilter.All -> stringResource(R.string.filter_all_dates)
        is DateFilter.Year -> dates.year.toString()
        is DateFilter.Day -> formatDate(dates.date)
        DateFilter.None -> stringResource(R.string.no_date)
        is DateFilter.Range -> stringResource(R.string.events_period_value, formatDate(dates.from), formatDate(dates.to))
    }
    Column(Modifier.padding(top = 12.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = search.text,
            onValueChange = onText,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.events_search)) },
            leadingIcon = { Icon(Icons.Outlined.Search, null) },
            trailingIcon = if (search.text.isNotEmpty()) {
                { IconButton(onClick = { onText("") }) { Icon(Icons.Outlined.Close, stringResource(R.string.clear)) } }
            } else null,
            singleLine = true,
            shape = MaterialTheme.shapes.large,
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            ),
        )
        CollapsibleFilters(expanded, onToggle, datesLabel, if (dates == DateFilter.All) 0 else 1) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = dates == DateFilter.All, onClick = { onDates(DateFilter.All) },
                    label = { Text(stringResource(R.string.filter_all_dates)) })
                years.forEach { y ->
                    FilterChip(selected = dates == DateFilter.Year(y), onClick = { onDates(DateFilter.Year(y)) }, label = { Text("$y") })
                }
                if (someUndated) {
                    FilterChip(selected = dates == DateFilter.None, onClick = { onDates(DateFilter.None) },
                        label = { Text(stringResource(R.string.no_date)) })
                }
                FilterChip(
                    selected = dates is DateFilter.Range, onClick = onPickPeriod,
                    label = { Text(if (dates is DateFilter.Range) datesLabel else stringResource(R.string.events_period)) },
                    leadingIcon = { Icon(Icons.Outlined.DateRange, null, Modifier.size(18.dp)) },
                )
            }
        }
    }
}
