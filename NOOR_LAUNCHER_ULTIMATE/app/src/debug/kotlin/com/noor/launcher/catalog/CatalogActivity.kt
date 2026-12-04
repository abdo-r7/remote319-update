package com.noor.launcher.catalog

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.LayoutDirection
import com.noor.launcher.core.designsystem.catalog.NoorCatalog
import com.noor.launcher.core.designsystem.component.GlassGroup
import com.noor.launcher.core.designsystem.component.GroupDivider
import com.noor.launcher.core.designsystem.component.NoorTopBar
import com.noor.launcher.core.designsystem.component.ToggleRow
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorTheme
import com.noor.launcher.core.model.IslamicAccent

/**
 * Debug builds only: NOOR's design-system catalog on the phone, to check every token and
 * component at the real density, refresh rate and font rendering. Not in release builds.
 *
 * adb shell am start -n com.noor.launcher.debug/com.noor.launcher.catalog.CatalogActivity
 */
class CatalogActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var dark by rememberSaveable { mutableStateOf(true) }
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            CatalogScreen(dark = dark, onDarkChange = { dark = it }, onBack = ::finish)
        }
    }
}

@Composable
private fun CatalogScreen(dark: Boolean, onDarkChange: (Boolean) -> Unit, onBack: () -> Unit) {
    var cyan by rememberSaveable { mutableStateOf(false) }
    var rtl by rememberSaveable { mutableStateOf(true) }
    val accent = if (cyan) IslamicAccent.NEON_CYAN else IslamicAccent.SACRED_GOLD
    NoorTheme(darkTheme = dark, islamicAccent = accent) {
        Box(Modifier.fillMaxSize().background(Noor.colors.background)) {
            NoorCatalog(
                modifier = Modifier.safeDrawingPadding(),
                demoDirection = if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                islamicAccent = accent,
                header = {
                    NoorTopBar("NOOR catalog", onBack = onBack, backLabel = "Back")
                    GlassGroup {
                        ToggleRow("Dark theme", checked = dark, onCheckedChange = onDarkChange, icon = NoorIcons.Crescent)
                        GroupDivider()
                        ToggleRow(
                            "Cyan Islamic accent",
                            checked = cyan,
                            onCheckedChange = { cyan = it },
                            icon = NoorIcons.Palette,
                            iconTint = Noor.colors.islamic,
                        )
                        GroupDivider()
                        ToggleRow("Components right-to-left", checked = rtl, onCheckedChange = { rtl = it }, icon = NoorIcons.Globe)
                    }
                },
            )
        }
    }
}
