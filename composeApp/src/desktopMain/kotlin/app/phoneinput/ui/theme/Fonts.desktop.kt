package app.phoneinput.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font

/** Fonts ship as classpath resources (src/commonFonts/fonts, shared with the Android app). */
@Composable
actual fun loadPmFonts(): PmFonts = remember {
    fun f(name: String, w: FontWeight) = Font(resource = "fonts/$name.ttf", weight = w)
    PmFonts(
        display = FontFamily(f("spacegrotesk_semibold", FontWeight.SemiBold), f("spacegrotesk_bold", FontWeight.Bold)),
        body = FontFamily(
            f("inter_regular", FontWeight.Normal), f("inter_medium", FontWeight.Medium),
            f("inter_semibold", FontWeight.SemiBold), f("inter_bold", FontWeight.Bold),
        ),
        mono = FontFamily(f("jetbrainsmono_medium", FontWeight.Medium), f("jetbrainsmono_medium", FontWeight.Normal)),
    )
}
