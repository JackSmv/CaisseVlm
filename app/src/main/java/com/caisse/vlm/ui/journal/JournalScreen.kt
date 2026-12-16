package com.caisse.vlm.ui.journal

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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.caisse.vlm.R
import com.caisse.vlm.data.MovementType
import com.caisse.vlm.data.Totals
import com.caisse.vlm.ui.AppViewModelProvider
import com.caisse.vlm.ui.JournalRequest
import com.caisse.vlm.ui.Nav
import com.caisse.vlm.ui.components.EmptyState
import com.caisse.vlm.ui.components.FilterBar
import com.caisse.vlm.ui.components.HIDDEN_AMOUNT
import com.caisse.vlm.ui.components.MovementRow
import com.caisse.vlm.ui.components.Refreshable
import com.caisse.vlm.ui.components.ScreenHeader
import com.caisse.vlm.ui.components.SectionCard
import com.caisse.vlm.ui.components.formatAriary
import com.caisse.vlm.ui.components.formatMonth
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
    val hidden by viewModel.hideAmounts.collectAsStateWithLifecycle()
    val money: (Long, Boolean) -> String = { v, signed -> if (hidden) HIDDEN_AMOUNT else formatAriary(v, signed) }

    Refreshable {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                ScreenHeader(
                    stringResource(R.string.tab_journal),
                    subtitle = stringResource(R.string.journal_subtitle),
                    onBack = if (request != null) ({ nav.back() }) else null,
                )
            }
            item { FilterBar(view, viewModel::setView) }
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
            item {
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
            item { TotalsStrip(state.totals, state.count, money) }
            if (state.loaded && state.count == 0) {
                item { EmptyState(stringResource(R.string.empty_filtered)) }
            }
            state.groups.forEach { group ->
                item(key = "m" + group.month) {
                    SectionCard(contentPadding = 10.dp) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(formatMonth(group.month), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                            Text(money(group.totals.net, true), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                                color = if (group.totals.net >= 0) Cash.colors.income else Cash.colors.expense)
                        }
                        group.lines.forEach { line ->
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
        }
    }
}
