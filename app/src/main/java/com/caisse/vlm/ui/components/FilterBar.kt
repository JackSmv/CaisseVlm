package com.caisse.vlm.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.caisse.vlm.R
import com.caisse.vlm.data.CashRepository
import com.caisse.vlm.data.Classification
import com.caisse.vlm.data.Event
import com.caisse.vlm.data.Grouping
import com.caisse.vlm.data.Period
import com.caisse.vlm.data.ViewFilter
import com.caisse.vlm.data.activeMonths
import com.caisse.vlm.ui.AppViewModelProvider
import com.caisse.vlm.ui.theme.Cash
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle

/** What the filter bar can offer: classifications, activities and the months that hold movements. */
data class FilterOptions(
    val classifications: List<Classification> = emptyList(),
    val events: List<Event> = emptyList(),
    val months: Set<YearMonth> = emptySet(),
) {
    /** Years with movements, plus the current year, most recent first. */
    val years: List<Int> get() = (months.map { it.year } + LocalDate.now().year).distinct().sortedDescending()
}

class FilterOptionsViewModel(repo: CashRepository) : ViewModel() {
    val options: StateFlow<FilterOptions> =
        combine(repo.classifications, repo.events, repo.movements) { cs, es, ms -> FilterOptions(cs, es, activeMonths(ms)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FilterOptions())
}

/** "Décembre 2023", "2023" or "Toutes les périodes". */
@Composable
fun periodLabel(period: Period): String = when (period) {
    Period.All -> stringResource(R.string.period_all)
    is Period.Year -> period.year.toString()
    is Period.Month -> formatMonth(period.month)
}

/** Name of the selected classification / activity, for titles. */
fun selectionName(filter: ViewFilter, options: FilterOptions, unclassified: String): String? = listOfNotNull(
    when (filter.classificationId) {
        null -> null
        ViewFilter.UNCLASSIFIED -> unclassified
        else -> options.classifications.firstOrNull { it.id == filter.classificationId }?.name
    },
    filter.eventId?.let { id -> options.events.firstOrNull { it.id == id }?.name },
).joinToString(" · ").ifEmpty { null }

/**
 * Period selector (arrows + picker) and the classification / activity filters, shared by the screens.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterBar(
    filter: ViewFilter,
    onChange: (ViewFilter) -> Unit,
    modifier: Modifier = Modifier,
    /** Grouping levels, outermost first (click order); offered when [onToggleGrouping] is given (journal). */
    grouping: List<Grouping> = emptyList(),
    onToggleGrouping: ((Grouping) -> Unit)? = null,
    onResetGrouping: () -> Unit = {},
    viewModel: FilterOptionsViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val options by viewModel.options.collectAsStateWithLifecycle()
    var sheet by remember { mutableStateOf<FilterSheet?>(null) }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Period: ‹  Décembre 2023 ▾  ›
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                val canShift = filter.period != Period.All
                ArrowButton(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, stringResource(R.string.previous_period), canShift) {
                    onChange(filter.copy(period = filter.period.shift(-1)))
                }
                Row(
                    Modifier.weight(1f).clip(RoundedCornerShape(50)).clickable { sheet = FilterSheet.PERIOD }.padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.CalendarMonth, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(periodLabel(filter.period), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Icon(Icons.Outlined.KeyboardArrowDown, null, modifier = Modifier.size(20.dp))
                }
                ArrowButton(Icons.AutoMirrored.Outlined.KeyboardArrowRight, stringResource(R.string.next_period), canShift) {
                    onChange(filter.copy(period = filter.period.shift(1)))
                }
            }
        }
        // Classification and activity
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                val unclassified = stringResource(R.string.unclassified)
                FilterPill(
                    icon = Icons.Outlined.Category,
                    label = when (filter.classificationId) {
                        null -> stringResource(R.string.filter_all_classifications)
                        ViewFilter.UNCLASSIFIED -> unclassified
                        else -> options.classifications.firstOrNull { it.id == filter.classificationId }?.name
                            ?: stringResource(R.string.filter_all_classifications)
                    },
                    active = filter.classificationId != null,
                    onClick = { sheet = FilterSheet.CLASSIFICATION },
                    onClear = { onChange(filter.copy(classificationId = null)) },
                )
            }
            item {
                FilterPill(
                    icon = Icons.Outlined.Event,
                    label = options.events.firstOrNull { it.id == filter.eventId }?.name ?: stringResource(R.string.filter_all_events),
                    active = filter.eventId != null,
                    onClick = { sheet = FilterSheet.EVENT },
                    onClear = { onChange(filter.copy(eventId = null)) },
                )
            }
        }
        // Grouping: always in sight, the choices combine (date + classification + activity).
        if (onToggleGrouping != null) GroupingRow(grouping, onToggleGrouping, onResetGrouping)
    }

    sheet?.let { which ->
        ModalBottomSheet(
            onDismissRequest = { sheet = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            val pick: (ViewFilter) -> Unit = { onChange(it); sheet = null }
            when (which) {
                FilterSheet.PERIOD -> PeriodPicker(filter.period, options) { pick(filter.copy(period = it)) }
                FilterSheet.CLASSIFICATION -> ChoiceList(
                    title = stringResource(R.string.filter_by_classification),
                    choices = listOf(null to stringResource(R.string.filter_all_classifications),
                        ViewFilter.UNCLASSIFIED to stringResource(R.string.unclassified)) +
                        options.classifications.map { it.id to it.name },
                    selected = filter.classificationId,
                ) { pick(filter.copy(classificationId = it)) }
                FilterSheet.EVENT -> ChoiceList(
                    title = stringResource(R.string.filter_by_event),
                    choices = listOf(null to stringResource(R.string.filter_all_events)) + options.events.map { it.id to it.name },
                    selected = filter.eventId,
                    emptyHint = if (options.events.isEmpty()) stringResource(R.string.empty_events) else null,
                ) { pick(filter.copy(eventId = it)) }
            }
        }
    }
}

private enum class FilterSheet { PERIOD, CLASSIFICATION, EVENT }

/** Name of a grouping: "Date", "Classification", "Activity". */
val Grouping.label: Int
    get() = when (this) {
        Grouping.DATE -> R.string.group_date
        Grouping.CLASSIFICATION -> R.string.classification
        Grouping.EVENT -> R.string.group_event
    }

@Composable
private fun ArrowButton(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape)
            .background(if (enabled) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon, description,
            tint = if (enabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.outlineVariant,
        )
    }
}

@Composable
private fun FilterPill(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit, onClear: () -> Unit) {
    val accent = Cash.colors.accent
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (active) accent else MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = if (active) Cash.colors.onAccent else MaterialTheme.colorScheme.onSurface,
        border = if (active) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Row(Modifier.padding(start = 12.dp, end = if (active) 4.dp else 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 200.dp))
            if (active) {
                Box(Modifier.padding(start = 4.dp).size(24.dp).clip(CircleShape).clickable(onClick = onClear),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Close, stringResource(R.string.clear), modifier = Modifier.size(16.dp))
                }
            } else {
                Icon(Icons.Outlined.KeyboardArrowDown, null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** Bottom sheet: all time, a year, or a month (months with movements are marked). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PeriodPicker(current: Period, options: FilterOptions, onPick: (Period) -> Unit) {
    var mode by remember { mutableIntStateOf(when (current) { Period.All -> 0; is Period.Year -> 1; is Period.Month -> 2 }) }
    val today = YearMonth.now()
    var year by remember {
        mutableIntStateOf(
            when (current) {
                is Period.Year -> current.year
                is Period.Month -> current.month.year
                Period.All -> options.months.maxOrNull()?.year ?: today.year
            }
        )
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(stringResource(R.string.choose_period), style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickChip(stringResource(R.string.this_month), Modifier.weight(1f)) { onPick(Period.Month(today)) }
            QuickChip(stringResource(R.string.this_year), Modifier.weight(1f)) { onPick(Period.Year(today.year)) }
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            val labels = listOf(R.string.period_all_short, R.string.by_year, R.string.by_month_choice)
            labels.forEachIndexed { i, l ->
                SegmentedButton(selected = mode == i, onClick = { mode = i; if (i == 0) onPick(Period.All) },
                    shape = SegmentedButtonDefaults.itemShape(i, labels.size), label = { Text(stringResource(l), maxLines = 1) })
            }
        }
        if (mode >= 1) {
            Text(stringResource(R.string.year), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.years.forEach { y ->
                    val selected = y == year
                    val hasData = options.months.any { it.year == y }
                    PickCell(y.toString(), selected, hasData, Modifier.width(76.dp)) {
                        year = y
                        if (mode == 1) onPick(Period.Year(y))
                    }
                }
            }
        }
        if (mode == 2) {
            Text(stringResource(R.string.month), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Month.entries.chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { m ->
                            val ym = YearMonth.of(year, m)
                            PickCell(
                                m.getDisplayName(TextStyle.SHORT_STANDALONE, com.caisse.vlm.i18n.L10n.locale)
                                    .replaceFirstChar { it.titlecase(com.caisse.vlm.i18n.L10n.locale) },
                                selected = current is Period.Month && current.month == ym,
                                marked = ym in options.months,
                                modifier = Modifier.weight(1f),
                            ) { onPick(Period.Month(ym)) }
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.months_with_movements), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun QuickChip(text: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = modifier) {
        Text(text, Modifier.padding(vertical = 12.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Year / month cell; [marked] cells hold movements (dot). */
@Composable
private fun PickCell(text: String, selected: Boolean, marked: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
    ) {
        Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = if (marked) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1)
            Spacer(Modifier.height(3.dp))
            Box(Modifier.size(5.dp).clip(CircleShape).background(
                when {
                    !marked -> Color.Transparent
                    selected -> MaterialTheme.colorScheme.onPrimary
                    else -> MaterialTheme.colorScheme.primary
                }
            ))
        }
    }
}

/** Bottom sheet listing the choices of a filter. */
@Composable
private fun ChoiceList(
    title: String,
    choices: List<Pair<Long?, String>>,
    selected: Long?,
    emptyHint: String? = null,
    onPick: (Long?) -> Unit,
) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
        Text(title, Modifier.padding(horizontal = 20.dp, vertical = 4.dp), style = MaterialTheme.typography.titleLarge)
        LazyColumn(Modifier.heightIn(max = 520.dp)) {
            items(choices, key = { it.first ?: Long.MIN_VALUE }) { (id, name) ->
                val isSelected = id == selected
                Row(
                    Modifier.fillMaxWidth().clickable { onPick(id) }.padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    if (isSelected) Icon(Icons.Outlined.Check, null, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
        if (emptyHint != null) {
            Text(emptyHint, Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * "Group by: (1) Date  (2) Classification  ( ) Activity": each chip adds its level under the ones already
 * on, in the order of the taps (its number); tapping it again takes it out. The last level stays.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupingRow(grouping: List<Grouping>, onToggle: (Grouping) -> Unit, onReset: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Layers, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            stringResource(R.string.group_by) + " : " + grouping.map { stringResource(it.label) }.joinToString(" › "),
            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (grouping != listOf(Grouping.DATE)) {
            Text(
                stringResource(R.string.group_by_default),
                Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onReset).padding(horizontal = 8.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
            )
        }
        InfoHint(stringResource(R.string.hint_grouping), title = stringResource(R.string.group_by))
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Grouping.entries.forEach { g ->
            val order = grouping.indexOf(g).takeIf { it >= 0 }?.plus(1)
            val on = order != null
            // The only remaining level cannot be turned off.
            val locked = grouping == listOf(g)
            FilterChip(
                selected = on,
                onClick = { onToggle(g) },
                enabled = !locked || !on,
                label = { Text(stringResource(g.label)) },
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
