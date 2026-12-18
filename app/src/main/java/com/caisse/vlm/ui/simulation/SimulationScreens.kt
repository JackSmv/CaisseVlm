package com.caisse.vlm.ui.simulation

import com.caisse.vlm.ui.components.Refreshable
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CallMade
import androidx.compose.material.icons.automirrored.outlined.CallReceived
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.caisse.vlm.R
import com.caisse.vlm.data.Event
import com.caisse.vlm.data.EventTotal
import com.caisse.vlm.data.HistoryEntity
import com.caisse.vlm.data.MovementType
import com.caisse.vlm.data.SimLine
import com.caisse.vlm.data.Simulation
import com.caisse.vlm.ui.AppViewModelProvider
import com.caisse.vlm.ui.Nav
import com.caisse.vlm.ui.components.DialogActions
import com.caisse.vlm.ui.components.EmptyState
import com.caisse.vlm.ui.components.GraduatedBar
import com.caisse.vlm.ui.components.HIDDEN_AMOUNT
import com.caisse.vlm.ui.components.HeroSurface
import com.caisse.vlm.ui.components.InfoHint
import com.caisse.vlm.ui.components.RoundIconButton
import com.caisse.vlm.ui.components.ScreenHeader
import com.caisse.vlm.ui.components.SectionCard
import com.caisse.vlm.ui.components.ThousandsTransformation
import com.caisse.vlm.ui.components.formatAriary
import com.caisse.vlm.ui.components.formatDate
import com.caisse.vlm.ui.components.formatPercent
import com.caisse.vlm.ui.components.parseAriary
import com.caisse.vlm.ui.edit.NameDialog
import com.caisse.vlm.ui.theme.Cash
import kotlinx.coroutines.launch

private fun sideColor(type: MovementType, c: com.caisse.vlm.ui.theme.CashColors): Color =
    if (type == MovementType.IN) c.income else c.expense

private fun sideIcon(type: MovementType): ImageVector =
    if (type == MovementType.IN) Icons.AutoMirrored.Outlined.CallReceived else Icons.AutoMirrored.Outlined.CallMade

@Composable
private fun netColor(net: Long) = if (net >= 0) Cash.colors.income else Cash.colors.expense

// ---------------------------------------------------------------- List

/** Every simulation of this phone, with its expected gain; "+" creates one. */
@Composable
fun SimulationsScreen(nav: Nav, viewModel: SimulationViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val simulations by viewModel.simulations.collectAsStateWithLifecycle()
    val facts by viewModel.activities.collectAsStateWithLifecycle()
    val hidden by viewModel.hideAmounts.collectAsStateWithLifecycle()
    val sync by viewModel.syncStatus.collectAsStateWithLifecycle()
    val money: (Long, Boolean) -> String = { v, signed -> if (hidden) HIDDEN_AMOUNT else formatAriary(v, signed) }
    var creating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val unclassified = stringResource(R.string.unclassified)

    Box(Modifier.fillMaxSize()) {
        Refreshable {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    ScreenHeader(stringResource(R.string.simulations), subtitle = stringResource(R.string.simulations_subtitle), onBack = { nav.back() }) {
                        InfoHint(stringResource(R.string.simulations_help), title = stringResource(R.string.simulations))
                        RoundIconButton(onClick = { nav.history(HistoryEntity.SIMULATION) }) {
                            Icon(Icons.Outlined.History, stringResource(R.string.history))
                        }
                    }
                }
                if (sync.outdatedScript) {
                    item {
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.tertiaryContainer) {
                            Text(stringResource(R.string.sync_outdated_script), Modifier.padding(12.dp),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                        }
                    }
                }
                if (simulations.isEmpty()) item { EmptyState(stringResource(R.string.empty_simulations)) }
                items(simulations, key = { it.id }) { s ->
                    SimulationCard(s, facts.byUid(s.eventUid), money) { nav.simulation(s.id) }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { creating = true },
            icon = { Icon(Icons.Outlined.Add, null) },
            text = { Text(stringResource(R.string.new_simulation)) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    if (creating) {
        NewSimulationDialog(
            events = facts.events,
            onDismiss = { creating = false },
            onCreate = { name, eventUid, copyReal ->
                creating = false
                scope.launch { nav.simulation(viewModel.create(name, eventUid, copyReal, unclassified)) }
            },
        )
    }
}

/** A simulation in the list: name, activity, expected gain and income / expenses bars. */
@Composable
private fun SimulationCard(s: Simulation, event: Event?, money: (Long, Boolean) -> String, onOpen: () -> Unit) {
    val t = s.totals
    val c = Cash.colors
    val max = maxOf(t.totalIn, t.totalOut).coerceAtLeast(1)
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(listOf(c.accent.copy(alpha = 0.8f), c.accent))),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.Science, null, tint = c.onAccent) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        event?.let { "★ " + it.name } ?: stringResource(R.string.sim_no_activity),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(stringResource(R.string.sim_expected_gain), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(money(t.net, true), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold,
                        color = netColor(t.net))
                }
            }
            BarRow(stringResource(R.string.total_in), t.totalIn.toFloat() / max, c.income, money(t.totalIn, false))
            BarRow(stringResource(R.string.total_out), t.totalOut.toFloat() / max, c.expense, money(t.totalOut, false))
        }
    }
}

@Composable
private fun BarRow(label: String, share: Float, color: Color, value: String, labelColor: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(72.dp), style = MaterialTheme.typography.labelMedium, color = labelColor, maxLines = 1)
        GraduatedBar(share, color, Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text(value, Modifier.width(112.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
            color = color, textAlign = TextAlign.End, maxLines = 1)
    }
}

/** Name, then: a blank simulation, or one linked to an activity (optionally starting from its real figures). */
@Composable
private fun NewSimulationDialog(events: List<Event>, onDismiss: () -> Unit, onCreate: (String, String?, Boolean) -> Unit) {
    var name by remember { mutableStateOf("") }
    var eventUid by remember { mutableStateOf<String?>(null) }
    var copyReal by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.new_simulation)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    name, { name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true,
                    placeholder = { Text(stringResource(R.string.sim_name_hint)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.sim_link_activity), style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                ActivityChoices(events, eventUid) { uid ->
                    eventUid = uid
                    if (uid != null && name.isBlank()) name = events.firstOrNull { it.uid == uid }?.name.orEmpty()
                }
                if (eventUid != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.sim_copy_real))
                            Text(stringResource(R.string.sim_copy_real_help), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(copyReal, { copyReal = it })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onCreate(name, eventUid, copyReal) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.create)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** "None", then every activity, as radio rows. */
@Composable
private fun ActivityChoices(events: List<Event>, selected: String?, onSelect: (String?) -> Unit) {
    Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
        (listOf<Event?>(null) + events).forEach { e ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onSelect(e?.uid) }.padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = selected == e?.uid, onClick = { onSelect(e?.uid) })
                Text(e?.let { "★ " + it.name } ?: stringResource(R.string.sim_no_activity), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// ---------------------------------------------------------------- Editor

/** One simulation: expected gain, plan vs real, then the income and expense lines (tap to change). */
@Composable
fun SimulationScreen(nav: Nav, id: String, viewModel: SimulationViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val simulations by viewModel.simulations.collectAsStateWithLifecycle()
    val facts by viewModel.activities.collectAsStateWithLifecycle()
    val s = simulations.firstOrNull { it.id == id } ?: return
    var editingLine by remember { mutableStateOf<SimLine?>(null) }
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var linking by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val copyName = stringResource(R.string.sim_copy_name, s.name)
    val money: (Long, Boolean) -> String = { v, signed -> formatAriary(v, signed) }
    val event = facts.byUid(s.eventUid)

    Refreshable {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                ScreenHeader(s.name, subtitle = stringResource(R.string.sim_badge), onBack = { nav.back() }) {
                    Box {
                        RoundIconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, stringResource(R.string.more)) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.rename)) },
                                leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, null) },
                                onClick = { menu = false; renaming = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.sim_link_activity)) },
                                leadingIcon = { Icon(Icons.Outlined.Event, null) },
                                onClick = { menu = false; linking = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.history)) },
                                leadingIcon = { Icon(Icons.Outlined.History, null) },
                                onClick = { menu = false; nav.history(HistoryEntity.SIMULATION, s.id, s.name) })
                            DropdownMenuItem(text = { Text(stringResource(R.string.sim_duplicate)) },
                                leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                                onClick = { menu = false; nav.simulation(viewModel.duplicate(s, copyName)) })
                            DropdownMenuItem(text = { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                onClick = { menu = false; confirmDelete = true })
                        }
                    }
                }
            }
            item { GainHero(s, event, money) }
            if (event != null) {
                facts.real[event.uid]?.let { real -> item { PlanVsReal(s, real, money) } }
            }
            listOf(MovementType.IN, MovementType.OUT).forEach { side ->
                item(key = "side-$side") {
                    SideCard(s, side, money, onAdd = { editingLine = SimLine(label = "", type = side, unitAmount = 0, position = s.nextPosition) }, onEdit = { editingLine = it })
                }
            }
            val (changedAt, changedBy) = s.lastChange
            if (changedBy.isNotBlank()) {
                item {
                    Text(
                        stringResource(R.string.last_change_by, changedBy, formatDate(
                            java.time.Instant.ofEpochMilli(changedAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                        )),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }
    }

    editingLine?.let { line ->
        LineDialog(
            initial = line,
            isNew = s.lines.none { it.id == line.id },
            onDismiss = { editingLine = null },
            onSave = { viewModel.saveLine(s, it); editingLine = null },
            onDelete = { viewModel.deleteLine(s, line.id); editingLine = null },
        )
    }
    if (renaming) {
        NameDialog(stringResource(R.string.rename), initial = s.name, onDismiss = { renaming = false }) {
            viewModel.save(s.copy(name = it.trim())); renaming = false
        }
    }
    if (linking) {
        var choice by remember { mutableStateOf(s.eventUid) }
        AlertDialog(
            onDismissRequest = { linking = false },
            title = { Text(stringResource(R.string.sim_link_activity)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.sim_link_help), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ActivityChoices(facts.events, choice) { choice = it }
                }
            },
            confirmButton = { DialogActions(onCancel = { linking = false }, onSave = { viewModel.save(s.copy(eventUid = choice)); linking = false }) },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.sim_delete_title, s.name)) },
            text = { Text(stringResource(R.string.sim_delete_text)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; nav.back(); viewModel.delete(s.id) }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Expected gain (big), margin, then income and expenses side by side with their bars. */
@Composable
private fun GainHero(s: Simulation, event: Event?, money: (Long, Boolean) -> String) {
    val c = Cash.colors
    val t = s.totals
    HeroSurface {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(if (t.net >= 0) R.string.sim_expected_gain else R.string.sim_expected_loss), Modifier.weight(1f),
                color = c.onHero.copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge)
            InfoHint(stringResource(R.string.sim_hint), title = stringResource(R.string.sim_expected_gain), tint = c.onHero)
        }
        Text(money(t.net, true), color = c.onHero, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(
            listOfNotNull(
                s.margin?.let { stringResource(R.string.sim_margin, formatPercent(it)) },
                event?.let { "★ " + it.name },
            ).joinToString(" · ").ifEmpty { stringResource(R.string.sim_badge) },
            color = c.onHero.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(14.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.heroShade).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val max = maxOf(t.totalIn, t.totalOut).coerceAtLeast(1)
            BarRow(stringResource(R.string.total_in), t.totalIn.toFloat() / max, c.income, money(t.totalIn, false), c.onHero)
            BarRow(stringResource(R.string.total_out), t.totalOut.toFloat() / max, c.expense, money(t.totalOut, false), c.onHero)
        }
    }
}

/** Planned, real and gap for income, expenses and gain of the linked activity. */
@Composable
private fun PlanVsReal(s: Simulation, real: EventTotal, money: (Long, Boolean) -> String) {
    val plan = s.totals
    val r = real.totals
    SectionCard(title = stringResource(R.string.sim_vs_real), info = stringResource(R.string.sim_vs_real_help)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
            Spacer(Modifier.weight(1.1f))
            listOf(R.string.sim_planned, R.string.sim_real, R.string.sim_gap).forEach {
                Text(stringResource(it), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
            }
        }
        // Gap = real − planned: more income or a better gain is good, more expenses is not.
        CompareRow(stringResource(R.string.total_in), plan.totalIn, r.totalIn, money, higherIsBetter = true)
        CompareRow(stringResource(R.string.total_out), plan.totalOut, r.totalOut, money, higherIsBetter = false)
        HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
        CompareRow(stringResource(R.string.sim_gain), plan.net, r.net, money, higherIsBetter = true, bold = true)
    }
}

@Composable
private fun CompareRow(label: String, planned: Long, real: Long, money: (Long, Boolean) -> String, higherIsBetter: Boolean, bold: Boolean = false) {
    val gap = real - planned
    val good = if (higherIsBetter) gap >= 0 else gap <= 0
    val weight = if (bold) FontWeight.Bold else FontWeight.Medium
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1.1f), style = MaterialTheme.typography.bodyMedium, fontWeight = weight, maxLines = 1)
        Text(money(planned, bold), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, fontWeight = weight,
            textAlign = TextAlign.End, maxLines = 1)
        Text(money(real, bold), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, fontWeight = weight,
            textAlign = TextAlign.End, maxLines = 1)
        Text(money(gap, true), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
            color = if (gap == 0L) MaterialTheme.colorScheme.onSurfaceVariant else if (good) Cash.colors.income else Cash.colors.expense,
            textAlign = TextAlign.End, maxLines = 1)
    }
}

/** Card of one side (expected income or expenses): header with its total and "+", then its lines. */
@Composable
private fun SideCard(s: Simulation, side: MovementType, money: (Long, Boolean) -> String, onAdd: () -> Unit, onEdit: (SimLine) -> Unit) {
    val color = sideColor(side, Cash.colors)
    val lines = s.lines.filter { it.type == side }
    val total = lines.sumOf { it.total }
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.18f), color.copy(alpha = 0.04f))))
                    .padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(color.copy(alpha = 0.85f), color))),
                    contentAlignment = Alignment.Center,
                ) { Icon(sideIcon(side), null, tint = Color.White, modifier = Modifier.size(22.dp)) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(if (side == MovementType.IN) R.string.sim_income else R.string.sim_expenses),
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(money(total, false), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = color)
                }
                FilledTonalIconButton(
                    onClick = onAdd,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = color.copy(alpha = 0.16f), contentColor = color),
                ) { Icon(Icons.Outlined.Add, stringResource(if (side == MovementType.IN) R.string.sim_add_income else R.string.sim_add_expense)) }
            }
            if (lines.isEmpty()) {
                Text(
                    stringResource(R.string.sim_empty_lines),
                    Modifier.fillMaxWidth().clickable(onClick = onAdd).padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            lines.forEachIndexed { i, l ->
                if (i > 0) HorizontalDivider(Modifier.padding(start = 66.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                LineRow(s, l, color, money, total) { onEdit(l) }
            }
            if (lines.isNotEmpty()) Spacer(Modifier.height(4.dp))
        }
    }
}

/** A line: share of its side, label, "150 × 5 000 Ar", total; break-even under an income sold by the unit. */
@Composable
private fun LineRow(s: Simulation, l: SimLine, color: Color, money: (Long, Boolean) -> String, sideTotal: Long, onClick: () -> Unit) {
    val share = if (sideTotal > 0) l.total.toFloat() / sideTotal else 0f
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(color.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Text(formatPercent(share), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(l.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.sim_qty_detail, l.quantity, money(l.unitAmount, false)),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (l.quantity > 1) {
                s.breakEven(l)?.let { n ->
                    Text(
                        if (n == 0) stringResource(R.string.sim_break_even_covered) else stringResource(R.string.sim_break_even, n),
                        style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold,
                        color = if (n <= l.quantity) Cash.colors.income else Cash.colors.expense,
                    )
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(money(l.total, false), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
    }
}

/** Label, unit amount and quantity (with − / +), total shown as they are typed. */
@Composable
private fun LineDialog(initial: SimLine, isNew: Boolean, onDismiss: () -> Unit, onSave: (SimLine) -> Unit, onDelete: () -> Unit) {
    var label by remember { mutableStateOf(initial.label) }
    var unitText by remember { mutableStateOf(if (initial.unitAmount > 0) initial.unitAmount.toString() else "") }
    var qty by remember { mutableIntStateOf(initial.quantity.coerceAtLeast(1)) }
    var qtyText by remember { mutableStateOf(qty.toString()) }
    val unit = parseAriary(unitText) ?: 0L
    val color = sideColor(initial.type, Cash.colors)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(
                when {
                    !isNew -> R.string.sim_line_edit
                    initial.type == MovementType.IN -> R.string.sim_add_income
                    else -> R.string.sim_add_expense
                }
            ))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    label, { label = it }, label = { Text(stringResource(R.string.label)) }, singleLine = true,
                    placeholder = { Text(stringResource(if (initial.type == MovementType.IN) R.string.sim_in_hint else R.string.sim_out_hint)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    unitText, { unitText = it.filter(Char::isDigit).take(13) },
                    label = { Text(stringResource(R.string.sim_unit_amount)) }, suffix = { Text("Ar") }, singleLine = true,
                    visualTransformation = ThousandsTransformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.sim_quantity), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    FilledTonalIconButton(onClick = { qty = (qty - 1).coerceAtLeast(1); qtyText = qty.toString() }) {
                        Icon(Icons.Outlined.Remove, null)
                    }
                    OutlinedTextField(
                        qtyText,
                        { t -> qtyText = t.filter(Char::isDigit).take(6); t.toIntOrNull()?.takeIf { it > 0 }?.let { qty = it } },
                        singleLine = true, modifier = Modifier.width(84.dp),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.Center),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    FilledTonalIconButton(onClick = { qty += 1; qtyText = qty.toString() }) { Icon(Icons.Outlined.Add, null) }
                }
                Surface(shape = RoundedCornerShape(14.dp), color = color.copy(alpha = 0.12f), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.total), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                        Text(formatAriary(unit * qty), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
                    }
                }
            }
        },
        confirmButton = {
            DialogActions(
                onCancel = onDismiss,
                onSave = { onSave(initial.copy(label = label.trim(), unitAmount = unit, quantity = qty)) },
                saveEnabled = label.isNotBlank() && unit > 0,
                onDelete = if (isNew) null else onDelete,
            )
        },
    )
}
