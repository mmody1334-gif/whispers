package app.whispers

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

object WColors {
    val Paper = Color(0xFFF7EFE1)
    val Paper2 = Color(0xFFF2E7D3)
    val Card = Color(0xFFFFFBF2)
    val Line = Color(0xFFE7D8BF)
    val Ink = Color(0xFF322314)
    val Muted = Color(0xFF977F63)
    val Muted2 = Color(0xFFB7A184)
    val Terra = Color(0xFFC96F4A)
    val TerraDeep = Color(0xFFA8502F)
    val TerraSoft = Color(0xFFF4E0D4)
    val Olive = Color(0xFF7E8C5F)
    val OliveSoft = Color(0xFFE9ECDD)
    val OliveInk = Color(0xFF5B683F)
    val Gold = Color(0xFFD9A441)
    val GoldSoft = Color(0xFFF7ECD4)
    val GoldInk = Color(0xFF96700F)
    val BlueSoft = Color(0xFFE2E9EC)
    val BlueInk = Color(0xFF4A6A78)
    val RedSoft = Color(0xFFF5E2DE)
    val RedInk = Color(0xFF9C3D32)
    val OnTerra = Color(0xFFFFF6EC)
    // cover gradients (start, end) pairs
    val coverGradients = listOf(
        Color(0xFFC96F4A) to Color(0xFF7E3B22),
        Color(0xFF7E8C5F) to Color(0xFF42502F),
        Color(0xFFD9A441) to Color(0xFF8A5F1C),
        Color(0xFF8C5C74) to Color(0xFF4A2B3E),
        Color(0xFF5E7E8C) to Color(0xFF2E4550),
        Color(0xFFB4552F) to Color(0xFF6B2A16),
    )
}

val DisplayFont = FontFamily(Font(R.font.reemkufi, FontWeight.Bold))
val BodyFont = FontFamily(
    Font(R.font.tajawal_regular, FontWeight.Normal),
    Font(R.font.tajawal_medium, FontWeight.Medium),
    Font(R.font.tajawal_bold, FontWeight.Bold),
    Font(R.font.tajawal_extrabold, FontWeight.ExtraBold),
)

/** "en" or "ar" — one language across the whole app, chosen in Settings. */
val LocalLang = staticCompositionLocalOf { "en" }
