package com.caisse.vlm.ui.history

import com.caisse.vlm.data.DateFilter
import com.caisse.vlm.ui.components.DayPickerDialog
import com.caisse.vlm.ui.components.PeriodDialog
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Today
import androidx.compose.runtime.remember
import com.caisse.vlm.ui.components.Refreshable
import com.caisse.vlm.ui.components.ScrollToTopButton
import androidx.compose.foundation.lazy.rememberLazyListState
import com.caisse.vlm.ui.components.CollapsibleFilters
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import com.caisse.vlm.data.ChangeFilter
import com.caisse.vlm.data.HistoryGroup
import com.caisse.vlm.data.HistoryGrouping
import com.caisse.vlm.data.HistoryPart
import com.caisse.vlm.data.HistorySearch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.caisse.vlm.R
import com.caisse.vlm.data.ClassificationKind
import com.caisse.vlm.data.FieldChange
import com.caisse.vlm.data.HistoryAction
import com.caisse.vlm.data.HistoryEntity
import com.caisse.vlm.data.HistoryEntry
import com.caisse.vlm.data.HistoryFields
import com.caisse.vlm.data.MovementType
import com.caisse.vlm.i18n.L10n
import com.caisse.vlm.ui.AppViewModelProvider
import com.caisse.vlm.ui.Nav
import com.caisse.vlm.ui.components.EmptyState
import com.caisse.vlm.ui.components.HIDDEN_AMOUNT
import com.caisse.vlm.ui.components.InfoHint
import com.caisse.vlm.ui.components.ScreenHeader
import com.caisse.vlm.ui.components.SectionCard
import com.caisse.vlm.ui.components.Tag
import com.caisse.vlm.ui.components.formatAriary
import com.caisse.vlm.ui.components.formatDate
import com.caisse.vlm.ui.components.typeLabel
import com.caisse.vlm.ui.manage.kindLabel
import com.caisse.vlm.ui.theme.Cash
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Changes of the movements, classifications, activities and simulations: all of them (with a choice of
 * kind), those of one kind ([entity]), or those of one item ([uid], named [itemTitle]).
 */
@Composable
fun HistoryScreen(
    nav: Nav,
    entity: HistoryEntity?,
    uid: String?,
    itemTitle: String?,
    viewModel: HistoryViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    LaunchedEffect(Unit) { viewModel.start(HistoryFilter(entity, uid)) }
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val search by viewModel.search.collectAsStateWithLifecycle()
    val grouping by viewModel.grouping.collectAsStateWithLifecycle()
    val hidden by viewModel.hideAmounts.collectAsStateWithLifecycle()
    val oneItem = uid != null
    // Amount and label groups: closed at first (a list of totals), all open while searching or filtering.
    var opened by rememberSaveable { mutableStateOf(listOf<String>()) }
    var closed by rememberSaveable { mutableStateOf(listOf<String>()) }
    fun isOpen(g: HistoryGroup) = when {
        !g.collapsible || g.key in opened -> true
        g.key in closed -> false
        else -> search.isActive
    }
    fun toggle(g: HistoryGroup) {
        if (isOpen(g)) { opened = opened - g.key; closed = closed + g.key }
        else { closed = closed - g.key; opened = opened + g.key }
    }
    val showDate = HistoryGrouping.DATE !in grouping
    var showFilters by rememberSaveable { mutableStateOf(false) }
    // Calendar open: a day, or a period.
    var pickDay by remember { mutableStateOf(false) }
    var pickPeriod by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
        Refreshable {
            LazyColumn(
                Modifier.fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            ) {
                item {
                    ScreenHeader(
                        stringResource(R.string.history),
                        subtitle = itemTitle?.takeIf { it.isNotBlank() } ?: stringResource(R.string.history_help),
                        onBack = { nav.back() },
                    ) { InfoHint(stringResource(R.string.history_info), title = stringResource(R.string.history)) }
                }
                // The kind can be changed even when it has no entry; the other filters only when there is something to filter.
                if (!oneItem || state.total > 0) {
                    item {
                        HistoryFilters(
                            kind = if (oneItem) null else ({ filter?.entity }), onKind = viewModel::showKind,
                            search, state.devices, state.years, grouping, expanded = showFilters, onToggleExpanded = { showFilters = !showFilters },
                            onText = viewModel::setText, onToggleChange = viewModel::toggleChange, onDevice = viewModel::setDevice,
                            onDates = viewModel::setDates, onPickDay = { pickDay = true }, onPickPeriod = { pickPeriod = true },
                            onToggleGrouping = viewModel::toggleGrouping, onResetGrouping = viewModel::resetGrouping,
                        )
                    }
                }
                if (!state.loaded) return@LazyColumn
                if (state.groups.isEmpty()) {
                    item { EmptyState(stringResource(if (state.total == 0) R.string.history_empty else R.string.history_no_result)) }
                    return@LazyColumn
                }
                // Flattened tree: group headers, then (when open) sub-groups or entries, each under its guide lines.
                fun addGroup(g: HistoryGroup, ancestors: List<HistoryGroup>, first: Boolean) {
                    val open = isOpen(g)
                    item(key = "g" + g.key) {
                        Guides(ancestors) {
                            HistoryGroupHeader(g, outermost = ancestors.isEmpty(), first = first,
                                expanded = open.takeIf { g.collapsible }, hidden = hidden) { toggle(g) }
                        }
                    }
                    if (!open) return
                    if (g.children.isNotEmpty()) {
                        g.children.forEachIndexed { i, c -> addGroup(c, ancestors + g, i == 0) }
                    } else {
                        items(g.entries, key = { g.key + "#" + it.id }) { e ->
                            Guides(ancestors + g) {
                                Box(Modifier.padding(vertical = 5.dp)) {
                                    HistoryCard(
                                        e, showKind = filter?.entity == null && !oneItem, showDate = showDate, hidden = hidden,
                                        // From a list, a tap shows everything that happened to that item.
                                        onClick = if (oneItem) null else ({ nav.history(e.entity, e.uid, e.title) }),
                                    )
                                }
                            }
                        }
                    }
                }
                state.groups.forEachIndexed { i, g -> addGroup(g, emptyList(), i == 0) }
            }
        }
        ScrollToTopButton(listState, Modifier.align(Alignment.BottomEnd).padding(16.dp))
    }

    if (pickDay) {
        DayPickerDialog(
            initial = (search.dates as? DateFilter.Day)?.date ?: LocalDate.now(),
            onDismiss = { pickDay = false },
            onPick = { viewModel.setDates(DateFilter.Day(it)); pickDay = false },
        )
    }
    if (pickPeriod) {
        PeriodDialog(
            title = stringResource(R.string.history_period_title),
            initial = search.dates as? DateFilter.Range,
            onDismiss = { pickPeriod = false },
            onPick = { viewModel.setDates(it); pickPeriod = false },
        )
    }
}

/**
 * Search field, always in sight; the kind of item, "show only", phone and grouping levels fold away under
 * one line that sums them up. [kind] null: the history of one item (no choice of kind).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistoryFilters(
    kind: (() -> HistoryEntity?)?,
    onKind: (HistoryEntity?) -> Unit,
    search: HistorySearch,
    devices: List<String>,
    years: List<Int>,
    grouping: List<HistoryGrouping>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onText: (String) -> Unit,
    onToggleChange: (ChangeFilter) -> Unit,
    onDevice: (String?) -> Unit,
    onDates: (DateFilter) -> Unit,
    onPickDay: () -> Unit,
    onPickPeriod: () -> Unit,
    onToggleGrouping: (HistoryGrouping) -> Unit,
    onResetGrouping: () -> Unit,
) {
    val changeChoices = listOf(
        ChangeFilter.CREATED to R.string.history_filter_created,
        ChangeFilter.DELETED to R.string.history_filter_deleted,
        ChangeFilter.AMOUNT to R.string.history_filter_amount,
        ChangeFilter.LABEL to R.string.history_filter_label,
    )
    val entity = kind?.invoke()
    val today = LocalDate.now()
    val dates = search.dates
    val datesLabel = when (dates) {
        DateFilter.All, DateFilter.None -> null
        is DateFilter.Year -> dates.year.toString()
        is DateFilter.Day -> when (dates.date) {
            today -> stringResource(R.string.history_today)
            today.minusDays(1) -> stringResource(R.string.history_yesterday)
            else -> formatDate(dates.date)
        }
        is DateFilter.Range -> stringResource(R.string.events_period_value, formatDate(dates.from), formatDate(dates.to))
    }
    val summary = listOfNotNull(
        kind?.let { stringResource(entity?.let(::entityLabel) ?: R.string.history_all) },
        changeChoices.filter { it.first in search.changes }.takeIf { it.isNotEmpty() }
            ?.map { stringResource(it.second) }?.joinToString(", "),
        search.device,
        datesLabel,
        stringResource(R.string.group_by) + " : " + grouping.map { stringResource(groupingLabel(it)) }.joinToString(" › "),
    ).joinToString(" · ")
    val active = search.changes.size + listOf(search.device != null, dates != DateFilter.All, grouping != DEFAULT_HISTORY_GROUPING).count { it }

    Column(Modifier.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = search.text,
            onValueChange = onText,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.history_search)) },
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
        CollapsibleFilters(expanded, onToggleExpanded, summary, active) {
            if (kind != null) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (listOf(null) + HistoryEntity.entries).forEach { e ->
                        FilterChip(
                            selected = entity == e,
                            onClick = { onKind(e) },
                            label = { Text(e?.let { stringResource(entityLabel(it)) } ?: stringResource(R.string.history_all)) },
                        )
                    }
                }
            }
            SectionCard(contentPadding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.FilterList, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.history_filter_changes), style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    InfoHint(stringResource(R.string.history_hint_filters), title = stringResource(R.string.history))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    changeChoices.forEach { (c, label) ->
                        FilterChip(
                            selected = c in search.changes, onClick = { onToggleChange(c) },
                            label = { Text(stringResource(label)) },
                            leadingIcon = if (c in search.changes) {
                                { Icon(Icons.Outlined.Check, null, Modifier.size(18.dp)) }
                            } else null,
                        )
                    }
                }
                // Day of the change: quick choices, a year, one day or a period from the calendar.
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.CalendarMonth, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.history_date), style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = dates == DateFilter.All, onClick = { onDates(DateFilter.All) },
                        label = { Text(stringResource(R.string.filter_all_dates)) })
                    FilterChip(selected = dates == DateFilter.Day(today), onClick = { onDates(DateFilter.Day(today)) },
                        label = { Text(stringResource(R.string.history_today)) })
                    FilterChip(selected = dates == DateFilter.Day(today.minusDays(1)), onClick = { onDates(DateFilter.Day(today.minusDays(1))) },
                        label = { Text(stringResource(R.string.history_yesterday)) })
                    if (years.size > 1) years.forEach { y ->
                        FilterChip(selected = dates == DateFilter.Year(y), onClick = { onDates(DateFilter.Year(y)) }, label = { Text("$y") })
                    }
                    val otherDay = dates is DateFilter.Day && dates.date != today && dates.date != today.minusDays(1)
                    FilterChip(
                        selected = otherDay, onClick = onPickDay,
                        label = { Text(if (otherDay) datesLabel.orEmpty() else stringResource(R.string.history_one_day)) },
                        leadingIcon = { Icon(Icons.Outlined.Today, null, Modifier.size(18.dp)) },
                    )
                    FilterChip(
                        selected = dates is DateFilter.Range, onClick = onPickPeriod,
                        label = { Text(if (dates is DateFilter.Range) datesLabel.orEmpty() else stringResource(R.string.events_period)) },
                        leadingIcon = { Icon(Icons.Outlined.DateRange, null, Modifier.size(18.dp)) },
                    )
                }
                if (devices.size > 1 || search.device != null) {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.PhoneAndroid, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.history_device), style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = search.device == null, onClick = { onDevice(null) },
                            label = { Text(stringResource(R.string.history_all_devices)) })
                        (devices + listOfNotNull(search.device?.takeIf { it !in devices })).forEach { d ->
                            FilterChip(selected = search.device == d, onClick = { onDevice(d) }, label = { Text(d) })
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                HistoryGroupingRow(grouping, onToggleGrouping, onResetGrouping)
            }
        }
    }
}

private fun groupingLabel(g: HistoryGrouping): Int = when (g) {
    HistoryGrouping.DATE -> R.string.history_field_date
    HistoryGrouping.AMOUNT -> R.string.amount
    HistoryGrouping.LABEL -> R.string.label
}

private fun HistoryPart.icon(): ImageVector = when (this) {
    is HistoryPart.Day -> Icons.Outlined.CalendarMonth
    is HistoryPart.Amount -> Icons.Outlined.Payments
    is HistoryPart.Label -> Icons.AutoMirrored.Outlined.Label
}

/** Like the journal: the levels numbered in the order they were tapped, outermost first. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistoryGroupingRow(grouping: List<HistoryGrouping>, onToggle: (HistoryGrouping) -> Unit, onReset: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Layers, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            stringResource(R.string.group_by) + " : " + grouping.map { stringResource(groupingLabel(it)) }.joinToString(" › "),
            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (grouping != DEFAULT_HISTORY_GROUPING) {
            Text(
                stringResource(R.string.group_by_default),
                Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onReset).padding(horizontal = 8.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
            )
        }
        InfoHint(stringResource(R.string.history_hint_grouping), title = stringResource(R.string.group_by))
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HistoryGrouping.entries.forEach { g ->
            val order = grouping.indexOf(g).takeIf { it >= 0 }?.plus(1)
            val on = order != null
            // The only remaining level cannot be turned off.
            val locked = grouping == listOf(g)
            FilterChip(
                selected = on,
                onClick = { onToggle(g) },
                enabled = !locked || !on,
                label = { Text(stringResource(groupingLabel(g))) },
                leadingIcon = {
                    Box(
                        Modifier.size(20.dp).clip(CircleShape).then(
                            if (on) Modifier.background(Cash.colors.onAccent)
                            else Modifier.border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (order != null) Text("$order", style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold, color = Cash.colors.accent)
                    }
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Cash.colors.accent,
                    selectedLabelColor = Cash.colors.onAccent,
                    disabledSelectedContainerColor = Cash.colors.accent,
                    disabledLabelColor = Cash.colors.onAccent,
                ),
            )
        }
    }
}

@Composable
private fun HistoryGroup.color(): Color = when (part) {
    is HistoryPart.Day -> MaterialTheme.colorScheme.primary
    is HistoryPart.Amount -> if (part.amount == null) MaterialTheme.colorScheme.outline else Cash.colors.income
    is HistoryPart.Label -> if (part.label.isEmpty()) MaterialTheme.colorScheme.outline else Cash.colors.accent
}

@Composable
private fun partTitle(part: HistoryPart, hidden: Boolean): String = when (part) {
    is HistoryPart.Day -> dayTitle(part.date)
    is HistoryPart.Amount -> part.amount?.let { if (hidden) HIDDEN_AMOUNT else formatAriary(it) } ?: stringResource(R.string.history_no_amount)
    is HistoryPart.Label -> part.label.ifEmpty { stringResource(R.string.history_no_label) }
}

/** Shifts [content] right under its [ancestors], one continuous guide line per level (like the journal). */
@Composable
private fun Guides(ancestors: List<HistoryGroup>, content: @Composable () -> Unit) {
    if (ancestors.isEmpty()) return content()
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Spacer(Modifier.width(6.dp))
        ancestors.forEach { a ->
            val c = if (a.collapsible) a.color().copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
            Box(Modifier.width(3.dp).fillMaxHeight().background(c))
            Spacer(Modifier.width(11.dp))
        }
        Box(Modifier.weight(1f)) { content() }
    }
}

/**
 * Header of a group: a tinted banner for an outermost one, a smaller line inside another group.
 * [expanded] null: not foldable (dates).
 */
@Composable
private fun HistoryGroupHeader(
    g: HistoryGroup, outermost: Boolean, first: Boolean, expanded: Boolean?, hidden: Boolean, onToggle: () -> Unit,
) {
    val color = g.color()
    val count = pluralStringResource(R.plurals.history_n_changes, g.entries.size, g.entries.size)
    val chevron: @Composable () -> Unit = {
        if (expanded != null) Icon(
            if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
            stringResource(if (expanded) R.string.collapse else R.string.expand),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (outermost) {
        Column(Modifier.fillMaxWidth().padding(top = if (first) 8.dp else 14.dp, bottom = 4.dp)) {
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                    .background(color.copy(alpha = 0.14f))
                    .clickable(enabled = expanded != null, onClick = onToggle)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(4.dp).height(32.dp).clip(MaterialTheme.shapes.small).background(color))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(30.dp).clip(CircleShape).background(color.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
                    Icon(g.part.icon(), null, Modifier.size(18.dp), tint = color)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(partTitle(g.part, hidden), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(count, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                chevron()
            }
        }
    } else {
        Row(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
                .clickable(enabled = expanded != null, onClick = onToggle)
                .padding(start = 4.dp, top = 10.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(g.part.icon(), null, Modifier.size(18.dp), tint = color)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(partTitle(g.part, hidden), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                    color = if (g.collapsible) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(count, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            chevron()
        }
    }
}

@Composable
private fun dayTitle(day: LocalDate?): String {
    val today = LocalDate.now()
    return when (day) {
        null -> stringResource(R.string.history_unknown_date)
        today -> stringResource(R.string.history_today)
        today.minusDays(1) -> stringResource(R.string.history_yesterday)
        else -> formatDate(day)
    }
}

fun entityLabel(e: HistoryEntity): Int = when (e) {
    HistoryEntity.MOVEMENT -> R.string.history_movements
    HistoryEntity.CLASSIFICATION -> R.string.classifications
    HistoryEntity.EVENT -> R.string.events
    HistoryEntity.SIMULATION -> R.string.simulations
}

@Composable
private fun actionColor(a: HistoryAction): Color = when (a) {
    HistoryAction.CREATE -> Cash.colors.income
    HistoryAction.UPDATE -> MaterialTheme.colorScheme.primary
    HistoryAction.DELETE -> Cash.colors.expense
}

private fun actionIcon(a: HistoryAction): ImageVector = when (a) {
    HistoryAction.CREATE -> Icons.Outlined.AddCircleOutline
    HistoryAction.UPDATE -> Icons.Outlined.Edit
    HistoryAction.DELETE -> Icons.Outlined.DeleteOutline
}

private fun actionLabel(a: HistoryAction): Int = when (a) {
    HistoryAction.CREATE -> R.string.history_create
    HistoryAction.UPDATE -> R.string.history_update
    HistoryAction.DELETE -> R.string.history_delete
}

@Composable
private fun HistoryCard(e: HistoryEntry, showKind: Boolean, showDate: Boolean, hidden: Boolean, onClick: (() -> Unit)?) {
    val color = actionColor(e.action)
    val changes = e.fieldChanges
    SectionCard(
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
        contentPadding = 14.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = MaterialTheme.shapes.small, color = color.copy(alpha = 0.12f)) {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(actionIcon(e.action), null, tint = color, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(actionLabel(e.action)), style = MaterialTheme.typography.labelMedium, color = color,
                        fontWeight = FontWeight.SemiBold)
                }
            }
            if (showKind) {
                Spacer(Modifier.width(6.dp))
                Tag(stringResource(entityLabel(e.entity)), MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.weight(1f))
            Text(
                if (e.at <= 1L) stringResource(R.string.history_imported)
                else Instant.ofEpochMilli(e.at).atZone(ZoneId.systemDefault()).let { t ->
                    val time = t.format(DateTimeFormatter.ofPattern("HH:mm", L10n.locale))
                    if (showDate) formatDate(t.toLocalDate()) + " · " + time else time
                },
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.size(6.dp))
        Text(
            e.title.ifBlank { titleFallback(e, changes) }, style = MaterialTheme.typography.titleSmall,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            textDecoration = if (e.action == HistoryAction.DELETE) TextDecoration.LineThrough else null,
        )
        if (e.device.isNotBlank()) {
            Text(
                stringResource(if (e.remote) R.string.history_by_remote else R.string.history_by, e.device),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (changes.isNotEmpty()) {
            Spacer(Modifier.size(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                changes.forEach { ChangeLine(it, e.action, hidden) }
            }
        }
    }
}

/** A movement without a label: its type ("Report"…). */
@Composable
private fun titleFallback(e: HistoryEntry, changes: List<FieldChange>): String {
    val type = changes.firstOrNull { it.field == HistoryFields.TYPE }?.let { it.after ?: it.before }
        ?.let { t -> MovementType.entries.firstOrNull { it.name == t } }
    return type?.let { stringResource(typeLabel(it)) } ?: stringResource(entityLabel(e.entity))
}

/**
 * "Amount: 25 000 Ar → 30 000 Ar" for a modification, "Amount: 25 000 Ar" for a creation or deletion;
 * a simulation line: "Planned expense added: Hall · 1 × 50 000 Ar".
 */
@Composable
private fun ChangeLine(c: FieldChange, action: HistoryAction, hidden: Boolean) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val isLine = c.field == HistoryFields.LINE_IN || c.field == HistoryFields.LINE_OUT
    val label = if (isLine) {
        val side = stringResource(if (c.field == HistoryFields.LINE_OUT) R.string.history_line_out else R.string.history_line_in)
        when {
            action != HistoryAction.UPDATE -> side
            c.before == null -> stringResource(R.string.history_line_added, side)
            c.after == null -> stringResource(R.string.history_line_removed, side)
            else -> stringResource(R.string.history_line_changed, side)
        }
    } else stringResource(fieldLabel(c.field))
    val before = formatValue(c.field, c.before, hidden)
    val after = formatValue(c.field, c.after, hidden)
    // French puts a space before the colon.
    val colon = if (L10n.locale.language == "fr") " : " else ": "
    val struck = SpanStyle(color = muted, textDecoration = TextDecoration.LineThrough)
    val bold = SpanStyle(fontWeight = FontWeight.SemiBold)
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = muted)) { append(label + colon) }
            when {
                action != HistoryAction.UPDATE -> append(if (c.after != null) after else before)
                // A line added or removed: only its content.
                isLine && c.before == null -> withStyle(bold) { append(after) }
                isLine && c.after == null -> withStyle(struck) { append(before) }
                // Before → after ("none" for an empty value).
                else -> {
                    withStyle(struck) { append(before) }
                    append("  →  ")
                    withStyle(bold) { append(after) }
                }
            }
        },
        style = MaterialTheme.typography.bodySmall,
    )
}

private fun fieldLabel(field: String): Int = when (field) {
    HistoryFields.TYPE -> R.string.history_field_type
    HistoryFields.AMOUNT -> R.string.amount
    HistoryFields.LABEL -> R.string.label
    HistoryFields.DATE -> R.string.history_field_date
    HistoryFields.CLASSIFICATION -> R.string.classification
    HistoryFields.EVENT -> R.string.history_field_event
    HistoryFields.KIND -> R.string.used_for
    HistoryFields.CLOSED -> R.string.event_closed
    else -> R.string.name
}

/** A raw history value in the current language (amounts masked when amounts are hidden). */
@Composable
private fun formatValue(field: String, value: String?, hidden: Boolean): String {
    if (value == null) return stringResource(R.string.history_none)
    fun money(v: Long) = if (hidden) HIDDEN_AMOUNT else formatAriary(v)
    return when (field) {
        HistoryFields.AMOUNT -> value.toLongOrNull()?.let(::money) ?: value
        HistoryFields.DATE -> runCatching { formatDate(LocalDate.parse(value)) }.getOrDefault(value)
        HistoryFields.TYPE -> MovementType.entries.firstOrNull { it.name == value }?.let { stringResource(typeLabel(it)) } ?: value
        HistoryFields.KIND -> ClassificationKind.entries.firstOrNull { it.name == value }?.let { stringResource(kindLabel(it)) } ?: value
        HistoryFields.CLOSED -> stringResource(if (value == "true") R.string.history_yes else R.string.history_no)
        HistoryFields.LINE_IN, HistoryFields.LINE_OUT -> {
            val parts = value.split("|", limit = 3)
            if (parts.size < 3) value
            else {
                val qty = parts[0].toIntOrNull() ?: 1
                val unit = parts[1].toLongOrNull() ?: 0
                val amount = if (qty == 1) money(unit) else "$qty × ${money(unit)} = ${money(unit * qty)}"
                "${parts[2]} · $amount"
            }
        }
        else -> value
    }
}
