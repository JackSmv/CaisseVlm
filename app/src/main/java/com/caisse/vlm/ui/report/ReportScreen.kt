package com.caisse.vlm.ui.report

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.caisse.vlm.R
import com.caisse.vlm.data.Bucket
import com.caisse.vlm.data.ClassTotal
import com.caisse.vlm.data.MovementType
import com.caisse.vlm.data.Period
import com.caisse.vlm.data.PeriodReport
import com.caisse.vlm.data.ViewFilter
import com.caisse.vlm.i18n.L10n
import com.caisse.vlm.ui.AppViewModelProvider
import com.caisse.vlm.ui.Nav
import com.caisse.vlm.ui.components.EmptyState
import com.caisse.vlm.ui.components.FilterBar
import com.caisse.vlm.ui.components.HIDDEN_AMOUNT
import com.caisse.vlm.ui.components.HeroSurface
import com.caisse.vlm.ui.components.Refreshable
import com.caisse.vlm.ui.components.ScreenHeader
import com.caisse.vlm.ui.components.SectionCard
import com.caisse.vlm.ui.components.ShareBar
import com.caisse.vlm.ui.components.formatAriary
import com.caisse.vlm.ui.components.formatPercent
import com.caisse.vlm.ui.components.periodLabel
import com.caisse.vlm.ui.theme.Cash
import java.time.format.TextStyle

@Composable
fun ReportScreen(nav: Nav, viewModel: ReportViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val hidden by viewModel.hideAmounts.collectAsStateWithLifecycle()
    val money: (Long) -> String = { if (hidden) HIDDEN_AMOUNT else formatAriary(it) }
    val signed: (Long) -> String = { if (hidden) HIDDEN_AMOUNT else formatAriary(it, signed = true) }
    val report = state.report

    Refreshable {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { ScreenHeader(stringResource(R.string.tab_report), subtitle = stringResource(R.string.report_subtitle)) }
            item { FilterBar(filter, viewModel::setFilter) }
            if (state.loaded && report == null) {
                item { EmptyState(stringResource(R.string.empty_report)) }
            }
            if (report != null) {
                item { Summary(report, money, signed) }
                if (report.timeline.isNotEmpty()) {
                    item {
                        Timeline(report, money, signed) { bucket ->
                            viewModel.setFilter(
                                filter.copy(period = bucket.month?.let { Period.Month(it) } ?: Period.Year(bucket.year!!))
                            )
                        }
                    }
                }
                item {
                    ClassCard(stringResource(R.string.in_by_classification), report.inByClass, Cash.colors.income, money) { c ->
                        nav.journal(filter.copy(classificationId = c ?: ViewFilter.UNCLASSIFIED), MovementType.IN)
                    }
                }
                item {
                    ClassCard(stringResource(R.string.out_by_classification), report.outByClass, Cash.colors.expense, money) { c ->
                        nav.journal(filter.copy(classificationId = c ?: ViewFilter.UNCLASSIFIED), MovementType.OUT)
                    }
                }
                if (report.byEvent.isNotEmpty()) {
                    item {
                        SectionCard(title = stringResource(R.string.by_event)) {
                            report.byEvent.forEach { e ->
                                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                    .clickable { nav.journal(filter.copy(eventId = e.event.id)) }.padding(vertical = 8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("★ " + e.event.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(signed(e.totals.net), fontWeight = FontWeight.Bold,
                                            color = if (e.totals.net >= 0) Cash.colors.income else Cash.colors.expense)
                                    }
                                    Text(stringResource(R.string.in_out_detail, money(e.totals.totalIn), money(e.totals.totalOut)),
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Summary(report: PeriodReport, money: (Long) -> String, signed: (Long) -> String) {
    val c = Cash.colors
    HeroSurface {
        Text(periodLabel(report.filter.period), color = c.onHero.copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge)
        if (report.filter.hasSelection) {
            Text(signed(report.totals.net), color = c.onHero, style = MaterialTheme.typography.displaySmall, maxLines = 1)
            Text(stringResource(R.string.selection_result), color = c.onHero.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
        } else {
            Text(money(report.closingBalance), color = c.onHero, style = MaterialTheme.typography.displaySmall, maxLines = 1)
            Text(stringResource(R.string.closing_balance), color = c.onHero.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(14.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.heroShade).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!report.filter.hasSelection) SummaryLine(stringResource(R.string.opening_balance), money(report.openingBalance))
            SummaryLine("+ " + stringResource(R.string.total_in), money(report.totals.totalIn))
            SummaryLine("− " + stringResource(R.string.total_out), money(report.totals.totalOut))
            SummaryLine(stringResource(R.string.result), signed(report.totals.net), bold = true)
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: String, bold: Boolean = false) {
    val c = Cash.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = c.onHero.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium)
        Text(value, color = c.onHero, fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.SemiBold)
    }
}

/** Months of a year (column chart) or years of all time (rows); tapping one opens that period. */
@Composable
private fun Timeline(report: PeriodReport, money: (Long) -> String, signed: (Long) -> String, onOpen: (Bucket) -> Unit) {
    val income = Cash.colors.income
    val expense = Cash.colors.expense
    val max = report.timeline.maxOfOrNull { maxOf(it.totals.totalIn, it.totals.totalOut) }?.coerceAtLeast(1) ?: 1
    val isYear = report.filter.period is Period.Year
    SectionCard(
        title = stringResource(if (isYear) R.string.by_month else R.string.by_year_title),
        subtitle = stringResource(R.string.tap_to_open),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Legend(income, stringResource(R.string.total_in))
            Legend(expense, stringResource(R.string.total_out))
        }
        Spacer(Modifier.height(10.dp))
        if (isYear) {
            val byMonth = report.timeline.associateBy { it.month!!.monthValue }
            Row(Modifier.fillMaxWidth().height(150.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..12).forEach { m ->
                    val b = byMonth[m]
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = b != null) { b?.let(onOpen) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Canvas(Modifier.weight(1f).fillMaxWidth()) {
                            val barW = size.width * 0.36f
                            val h = size.height
                            val inH = h * ((b?.totals?.totalIn ?: 0L).toFloat() / max)
                            val outH = h * ((b?.totals?.totalOut ?: 0L).toFloat() / max)
                            val r = CornerRadius(barW / 2)
                            drawRoundRect(income, Offset(size.width / 2 - barW - 1f, h - inH), Size(barW, inH), r)
                            drawRoundRect(expense, Offset(size.width / 2 + 1f, h - outH), Size(barW, outH), r)
                        }
                        Text(
                            java.time.Month.of(m).getDisplayName(TextStyle.NARROW_STANDALONE, L10n.locale),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (b != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            report.timeline.forEach { b ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Row(Modifier.fillMaxWidth().clickable { onOpen(b) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(com.caisse.vlm.ui.components.formatMonth(b.month!!), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(signed(b.totals.net), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium,
                        color = if (b.totals.net >= 0) income else expense)
                }
            }
        } else {
            report.timeline.forEach { b ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onOpen(b) }.padding(vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(b.year.toString(), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        b.closingBalance?.let {
                            Text(stringResource(R.string.balance_after, money(it)), style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    BarLine(b.totals.totalIn.toFloat() / max, income, money(b.totals.totalIn))
                    BarLine(b.totals.totalOut.toFloat() / max, expense, money(b.totals.totalOut))
                }
            }
        }
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun BarLine(share: Float, color: Color, value: String) {
    Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        ShareBar(share, color, Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text(value, Modifier.width(118.dp), style = MaterialTheme.typography.labelMedium, color = color,
            textAlign = TextAlign.End, maxLines = 1)
    }
}

@Composable
private fun ClassCard(title: String, rows: List<ClassTotal>, color: Color, money: (Long) -> String, onClick: (Long?) -> Unit) {
    SectionCard(title = title) {
        if (rows.isEmpty()) Text(stringResource(R.string.nothing_this_period), color = MaterialTheme.colorScheme.onSurfaceVariant)
        rows.forEach { r ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onClick(r.classification?.id) }
                .padding(vertical = 7.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        r.classification?.name ?: stringResource(R.string.unclassified),
                        Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (r.classification == null) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(money(r.amount), color = color, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ShareBar(r.share, color, Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        formatPercent(r.share) + " · " + pluralStringResource(R.plurals.n_movements, r.count, r.count),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
