package app.whispers

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/**
 * App-wide palette. Light is the approved warm-paper look; Dark is a matching
 * warm espresso night theme (no pure black / no pure white). setDark() swaps
 * every color; because each value is Compose state, the whole UI recomposes.
 */
object WColors {
    var Paper by mutableStateOf(Color(0xFFF7EFE1)); private set
    var Paper2 by mutableStateOf(Color(0xFFF2E7D3)); private set
    var Card by mutableStateOf(Color(0xFFFFFBF2)); private set
    var Line by mutableStateOf(Color(0xFFE7D8BF)); private set
    var Ink by mutableStateOf(Color(0xFF322314)); private set
    var Muted by mutableStateOf(Color(0xFF977F63)); private set
    var Muted2 by mutableStateOf(Color(0xFFB7A184)); private set
    var Terra by mutableStateOf(Color(0xFFC96F4A)); private set
    var TerraDeep by mutableStateOf(Color(0xFFA8502F)); private set
    var TerraSoft by mutableStateOf(Color(0xFFF4E0D4)); private set
    var Olive by mutableStateOf(Color(0xFF7E8C5F)); private set
    var OliveSoft by mutableStateOf(Color(0xFFE9ECDD)); private set
    var OliveInk by mutableStateOf(Color(0xFF5B683F)); private set
    var Gold by mutableStateOf(Color(0xFFD9A441)); private set
    var GoldSoft by mutableStateOf(Color(0xFFF7ECD4)); private set
    var GoldInk by mutableStateOf(Color(0xFF96700F)); private set
    var BlueSoft by mutableStateOf(Color(0xFFE2E9EC)); private set
    var BlueInk by mutableStateOf(Color(0xFF4A6A78)); private set
    var OnTerra by mutableStateOf(Color(0xFFFFF6EC)); private set

    // generated-cover artwork stays the same in both themes
    val coverGradients = listOf(
        Color(0xFFC96F4A) to Color(0xFF7E3B22),
        Color(0xFF7E8C5F) to Color(0xFF42502F),
        Color(0xFFD9A441) to Color(0xFF8A5F1C),
        Color(0xFF8C5C74) to Color(0xFF4A2B3E),
        Color(0xFF5E7E8C) to Color(0xFF2E4550),
        Color(0xFFB4552F) to Color(0xFF6B2A16),
    )

    fun setDark(dark: Boolean) {
        if (dark) {
            // warm espresso night — deep browns, cream ink, softened brand
            Paper = Color(0xFF17100A)
            Paper2 = Color(0xFF201710)
            Card = Color(0xFF271B10)
            Line = Color(0xFF45331F)
            Ink = Color(0xFFF4E7D2)
            Muted = Color(0xFFA78C6D)
            Muted2 = Color(0xFF8A7457)
            Terra = Color(0xFFD47F5C)
            TerraDeep = Color(0xFFC0693F)
            TerraSoft = Color(0xFF352114)
            Olive = Color(0xFF9DAD7B)
            OliveSoft = Color(0xFF252B19)
            OliveInk = Color(0xFFAEBE88)
            Gold = Color(0xFFE0B04E)
            GoldSoft = Color(0xFF2E2410)
            GoldInk = Color(0xFFD9B45E)
            BlueSoft = Color(0xFF1D2930)
            BlueInk = Color(0xFF8FB3C2)
            OnTerra = Color(0xFFFFF6EC)
        } else {
            Paper = Color(0xFFF7EFE1)
            Paper2 = Color(0xFFF2E7D3)
            Card = Color(0xFFFFFBF2)
            Line = Color(0xFFE7D8BF)
            Ink = Color(0xFF322314)
            Muted = Color(0xFF977F63)
            Muted2 = Color(0xFFB7A184)
            Terra = Color(0xFFC96F4A)
            TerraDeep = Color(0xFFA8502F)
            TerraSoft = Color(0xFFF4E0D4)
            Olive = Color(0xFF7E8C5F)
            OliveSoft = Color(0xFFE9ECDD)
            OliveInk = Color(0xFF5B683F)
            Gold = Color(0xFFD9A441)
            GoldSoft = Color(0xFFF7ECD4)
            GoldInk = Color(0xFF96700F)
            BlueSoft = Color(0xFFE2E9EC)
            BlueInk = Color(0xFF4A6A78)
            OnTerra = Color(0xFFFFF6EC)
        }
    }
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
