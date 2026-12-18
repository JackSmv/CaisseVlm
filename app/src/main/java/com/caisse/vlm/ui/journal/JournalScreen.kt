package com.caisse.vlm.ui.journal

import com.caisse.vlm.ui.components.ScrollToTopButton
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.rememberLazyListState
import com.caisse.vlm.ui.components.CollapsibleFilters
import com.caisse.vlm.ui.components.periodLabel
import com.caisse.vlm.ui.components.label
import com.caisse.vlm.data.ViewFilter
import androidx.compose.material.icons.outlined.FileDownload
import com.caisse.vlm.data.HistoryEntity
import androidx.compose.material.icons.outlined.History
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material3.TextButton
import androidx.compose.runtime.remember
import com.caisse.vlm.data.LedgerLine
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.caisse.vlm.ui.components.RoundIconButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.caisse.vlm.R
import com.caisse.vlm.data.Event
import com.caisse.vlm.data.MovementType
import com.caisse.vlm.data.Totals
import com.caisse.vlm.ui.AppViewModelProvider
import com.caisse.vlm.ui.JournalRequest
import com.caisse.vlm.ui.Nav
import com.caisse.vlm.ui.components.EmptyState
import com.caisse.vlm.ui.components.FilterBar
import com.caisse.vlm.ui.components.HIDDEN_AMOUNT
import com.caisse.vlm.ui.components.InfoHint
import com.caisse.vlm.ui.components.MovementRow
import com.caisse.vlm.ui.components.Refreshable
import com.caisse.vlm.ui.components.ScreenHeader
import com.caisse.vlm.ui.components.SectionCard
import com.caisse.vlm.ui.components.formatAriary
import com.caisse.vlm.ui.theme.Cash

@Composable
fun JournalScreen(
    nav: Nav,
    request: JournalRequest?,
    viewModel: JournalViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    LaunchedEffect(Unit) { viewModel.init(request) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val view by viewModel.view.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val type by viewModel.type.collectAsStateWithLifecycle()
    val grouping by viewModel.grouping.collectAsStateWithLifecycle()
    val hidden by viewModel.hideAmounts.collectAsStateWithLifecycle()
    // Groups the user opened or closed. Others follow the default: classifications and activities closed, so
    // the list reads like a menu of totals; everything open while searching, to show the results.
    var opened by rememberSaveable { mutableStateOf(listOf<String>()) }
    var closed by rememberSaveable { mutableStateOf(listOf<String>()) }
    fun isOpen(g: LineGroup) = when {
        !g.collapsible || g.key in opened -> true
        g.key in closed -> false
        else -> query.isNotBlank()
    }
    fun toggle(g: LineGroup) {
        if (isOpen(g)) { opened = opened - g.key; closed = closed + g.key }
        else { closed = closed - g.key; opened = opened + g.key }
    }
    val foldable = remember(state.groups) { state.groups.flatten().filter { it.collapsible } }
    val money: (Long, Boolean) -> String = { v, signed -> if (hidden) HIDDEN_AMOUNT else formatAriary(v, signed) }

    var showExport by rememberSaveable { mutableStateOf(false) }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    val exporter = rememberJournalExporter(viewModel)
    if (showExport) {
        JournalExportDialog(
            years = viewModel.exportYears.collectAsStateWithLifecycle().value,
            classifications = state.classifications.values.sortedWith(compareBy({ it.position }, { it.name })),
            events = state.events.values.sortedWith(compareByDescending<Event> { it.date }.thenBy { it.name }),
            period = view.period,
            onDismiss = { showExport = false },
            onExport = { request ->
                showExport = false
                exporter(request)
            },
        )
    }

    val listState = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
        Refreshable {
            LazyColumn(
                Modifier.fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    ScreenHeader(
                        stringResource(R.string.tab_journal),
                        subtitle = stringResource(R.string.journal_subtitle),
                        onBack = if (request != null) ({ nav.back() }) else null,
                    ) {
                        RoundIconButton(onClick = { nav.history(HistoryEntity.MOVEMENT) }) {
                            Icon(Icons.Outlined.History, stringResource(R.string.history))
                        }
                        Spacer(Modifier.width(8.dp))
                        RoundIconButton(onClick = { showExport = true }) {
                            Icon(Icons.Outlined.FileDownload, stringResource(R.string.export_title))
                        }
                    }
                }
                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = viewModel::setQuery,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(stringResource(R.string.search_hint)) },
                        leadingIcon = { Icon(Icons.Outlined.Search, null) },
                        trailingIcon = if (query.isNotEmpty()) {
                            { IconButton(onClick = { viewModel.setQuery("") }) { Icon(Icons.Outlined.Close, stringResource(R.string.clear)) } }
                        } else null,
                        singleLine = true,
                        shape = MaterialTheme.shapes.large,
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        ),
                    )
                }
                // Period, classification, activity, type and grouping: folded away, summed up on one line.
                item {
                    val unclassified = stringResource(R.string.unclassified)
                    val summary = listOfNotNull(
                        periodLabel(view.period),
                        view.classificationId?.let { id -> if (id == ViewFilter.UNCLASSIFIED) unclassified else state.classifications[id]?.name },
                        view.eventId?.let { state.events[it]?.name },
                        type?.let { stringResource(if (it == MovementType.OUT) R.string.filter_out else R.string.filter_in) },
                        stringResource(R.string.group_by) + " : " + grouping.map { stringResource(it.label) }.joinToString(" › "),
                    ).joinToString(" · ")
                    val active = listOf(view.classificationId != null, view.eventId != null, type != null, grouping != DEFAULT_GROUPING)
                        .count { it }
                    CollapsibleFilters(showFilters, { showFilters = !showFilters }, summary, active) {
                        FilterBar(view, viewModel::setView, grouping = grouping, onToggleGrouping = viewModel::toggleGrouping,
                            onResetGrouping = viewModel::resetGrouping)
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            val choices = listOf(null to R.string.filter_all_types, MovementType.IN to R.string.filter_in,
                                MovementType.OUT to R.string.filter_out)
                            choices.forEachIndexed { i, (t, label) ->
                                SegmentedButton(selected = type == t, onClick = { viewModel.setType(t) },
                                    shape = SegmentedButtonDefaults.itemShape(i, choices.size),
                                    label = { Text(stringResource(label), maxLines = 1) })
                            }
                        }
                    }
                }
                item { TotalsStrip(state.totals, state.count, money) }
                if (state.loaded && state.count == 0) {
                    item { EmptyState(stringResource(R.string.empty_filtered)) }
                }
                if (foldable.isNotEmpty()) {
                    item(key = "fold") {
                        val allOpen = foldable.all(::isOpen)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.groups_hint), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton(onClick = {
                                val keys = foldable.map { it.key }
                                opened = if (allOpen) emptyList() else keys
                                closed = if (allOpen) keys else emptyList()
                            }) {
                                Icon(if (allOpen) Icons.Outlined.UnfoldLess else Icons.Outlined.UnfoldMore, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(if (allOpen) R.string.collapse_all else R.string.expand_all))
                            }
                        }
                    }
                }
                // One card per outermost group; inner levels nest inside it with a guide line per level.
                state.groups.forEachIndexed { i, group ->
                    item(key = group.key) {
                        SectionCard(contentPadding = 10.dp) {
                            GroupTree(group, emptyList(), first = true, isOpen = ::isOpen, toggle = ::toggle, money = money) { lines, ancestors ->
                                lines.forEach { line ->
                                    Nested(ancestors) {
                                        MovementRow(
                                            movement = line.movement,
                                            classificationName = line.movement.classificationId?.let { state.classifications[it]?.name },
                                            eventName = line.movement.eventId?.let { state.events[it]?.name },
                                            onClick = { nav.editMovement(line.movement.id) },
                                            balanceAfter = line.balanceAfter.takeIf { state.showBalance },
                                            hidden = hidden,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        ScrollToTopButton(listState, Modifier.align(Alignment.BottomEnd).padding(16.dp))
    }
}

/**
 * A group, then (when open) its sub-groups or its lines. [ancestors]: enclosing groups, outermost first.
 */
@Composable
private fun GroupTree(
    g: LineGroup,
    ancestors: List<LineGroup>,
    first: Boolean,
    isOpen: (LineGroup) -> Boolean,
    toggle: (LineGroup) -> Unit,
    money: (Long, Boolean) -> String,
    rows: @Composable (List<LedgerLine>, List<LineGroup>) -> Unit,
) {
    val parent = ancestors.lastOrNull()
    val open = isOpen(g)
    val foldState = open.takeIf { g.collapsible }
    if (parent == null) BannerGroupHeader(g, first, foldState, money) { toggle(g) }
    else Nested(ancestors) { GroupHeader(g, parent, foldState, money) { toggle(g) } }
    if (!open) return
    if (g.children.isEmpty()) rows(g.lines, ancestors + g)
    else g.children.forEachIndexed { i, c -> GroupTree(c, ancestors + g, i == 0, isOpen, toggle, money, rows) }
}

@Composable
private fun TotalsStrip(totals: Totals, count: Int, money: (Long, Boolean) -> String) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp)) {
            Column(Modifier.weight(1f)) {
                Text(pluralStringResource(R.plurals.n_movements, count, count), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(money(totals.net, true), fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(stringResource(R.string.total_in), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(money(totals.totalIn, false), color = Cash.colors.income, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(stringResource(R.string.total_out), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(money(totals.totalOut, false), color = Cash.colors.expense, fontWeight = FontWeight.Bold)
            }
            InfoHint(stringResource(R.string.hint_journal_totals), Modifier.align(Alignment.CenterVertically),
                title = stringResource(R.string.total), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}
