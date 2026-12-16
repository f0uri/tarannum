package com.youssef.tarannum

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * The token sheet, as approved: the same colours, the same type scale, the same radii as سكون
 * and شوف.
 *
 * No lineHeight is set on Arabic: the font's own leading is what keeps the diacritics off the
 * line above, and a fixed line height is what used to cut them.
 */
object Tokens {
    val Red = Color(0xFFFA2D48)
    val Green = Color(0xFF34C759)
    val InkDark = Color(0xFFFFFFFF)
    val PageDark = Color(0xFF000000)
    val CardDark = Color(0xFF1C1C1E)
    val FieldDark = Color(0x33EBEBF5)
    val MutedDark = Color(0x99EBEBF5)
    /** The floating mini player and bottom bar, a shade off the page so they read as above it. */
    val FloatDark = Color(0xF21C1C1E)
}

val PlexArabic = FontFamily(
    Font(R.font.ibm_plex_sans_arabic_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_arabic_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_arabic_semibold, FontWeight.SemiBold),
    Font(R.font.ibm_plex_sans_arabic_bold, FontWeight.Bold)
)

private val TarannumType = Typography(
    displaySmall = TextStyle(fontFamily = PlexArabic, fontWeight = FontWeight.SemiBold, fontSize = 34.sp),
    titleMedium = TextStyle(fontFamily = PlexArabic, fontWeight = FontWeight.Medium, fontSize = 17.sp),
    bodyMedium = TextStyle(fontFamily = PlexArabic, fontWeight = FontWeight.Normal, fontSize = 14.sp),
    labelSmall = TextStyle(fontFamily = PlexArabic, fontWeight = FontWeight.Normal, fontSize = 13.sp)
)

private val Dark = darkColorScheme(
    primary = Tokens.Red,
    secondary = Tokens.Green,
    background = Tokens.PageDark,
    surface = Tokens.CardDark,
    onBackground = Tokens.InkDark,
    onSurface = Tokens.InkDark,
    surfaceVariant = Tokens.FieldDark,
    onSurfaceVariant = Tokens.MutedDark
)

@Composable
fun TarannumTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Dark, typography = TarannumType, content = content)
}
