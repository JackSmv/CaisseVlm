package com.caisse.vlm

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import com.caisse.vlm.i18n.L10n
import com.caisse.vlm.ui.CaisseApp
import com.caisse.vlm.ui.theme.AppTheme
import com.caisse.vlm.ui.theme.CaisseTheme
import com.caisse.vlm.ui.theme.ThemeStore

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(L10n.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val dark = ThemeStore.theme == AppTheme.MIDNIGHT
            // Status / navigation bar icons must stay readable on the theme's background.
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            CaisseTheme { CaisseApp() }
        }
    }
}
