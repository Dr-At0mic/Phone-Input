package app.phoneinput.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/** Fonts ship as assets (src/commonFonts/fonts, shared with the desktop app). */
@Composable
actual fun loadPmFonts(): PmFonts {
    val assets = LocalContext.current.applicationContext.assets
    return remember(assets) { pmFonts(assets) }
}

private fun pmFonts(assets: android.content.res.AssetManager): PmFonts {
    fun f(name: String, w: FontWeight) = Font("fonts/$name.ttf", assets, w)
    return PmFonts(
        display = FontFamily(f("spacegrotesk_semibold", FontWeight.SemiBold), f("spacegrotesk_bold", FontWeight.Bold)),
        body = FontFamily(
            f("inter_regular", FontWeight.Normal), f("inter_medium", FontWeight.Medium),
            f("inter_semibold", FontWeight.SemiBold), f("inter_bold", FontWeight.Bold),
        ),
        mono = FontFamily(f("jetbrainsmono_medium", FontWeight.Medium), f("jetbrainsmono_medium", FontWeight.Normal)),
    )
}
