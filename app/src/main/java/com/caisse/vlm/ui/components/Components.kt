package com.caisse.vlm.ui.components

import androidx.compose.material3.ButtonDefaults
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.outlined.Info
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.CallMade
import androidx.compose.material.icons.automirrored.outlined.CallReceived
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.caisse.vlm.R
import com.caisse.vlm.data.Movement
import com.caisse.vlm.data.MovementType
import com.caisse.vlm.ui.theme.Cash

/** Page background: a soft gradient of the theme at the top. */
@Composable
fun PageBackground(content: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                0f to Cash.colors.pageGradient.first(),
                0.35f to Cash.colors.pageGradient.last(),
                1f to Cash.colors.pageGradient.last(),
            )
        ),
    ) {
        // Text drawn straight on the page (titles) follows the theme, dark themes included.
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) { content() }
    }
}

/** The VLM 67ha logo in a white ring (the logo is drawn on white). */
@Composable
fun VlmLogo(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(CircleShape).background(Color.White)
            .border(2.dp, Cash.colors.accent.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painterResource(R.drawable.vlm_logo),
            contentDescription = stringResource(R.string.logo_description),
            modifier = Modifier.size(size * 0.92f),
            contentScale = ContentScale.Fit,
        )
    }
}

/** Top of the main screens: logo, app name and whom the app belongs to. */
@Composable
fun BrandHeader(modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        VlmLogo(48.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.brand_title), style = MaterialTheme.typography.titleLarge,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(R.string.brand_subtitle), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        actions()
    }
}

/** Title of a screen, with an optional back arrow and trailing actions. */
@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            Surface(
                onClick = onBack, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.size(42.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back))
                }
            }
            Spacer(Modifier.width(12.dp))
        } else {
            VlmLogo(40.dp)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        actions()
    }
}

/** Rounded card of the app (flat, hairline border). */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    action: (@Composable () -> Unit)? = null,
    contentPadding: Dp = 18.dp,
    /** Explanation shown by an "i" next to the title (what the figures and percentages mean). */
    info: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Column(Modifier.padding(contentPadding)) {
            if (title != null || action != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(title.orEmpty(), Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium)
                            if (info != null) InfoHint(info, title = title)
                        }
                        if (subtitle != null) {
                            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    action?.invoke()
                }
                Spacer(Modifier.height(10.dp))
            }
            content()
        }
    }
}

/**
 * Background of the balance card: the theme gradient with the glossy light of the logo's sphere
 * and a faint cross, the VLM emblem.
 */
@Composable
fun HeroSurface(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = Cash.colors
    Box(
        modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp))
            .background(Brush.linearGradient(c.heroGradient))
    ) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            drawCircle(Brush.radialGradient(listOf(c.heroGlow, Color.Transparent), Offset(w * 0.92f, h * 0.05f), w * 0.55f),
                radius = w * 0.55f, center = Offset(w * 0.92f, h * 0.05f))
            drawCircle(c.heroGlow.copy(alpha = c.heroGlow.alpha * 0.35f), radius = w * 0.42f, center = Offset(w * 1.02f, h * 0.95f))
            // Cross of the logo, very faint, on the right.
            val len = minOf(h * 0.42f, w * 0.26f)
            val arm = len * 0.3f
            val cx = w - len * 0.75f
            val cy = len * 0.8f
            val cross = c.onHero.copy(alpha = 0.07f)
            drawRoundRect(cross, Offset(cx - arm / 2, cy - len / 2), Size(arm, len), CornerRadius(arm / 4))
            drawRoundRect(cross, Offset(cx - len / 2, cy - arm / 2), Size(len, arm), CornerRadius(arm / 4))
        }
        Column(Modifier.padding(22.dp), content = content)
    }
}

@Composable
fun movementColor(type: MovementType): Color = when (type) {
    MovementType.IN -> Cash.colors.income
    MovementType.OUT -> Cash.colors.expense
    MovementType.OPENING -> MaterialTheme.colorScheme.primary
}

fun typeLabel(type: MovementType): Int = when (type) {
    MovementType.IN -> R.string.type_in
    MovementType.OUT -> R.string.type_out
    MovementType.OPENING -> R.string.type_opening
}

/** Rounded-square icon telling money in, money out, or balance carried over. */
@Composable
fun MovementIcon(type: MovementType, size: Dp = 42.dp) {
    val color = movementColor(type)
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.34f)).background(color.copy(alpha = 0.13f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            when (type) {
                MovementType.IN -> Icons.AutoMirrored.Outlined.CallReceived
                MovementType.OUT -> Icons.AutoMirrored.Outlined.CallMade
                MovementType.OPENING -> Icons.Outlined.AccountBalanceWallet
            },
            contentDescription = stringResource(typeLabel(type)),
            tint = color,
            modifier = Modifier.size(size * 0.5f),
        )
    }
}

/** Small rounded label (classification, activity). */
@Composable
fun Tag(text: String, color: Color = MaterialTheme.colorScheme.primary, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * One cash-book line: icon, label, classification / activity, signed amount and, when meaningful,
 * the balance right after it.
 */
@Composable
fun MovementRow(
    movement: Movement,
    classificationName: String?,
    eventName: String?,
    onClick: () -> Unit,
    balanceAfter: Long? = null,
    hidden: Boolean = false,
    /** Rows not grouped under a month header show the year too. */
    showYear: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MovementIcon(movement.type)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                movement.label.ifBlank { stringResource(typeLabel(movement.type)) },
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (showYear) formatDate(movement.date) else formatDayMonth(movement.date), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                when {
                    classificationName != null -> Tag(classificationName, modifier = Modifier.weight(1f, fill = false))
                    movement.type != MovementType.OPENING ->
                        Tag(stringResource(R.string.unclassified), MaterialTheme.colorScheme.tertiary, Modifier.weight(1f, fill = false))
                }
            }
            if (eventName != null) {
                Spacer(Modifier.height(2.dp))
                Tag("★ $eventName", MaterialTheme.colorScheme.secondary)
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                if (hidden) HIDDEN_AMOUNT else formatAriary(movement.signedAmount, signed = movement.type != MovementType.OPENING),
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
                color = movementColor(movement.type),
            )
            if (balanceAfter != null) {
                Text(
                    stringResource(R.string.balance_after, if (hidden) HIDDEN_AMOUNT else formatAriary(balanceAfter)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Big round icon + text shown when a list is empty. */
@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.AccountBalanceWallet, null, tint = MaterialTheme.colorScheme.primary) }
        Spacer(Modifier.height(12.dp))
        Text(
            text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** Horizontal proportion bar (reports). */
@Composable
fun ShareBar(share: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    Box(
        modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        if (share > 0f) {
            Box(
                Modifier.fillMaxWidth(share.coerceIn(0.02f, 1f)).height(height).clip(RoundedCornerShape(50))
                    .background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.75f), color)))
            )
        }
    }
}

/** Icon button drawn as a soft circle (header actions). */
@Composable
fun RoundIconButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.size(42.dp)) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

/**
 * Small "i": tapping it explains what is shown (what a percentage is relative to, how a total is computed…).
 */
@Composable
fun InfoHint(text: String, modifier: Modifier = Modifier, title: String? = null, tint: Color = MaterialTheme.colorScheme.primary) {
    var open by remember { mutableStateOf(false) }
    Box(
        modifier.size(32.dp).clip(CircleShape).clickable { open = true },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Outlined.Info, stringResource(R.string.hint_title), tint = tint.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            icon = { Icon(Icons.Outlined.Info, null) },
            title = { Text(title ?: stringResource(R.string.hint_title)) },
            text = { Text(text, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.ok)) } },
        )
    }
}

/**
 * Buttons of an edit dialog on one line: "Delete" on the left (when [onDelete] is given), "Cancel" and
 * "Save" on the right. Goes in the dialog's confirmButton slot, with no dismissButton.
 */
@Composable
fun DialogActions(
    onCancel: () -> Unit,
    onSave: () -> Unit,
    saveEnabled: Boolean = true,
    onDelete: (() -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (onDelete != null) {
            TextButton(onClick = onDelete, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                Icon(Icons.Outlined.Delete, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.delete))
            }
        }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
        TextButton(onClick = onSave, enabled = saveEnabled) { Text(stringResource(R.string.save)) }
    }
}
