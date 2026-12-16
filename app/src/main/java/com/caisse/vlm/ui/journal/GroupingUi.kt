package com.caisse.vlm.ui.journal

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.caisse.vlm.R
import com.caisse.vlm.data.MovementType
import com.caisse.vlm.ui.components.formatDate
import com.caisse.vlm.ui.components.formatMonth
import com.caisse.vlm.ui.components.formatPercent
import com.caisse.vlm.ui.theme.Cash

/** Indentation of one nesting level. */
private val LevelIndent: Dp = 14.dp

val GroupPart.icon: ImageVector
    get() = when (this) {
        is GroupPart.Month, is GroupPart.Day -> Icons.Outlined.CalendarMonth
        is GroupPart.Class -> Icons.Outlined.Category
        is GroupPart.Activity -> Icons.Outlined.Event
        GroupPart.Opening -> Icons.Outlined.History
    }

/** Color identifying a group: the accent for a classification, the tertiary for an activity. */
@Composable
fun LineGroup.color(): Color = when (part) {
    is GroupPart.Month, is GroupPart.Day -> MaterialTheme.colorScheme.primary
    is GroupPart.Class -> if (part.classification == null) MaterialTheme.colorScheme.outline else Cash.colors.accent
    is GroupPart.Activity -> if (part.event == null) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.tertiary
    GroupPart.Opening -> MaterialTheme.colorScheme.outline
}

@Composable
fun partTitle(part: GroupPart): String = when (part) {
    is GroupPart.Month -> formatMonth(part.month)
    is GroupPart.Day -> formatDate(part.date)
    is GroupPart.Class -> part.classification?.name ?: stringResource(R.string.unclassified)
    is GroupPart.Activity -> part.event?.let { "★ " + it.name } ?: stringResource(R.string.no_event)
    GroupPart.Opening -> stringResource(R.string.type_opening)
}

/** "3 movements · 46 % of income", or "· 33 % of February 2023" inside another group. */
@Composable
fun LineGroup.caption(parent: LineGroup?): String {
    val count = pluralStringResource(R.plurals.n_movements, lines.size, lines.size)
    val share = formatPercent(share)
    val shareText = when {
        type == null -> return count
        parent != null -> stringResource(R.string.share_of_group, share, partTitle(parent.part))
        type == MovementType.IN -> stringResource(R.string.share_of_income, share)
        else -> stringResource(R.string.share_of_expenses, share)
    }
    return "$count · $shareText"
}

/**
 * Shifts [content] right under its [ancestors], drawing one continuous guide line per level (like a
 * tree): colored for a classification or an activity, neutral for a date.
 */
@Composable
fun Nested(ancestors: List<LineGroup>, content: @Composable () -> Unit) {
    if (ancestors.isEmpty()) return content()
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Spacer(Modifier.width(6.dp))
        ancestors.forEach { a ->
            val c = if (a.collapsible) a.color().copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
            Box(Modifier.width(3.dp).fillMaxHeight().background(c))
            Spacer(Modifier.width(LevelIndent - 3.dp))
        }
        Box(Modifier.weight(1f)) { content() }
    }
}

@Composable
private fun Chevron(expanded: Boolean) = Icon(
    if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
    stringResource(if (expanded) R.string.collapse else R.string.expand),
    tint = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun Net(net: Long, money: (Long, Boolean) -> String, big: Boolean) = Text(
    money(net, true),
    style = if (big) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelLarge,
    fontWeight = FontWeight.SemiBold,
    color = if (net >= 0) Cash.colors.income else Cash.colors.expense,
)

/**
 * Outermost group: banner tinted with its color, separated from the previous group by a gap and a line.
 * Tapping a foldable one opens or folds it ([expanded] null: not foldable).
 */
@Composable
fun BannerGroupHeader(
    g: LineGroup,
    first: Boolean,
    expanded: Boolean?,
    money: (Long, Boolean) -> String,
    onToggle: () -> Unit,
) {
    val color = g.color()
    Column(Modifier.fillMaxWidth()) {
        if (!first) {
            Spacer(Modifier.height(6.dp))
            HorizontalDivider(Modifier.padding(horizontal = 8.dp), thickness = 2.dp, color = MaterialTheme.colorScheme.outlineVariant)
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(color.copy(alpha = 0.14f))
                .clickable(enabled = expanded != null, onClick = onToggle)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(4.dp).height(32.dp).clip(MaterialTheme.shapes.small).background(color))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(30.dp).clip(CircleShape).background(color.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
                Icon(g.part.icon, null, Modifier.size(18.dp), tint = color)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(partTitle(g.part), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(g.caption(null), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Net(g.totals.net, money, big = true)
            if (expanded != null) Chevron(expanded)
        }
    }
}

/** Header of a group nested in another one; [expanded] null: not foldable (dates). */
@Composable
fun GroupHeader(
    g: LineGroup,
    parent: LineGroup,
    expanded: Boolean?,
    money: (Long, Boolean) -> String,
    onToggle: () -> Unit,
) {
    val color = g.color()
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
            .clickable(enabled = expanded != null, onClick = onToggle)
            .padding(start = 4.dp, end = if (expanded != null) 0.dp else 6.dp, top = 10.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(g.part.icon, null, Modifier.size(18.dp), tint = color)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(partTitle(g.part), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                color = if (g.collapsible) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(g.caption(parent), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Net(g.totals.net, money, big = false)
        if (expanded != null) Chevron(expanded)
    }
}
