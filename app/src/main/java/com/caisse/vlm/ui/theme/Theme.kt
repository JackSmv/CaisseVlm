package com.caisse.vlm.ui.theme

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import com.caisse.vlm.R

/** Colors Material's scheme does not cover: money in / out, the balance card ("hero") and its glow. */
@Immutable
data class CashColors(
    val income: Color,
    val expense: Color,
    /** Hero card background, top-left to bottom-right. */
    val heroGradient: List<Color>,
    /** Soft light spots on the hero card (the glossy sphere of the VLM logo). */
    val heroGlow: Color,
    val onHero: Color,
    /** Translucent tiles inside the hero card. */
    val heroShade: Color,
    /** Highlight color: active filters, badges, the central "+" button. */
    val accent: Color,
    val onAccent: Color,
    /** Page background gradient (top -> bottom). */
    val pageGradient: List<Color>,
    val isDark: Boolean,
)

/** Themes offered in Settings, all drawn from the VLM 67ha logo (royal blue, sky blue, white). */
enum class AppTheme(val key: String, @StringRes val labelRes: Int, @StringRes val descriptionRes: Int) {
    AZUR("azur", R.string.theme_azur, R.string.theme_azur_desc),
    MIDNIGHT("midnight", R.string.theme_midnight, R.string.theme_midnight_desc),
    GLACIER("glacier", R.string.theme_glacier, R.string.theme_glacier_desc),
    ROYAL("royal", R.string.theme_royal, R.string.theme_royal_desc);

    companion object {
        fun fromKey(key: String?): AppTheme = entries.firstOrNull { it.key == key } ?: AZUR
    }
}

/** Selected theme, stored in the preferences; changing it recomposes the app immediately. */
object ThemeStore {
    private const val PREFS = "settings"
    private const val KEY_THEME = "theme"

    var theme by mutableStateOf(AppTheme.AZUR)
        private set

    fun init(context: Context) {
        theme = AppTheme.fromKey(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_THEME, null))
    }

    fun change(context: Context, value: AppTheme) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(KEY_THEME, value.key) }
        theme = value
    }
}

private val VlmBlue = Color(0xFF1D5FEF)
private val VlmSky = Color(0xFF74A0EB)
private val VlmIce = Color(0xFFB1CCF3)

private data class Palette(val scheme: ColorScheme, val cash: CashColors)

private fun palette(theme: AppTheme): Palette = when (theme) {
    AppTheme.AZUR -> Palette(
        lightColorScheme(
            primary = VlmBlue, onPrimary = Color.White,
            primaryContainer = Color(0xFFDCE7FF), onPrimaryContainer = Color(0xFF001A4D),
            secondary = Color(0xFF3F6FD8), onSecondary = Color.White,
            secondaryContainer = Color(0xFFE3ECFF), onSecondaryContainer = Color(0xFF0B2A66),
            tertiary = Color(0xFFE08A00), tertiaryContainer = Color(0xFFFFE8C2), onTertiaryContainer = Color(0xFF4A2C00),
            background = Color(0xFFF3F7FF), onBackground = Color(0xFF0E1B33),
            surface = Color(0xFFF3F7FF), onSurface = Color(0xFF0E1B33),
            surfaceVariant = Color(0xFFE4EBF7), onSurfaceVariant = Color(0xFF55627A),
            surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
            surfaceContainer = Color(0xFFEAF0FB), surfaceContainerHigh = Color(0xFFE1E9F8),
            outlineVariant = Color(0xFFD5DEEE),
        ),
        CashColors(
            income = Color(0xFF12A36B), expense = Color(0xFFE5484D),
            heroGradient = listOf(Color(0xFF0A36B0), VlmBlue, Color(0xFF4E8BF5)),
            heroGlow = Color(0x55FFFFFF), onHero = Color.White, heroShade = Color(0x29FFFFFF),
            accent = VlmBlue, onAccent = Color.White,
            pageGradient = listOf(Color(0xFFE3ECFF), Color(0xFFF3F7FF)), isDark = false,
        ),
    )
    AppTheme.MIDNIGHT -> Palette(
        darkColorScheme(
            primary = Color(0xFF8FB2FF), onPrimary = Color(0xFF002A78),
            primaryContainer = Color(0xFF1B3A8A), onPrimaryContainer = Color(0xFFDCE7FF),
            secondary = VlmSky, onSecondary = Color(0xFF00225E),
            secondaryContainer = Color(0xFF16295A), onSecondaryContainer = Color(0xFFDCE7FF),
            tertiary = Color(0xFFFFC56B), tertiaryContainer = Color(0xFF4A3400), onTertiaryContainer = Color(0xFFFFE8C2),
            background = Color(0xFF060D20), onBackground = Color(0xFFE3EAFA),
            surface = Color(0xFF060D20), onSurface = Color(0xFFE3EAFA),
            surfaceVariant = Color(0xFF1A2646), onSurfaceVariant = Color(0xFF9AA8C7),
            surfaceContainerLowest = Color(0xFF0A142E), surfaceContainerLow = Color(0xFF0E1A3A),
            surfaceContainer = Color(0xFF13214A), surfaceContainerHigh = Color(0xFF1A2A58),
            outlineVariant = Color(0xFF24345F),
        ),
        CashColors(
            income = Color(0xFF4ADE9B), expense = Color(0xFFFF7A7F),
            heroGradient = listOf(Color(0xFF0B1C52), Color(0xFF1546C8), Color(0xFF2E6BFF)),
            heroGlow = Color(0x4D8FB2FF), onHero = Color.White, heroShade = Color(0x1FFFFFFF),
            accent = Color(0xFF3D7BFF), onAccent = Color.White,
            pageGradient = listOf(Color(0xFF0B1A45), Color(0xFF060D20)), isDark = true,
        ),
    )
    AppTheme.GLACIER -> Palette(
        lightColorScheme(
            primary = Color(0xFF2A6FDB), onPrimary = Color.White,
            primaryContainer = Color(0xFFE1ECFD), onPrimaryContainer = Color(0xFF0B2A66),
            secondary = Color(0xFF00A3C4), onSecondary = Color.White,
            secondaryContainer = Color(0xFFD9F4FA), onSecondaryContainer = Color(0xFF003845),
            tertiary = Color(0xFF7A5AF8), tertiaryContainer = Color(0xFFEDE7FF), onTertiaryContainer = Color(0xFF2A1A6B),
            background = Color(0xFFFAFCFF), onBackground = Color(0xFF13233F),
            surface = Color(0xFFFAFCFF), onSurface = Color(0xFF13233F),
            surfaceVariant = Color(0xFFEAF1FB), onSurfaceVariant = Color(0xFF5A6A85),
            surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
            surfaceContainer = Color(0xFFF0F5FD), surfaceContainerHigh = Color(0xFFE6EEFA),
            outlineVariant = Color(0xFFDCE5F2),
        ),
        CashColors(
            income = Color(0xFF0E9F6E), expense = Color(0xFFE0525A),
            heroGradient = listOf(Color(0xFFE1E8F4), VlmIce, Color(0xFF9DBFF2)),
            heroGlow = Color(0x99FFFFFF), onHero = Color(0xFF0B2A66), heroShade = Color(0x66FFFFFF),
            accent = Color(0xFF2A6FDB), onAccent = Color.White,
            pageGradient = listOf(Color(0xFFEAF2FF), Color(0xFFFAFCFF)), isDark = false,
        ),
    )
    AppTheme.ROYAL -> Palette(
        lightColorScheme(
            primary = Color(0xFF123A9C), onPrimary = Color.White,
            primaryContainer = Color(0xFFDDE5FA), onPrimaryContainer = Color(0xFF051A52),
            secondary = Color(0xFFB07D00), onSecondary = Color.White,
            secondaryContainer = Color(0xFFFFEDB8), onSecondaryContainer = Color(0xFF3A2900),
            tertiary = Color(0xFFB07D00), tertiaryContainer = Color(0xFFFFEDB8), onTertiaryContainer = Color(0xFF3A2900),
            background = Color(0xFFFBF8F1), onBackground = Color(0xFF15192B),
            surface = Color(0xFFFBF8F1), onSurface = Color(0xFF15192B),
            surfaceVariant = Color(0xFFEFEADF), onSurfaceVariant = Color(0xFF62606B),
            surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
            surfaceContainer = Color(0xFFF4EFE4), surfaceContainerHigh = Color(0xFFEDE6D8),
            outlineVariant = Color(0xFFE3DCCD),
        ),
        CashColors(
            income = Color(0xFF15885C), expense = Color(0xFFC8373D),
            heroGradient = listOf(Color(0xFF071E5E), Color(0xFF123A9C), Color(0xFF1D5FEF)),
            heroGlow = Color(0x40F5C542), onHero = Color.White, heroShade = Color(0x24FFFFFF),
            accent = Color(0xFFF2B705), onAccent = Color(0xFF231800),
            pageGradient = listOf(Color(0xFFF3ECDA), Color(0xFFFBF8F1)), isDark = false,
        ),
    )
}

/** Colors of [theme] for previews (theme picker). */
fun previewColors(theme: AppTheme): CashColors = palette(theme).cash

private val LocalCash = staticCompositionLocalOf { palette(AppTheme.AZUR).cash }

/** App colors of the selected theme. */
object Cash {
    val colors: CashColors
        @Composable @ReadOnlyComposable get() = LocalCash.current
}

private val AppTypography = Typography().let { t ->
    t.copy(
        displaySmall = t.displaySmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp),
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.Bold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.Bold),
        labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.3.sp),
    )
}

@Composable
fun CaisseTheme(content: @Composable () -> Unit) {
    val p = palette(ThemeStore.theme)
    CompositionLocalProvider(LocalCash provides p.cash) {
        MaterialTheme(
            colorScheme = p.scheme,
            typography = AppTypography,
            shapes = Shapes(
                extraSmall = RoundedCornerShape(8.dp),
                small = RoundedCornerShape(12.dp),
                medium = RoundedCornerShape(20.dp),
                large = RoundedCornerShape(28.dp),
                extraLarge = RoundedCornerShape(32.dp),
            ),
            content = content,
        )
    }
}
