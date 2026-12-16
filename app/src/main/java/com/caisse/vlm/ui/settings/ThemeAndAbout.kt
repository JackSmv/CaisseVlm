package com.caisse.vlm.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.caisse.vlm.BuildConfig
import com.caisse.vlm.R
import com.caisse.vlm.ui.components.SectionCard
import com.caisse.vlm.ui.components.VlmLogo
import com.caisse.vlm.ui.theme.AppTheme
import com.caisse.vlm.ui.theme.ThemeStore
import com.caisse.vlm.ui.theme.previewColors

/** Who the app is for: the VLM 67ha logo, its motto and what the app does. */
@Composable
fun AboutCard() {
    SectionCard {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            VlmLogo(96.dp)
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.brand_title), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.motto), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                letterSpacing = MaterialTheme.typography.labelLarge.letterSpacing * 2)
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.about_text), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Theme choice, each shown as a small preview of its balance card. */
@Composable
fun ThemeSection() {
    val context = LocalContext.current
    SectionCard(title = stringResource(R.string.theme_title), subtitle = stringResource(R.string.theme_subtitle)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AppTheme.entries.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { theme ->
                        ThemeCard(theme, ThemeStore.theme == theme, Modifier.weight(1f)) { ThemeStore.change(context, theme) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeCard(theme: AppTheme, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = previewColors(theme)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = c.pageGradient.last(),
        border = BorderStroke(if (selected) 2.5.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Column(Modifier.padding(10.dp)) {
            Box(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(c.heroGradient))) {
                Canvas(Modifier.matchParentSize()) {
                    drawCircle(Brush.radialGradient(listOf(c.heroGlow, androidx.compose.ui.graphics.Color.Transparent),
                        Offset(size.width, 0f), size.width * 0.6f), radius = size.width * 0.6f, center = Offset(size.width, 0f))
                }
                Column(Modifier.padding(10.dp)) {
                    Box(Modifier.width(40.dp).height(6.dp).clip(CircleShape).background(c.onHero.copy(alpha = 0.6f)))
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.width(70.dp).height(12.dp).clip(CircleShape).background(c.onHero))
                }
                if (selected) {
                    Icon(Icons.Outlined.CheckCircle, null, tint = c.onHero, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(c.income))
                Spacer(Modifier.width(3.dp))
                Box(Modifier.size(10.dp).clip(CircleShape).background(c.expense))
                Spacer(Modifier.width(3.dp))
                Box(Modifier.size(10.dp).clip(CircleShape).background(c.accent))
            }
            Spacer(Modifier.height(6.dp))
            Text(stringResource(theme.labelRes), fontWeight = FontWeight.Bold, color = if (c.isDark) c.onHero else androidx.compose.ui.graphics.Color(0xFF0E1B33))
            Text(stringResource(theme.descriptionRes), style = MaterialTheme.typography.labelSmall,
                color = if (c.isDark) c.onHero.copy(alpha = 0.7f) else androidx.compose.ui.graphics.Color(0xFF55627A), maxLines = 2)
        }
    }
}
