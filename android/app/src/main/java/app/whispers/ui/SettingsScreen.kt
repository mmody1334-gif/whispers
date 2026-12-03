package app.whispers.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.whispers.*
import app.whispers.R

@Composable
fun SettingsScreen(prefs: Prefs, lang: String, onLang: (String) -> Unit, themeMode: String, onTheme: (String) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(14.dp))
        Text(t("settings"), size = 21, weight = FontWeight.Bold, display = true)
        Spacer(Modifier.height(18.dp))

        // language — the app is fully one language, never mixed
        Column(Modifier.fillMaxWidth().wCard(22.dp).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WIcon(WIcons.Globe, null, tint = WColors.Terra, size = 21.dp)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(t("language"), size = 15, weight = FontWeight.ExtraBold)
                    Text(t("language_sub"), size = 11, color = WColors.Muted, weight = FontWeight.Medium)
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("en" to "English", "ar" to "العربية").forEach { (code, label) ->
                    val active = lang == code
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (active) WColors.Terra else WColors.Paper2)
                            .clickable { prefs.lang = code; onLang(code) }
                            .padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, size = 14, weight = FontWeight.ExtraBold, color = if (active) WColors.OnTerra else WColors.Ink)
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // appearance — light keeps the approved warm look; dark is its night twin
        Column(Modifier.fillMaxWidth().wCard(22.dp).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WIcon(if (themeMode == "dark") WIcons.Moon else WIcons.Sun, null, tint = WColors.Terra, size = 21.dp)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(t("appearance"), size = 15, weight = FontWeight.ExtraBold)
                    Text(t("appearance_sub"), size = 11, color = WColors.Muted, weight = FontWeight.Medium)
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("system" to t("theme_system"), "light" to t("theme_light"), "dark" to t("theme_dark")).forEach { (code, label) ->
                    val active = themeMode == code
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (active) WColors.Terra else WColors.Paper2)
                            .clickable { prefs.themeMode = code; onTheme(code) }
                            .padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, size = 14, weight = FontWeight.ExtraBold, color = if (active) WColors.OnTerra else WColors.Ink)
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // about
        Column(Modifier.fillMaxWidth().wCard(22.dp).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.whispers_mark), null, Modifier.size(26.dp))
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("whispers", size = 15, weight = FontWeight.Bold, display = true)
                    Text(t("sources_note"), size = 11, color = WColors.Muted, weight = FontWeight.Medium)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("${t("version")} ${BuildConfig.VERSION_NAME}", size = 11, color = WColors.Muted2, weight = FontWeight.Medium)
        }
        Spacer(Modifier.height(24.dp))
    }
}
