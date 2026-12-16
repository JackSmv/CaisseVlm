package com.caisse.vlm.ui.home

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CallMade
import androidx.compose.material.icons.automirrored.outlined.CallReceived
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.caisse.vlm.R
import com.caisse.vlm.data.ClassTotal
import com.caisse.vlm.data.MovementType
import com.caisse.vlm.data.ViewFilter
import com.caisse.vlm.ui.AppViewModelProvider
import com.caisse.vlm.ui.Nav
import com.caisse.vlm.ui.components.BrandHeader
import com.caisse.vlm.ui.components.EmptyState
import com.caisse.vlm.ui.components.FilterBar
import com.caisse.vlm.ui.components.HIDDEN_AMOUNT
import com.caisse.vlm.ui.components.HeroSurface
import com.caisse.vlm.ui.components.MovementRow
import com.caisse.vlm.ui.components.Refreshable
import com.caisse.vlm.ui.components.RoundIconButton
import com.caisse.vlm.ui.components.SectionCard
import com.caisse.vlm.ui.components.GraduatedBar
import com.caisse.vlm.ui.components.InfoHint
import com.caisse.vlm.ui.components.formatPercent
import com.caisse.vlm.ui.components.formatAriary
import com.caisse.vlm.ui.components.formatDate
import com.caisse.vlm.ui.components.periodLabel
import com.caisse.vlm.ui.theme.Cash

@Composable
fun HomeScreen(nav: Nav, viewModel: HomeViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val hidden by viewModel.hideAmounts.collectAsStateWithLifecycle()
    val money: (Long) -> String = { if (hidden) HIDDEN_AMOUNT else formatAriary(it) }

    Refreshable {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                BrandHeader {
                    RoundIconButton(onClick = viewModel::toggleHidden) {
                        Icon(
                            if (hidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            stringResource(if (hidden) R.string.show_amounts else R.string.hide_amounts),
                        )
                    }
                }
            }
            item { FilterBar(filter, viewModel::setFilter) }
            item { Hero(state, money, hidden) }
            if (state.unclassified > 0 && filter.classificationId == null) {
                item {
                    Surface(
                        onClick = { nav.journal(ViewFilter(filter.period, ViewFilter.UNCLASSIFIED, filter.eventId)) },
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.tertiary),
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Outlined.Label, null, tint = Color.White) }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    pluralStringResource(R.plurals.unclassified_count, state.unclassified, state.unclassified),
                                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                                Text(
                                    stringResource(R.string.unclassified_hint), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            }
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                        }
                    }
                }
            }
            if (state.topOut.isNotEmpty() || state.topIn.isNotEmpty()) {
                item {
                    SectionCard(
                        title = stringResource(R.string.where_money_goes),
                        info = stringResource(R.string.hint_home_top),
                        subtitle = periodLabel(filter.period),
                        action = { TextButton(onClick = { nav.journal(filter) }) { Text(stringResource(R.string.see_all)) } },
                    ) {
                        TopList(stringResource(R.string.total_out), state.topOut, Cash.colors.expense, money) { c ->
                            nav.journal(filter.copy(classificationId = c ?: ViewFilter.UNCLASSIFIED), MovementType.OUT)
                        }
                        if (state.topIn.isNotEmpty()) Spacer(Modifier.height(12.dp))
                        TopList(stringResource(R.string.total_in), state.topIn, Cash.colors.income, money) { c ->
                            nav.journal(filter.copy(classificationId = c ?: ViewFilter.UNCLASSIFIED), MovementType.IN)
                        }
                    }
                }
            }
            item {
                SectionCard(
                    title = stringResource(R.string.recent_movements),
                    action = { TextButton(onClick = { nav.journal(filter) }) { Text(stringResource(R.string.see_all)) } },
                    contentPadding = 12.dp,
                ) {
                    if (state.loaded && state.recent.isEmpty()) {
                        EmptyState(stringResource(if (state.isEmpty) R.string.empty_home else R.string.empty_period))
                    }
                    state.recent.forEach { line ->
                        MovementRow(
                            movement = line.movement,
                            classificationName = line.movement.classificationId?.let { state.classifications[it]?.name },
                            eventName = line.movement.eventId?.let { state.events[it]?.name },
                            onClick = { nav.editMovement(line.movement.id) },
                            hidden = hidden,
                            showYear = true,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Hero(state: HomeState, money: (Long) -> String, hidden: Boolean) {
    val c = Cash.colors
    val f = state.filter
    HeroSurface {
        if (f.hasSelection) {
            // A classification / activity is selected: its result over the period, not the cash balance.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.selection_result), Modifier.weight(1f), color = c.onHero.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.labelLarge)
                InfoHint(stringResource(R.string.hint_selection), title = stringResource(R.string.selection_result), tint = c.onHero)
            }
            Text(
                if (hidden) HIDDEN_AMOUNT else formatAriary(state.totals.net, signed = true),
                color = c.onHero, style = MaterialTheme.typography.displaySmall, maxLines = 1,
            )
            Text(
                pluralStringResource(R.plurals.n_movements, state.count, state.count) + " · " + periodLabel(f.period),
                color = c.onHero.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall,
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.cash_balance), Modifier.weight(1f), color = c.onHero.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.labelLarge)
                InfoHint(stringResource(R.string.hint_balance), title = stringResource(R.string.cash_balance), tint = c.onHero)
            }
            Text(money(state.balance), color = c.onHero, style = MaterialTheme.typography.displaySmall, maxLines = 1)
            Text(
                stringResource(R.string.as_of, formatDate(state.balanceDate)),
                color = c.onHero.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall,
            )
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HeroStat(Icons.AutoMirrored.Outlined.CallReceived, stringResource(R.string.total_in), money(state.totals.totalIn), Modifier.weight(1f))
            HeroStat(Icons.AutoMirrored.Outlined.CallMade, stringResource(R.string.total_out), money(state.totals.totalOut), Modifier.weight(1f))
            HeroStat(Icons.Outlined.SwapVert, stringResource(R.string.result),
                if (hidden) HIDDEN_AMOUNT else formatAriary(state.totals.net, signed = true), Modifier.weight(1f))
        }
    }
}

@Composable
private fun HeroStat(icon: ImageVector, label: String, value: String, modifier: Modifier) {
    val c = Cash.colors
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(c.heroShade).padding(horizontal = 10.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = c.onHero, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, color = c.onHero.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
        Spacer(Modifier.height(4.dp))
        Text(value, color = c.onHero, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TopList(title: String, rows: List<ClassTotal>, color: Color, money: (Long) -> String, onClick: (Long?) -> Unit) {
    if (rows.isEmpty()) return
    Text(title, style = MaterialTheme.typography.labelLarge, color = color)
    rows.forEach { r ->
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onClick(r.classification?.id) }
            .padding(vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(r.classification?.name ?: stringResource(R.string.unclassified), Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(money(r.amount), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                GraduatedBar(r.share, color, Modifier.weight(1f), height = 6.dp)
                Spacer(Modifier.width(8.dp))
                Text(formatPercent(r.share), Modifier.width(40.dp), style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold, color = color, textAlign = TextAlign.End, maxLines = 1)
            }
        }
    }
}
