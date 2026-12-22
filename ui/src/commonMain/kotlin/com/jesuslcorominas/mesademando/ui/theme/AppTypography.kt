package com.jesuslcorominas.mesademando.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.barlow_condensed_bold
import com.jesuslcorominas.mesademando.ui.resources.barlow_condensed_semibold
import com.jesuslcorominas.mesademando.ui.resources.inter_variable
import org.jetbrains.compose.resources.Font

/** The two families of the design: Barlow Condensed for headings and figures, Inter for the rest. */
internal enum class AppFont(
    /** Family name as `tokens.json` writes it. */
    val tokenName: String,
) {
    BARLOW_CONDENSED("Barlow Condensed"),
    INTER("Inter"),
}

/** A text style of `tokens.json`, in the units Compose uses. */
internal data class TypeToken(
    val font: AppFont,
    val sizeSp: Float,
    val weight: Int,
    /** Line height as a multiple of the font size. */
    val lineHeight: Float,
    val letterSpacingEm: Float = 0f,
    val uppercase: Boolean = false,
)

/** Interface text styles of `tokens.json`, by token name; the map styles belong to the board. */
internal object AppType {
    val tokens: Map<String, TypeToken> =
        mapOf(
            "display-lg" to TypeToken(AppFont.BARLOW_CONDENSED, 64f, 700, 0.9f),
            "headline-lg" to TypeToken(AppFont.BARLOW_CONDENSED, 42f, 700, 1.0f),
            "headline-md" to TypeToken(AppFont.BARLOW_CONDENSED, 28f, 600, 1.1f),
            "title-lg" to TypeToken(AppFont.BARLOW_CONDENSED, 22f, 600, 1.15f),
            "title-md" to TypeToken(AppFont.INTER, 16f, 600, 1.3f),
            "title-sm" to TypeToken(AppFont.BARLOW_CONDENSED, 17f, 600, 1.1f),
            "body-lg" to TypeToken(AppFont.INTER, 16f, 400, 1.5f),
            "body-md" to TypeToken(AppFont.INTER, 14f, 400, 1.45f),
            "body-sm" to TypeToken(AppFont.INTER, 13f, 400, 1.45f),
            "label-lg" to TypeToken(AppFont.INTER, 14f, 600, 1.2f),
            "label-md" to TypeToken(AppFont.INTER, 12f, 500, 1.2f),
            "label-sm" to TypeToken(AppFont.INTER, 11f, 600, 1.2f, letterSpacingEm = 0.12f, uppercase = true),
        )
}

@Composable
private fun fontFamilies(): Map<AppFont, FontFamily> =
    mapOf(
        AppFont.BARLOW_CONDENSED to
            FontFamily(
                Font(Res.font.barlow_condensed_semibold, FontWeight.SemiBold),
                Font(Res.font.barlow_condensed_bold, FontWeight.Bold),
            ),
        // Inter is a variable font: one file, one Font per weight the design uses.
        AppFont.INTER to
            FontFamily(
                Font(Res.font.inter_variable, FontWeight.Normal),
                Font(Res.font.inter_variable, FontWeight.Medium),
                Font(Res.font.inter_variable, FontWeight.SemiBold),
            ),
    )

/** Text styles of the app built from [AppType]; uppercase ones are applied by the components. */
internal class AppTextStyles(
    private val styles: Map<String, TextStyle>,
) {
    operator fun get(token: String): TextStyle = styles.getValue(token)

    val displayLg get() = this["display-lg"]
    val headlineLg get() = this["headline-lg"]
    val headlineMd get() = this["headline-md"]
    val titleLg get() = this["title-lg"]
    val titleMd get() = this["title-md"]
    val titleSm get() = this["title-sm"]
    val bodyLg get() = this["body-lg"]
    val bodyMd get() = this["body-md"]
    val bodySm get() = this["body-sm"]
    val labelLg get() = this["label-lg"]
    val labelMd get() = this["label-md"]
    val labelSm get() = this["label-sm"]

    fun toMaterial(): Typography =
        Typography(
            displayLarge = displayLg,
            displayMedium = displayLg,
            displaySmall = headlineLg,
            headlineLarge = headlineLg,
            headlineMedium = headlineMd,
            headlineSmall = titleLg,
            titleLarge = titleLg,
            titleMedium = titleMd,
            titleSmall = titleSm,
            bodyLarge = bodyLg,
            bodyMedium = bodyMd,
            bodySmall = bodySm,
            labelLarge = labelLg,
            labelMedium = labelMd,
            labelSmall = labelSm,
        )
}

@Composable
internal fun rememberAppTextStyles(): AppTextStyles {
    val families = fontFamilies()
    return AppTextStyles(
        AppType.tokens.mapValues { (_, token) ->
            TextStyle(
                fontFamily = families.getValue(token.font),
                fontSize = token.sizeSp.sp,
                fontWeight = FontWeight(token.weight),
                lineHeight = token.lineHeight.em,
                letterSpacing = token.letterSpacingEm.em,
            )
        },
    )
}
