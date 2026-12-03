package app.whispers.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.whispers.*
import app.whispers.R

@Composable
fun SettingsScreen(prefs: Prefs, lang: String, onLang: (String) -> Unit, themeMode: String, onTheme: (String) -> Unit) {
    val context = LocalContext.current
    var goalMin by remember { mutableStateOf(prefs.dailyGoalMin) }
    var backupMsgKey by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { os ->
                    os.write(prefs.exportBackupJson().toByteArray(Charsets.UTF_8))
                }
            }.isSuccess
            backupMsgKey = if (ok) "backup_ok" else "backup_err"
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val ok = runCatching {
                val txt = context.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() } ?: ""
                prefs.importBackupJson(txt, merge = true)
            }.getOrDefault(false)
            backupMsgKey = if (ok) "backup_ok" else "backup_err"
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(14.dp))
        Text(t("settings"), size = 21, weight = FontWeight.Bold, display = true)
        Spacer(Modifier.height(18.dp))

        // Daily listening goal
        Column(Modifier.fillMaxWidth().wCard(22.dp).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WIcon(WIcons.Clock, null, tint = WColors.Terra, size = 21.dp)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(t("daily_goal"), size = 15, weight = FontWeight.ExtraBold)
                    Text(t("daily_goal_sub"), size = 11, color = WColors.Muted, weight = FontWeight.Medium)
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(10, 20, 30, 45, 60).forEach { m ->
                    WChip(tf("sleep_min_fmt", m), active = goalMin == m) {
                        goalMin = m
                        prefs.dailyGoalMin = m
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Local JSON Backup
        Column(Modifier.fillMaxWidth().wCard(22.dp).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WIcon(WIcons.Download, null, tint = WColors.Terra, size = 21.dp)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(t("backup_title"), size = 15, weight = FontWeight.ExtraBold)
                    Text(t("backup_sub"), size = 11, color = WColors.Muted, weight = FontWeight.Medium)
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(WColors.Terra)
                        .clickable { exportLauncher.launch("whispers-backup.json") }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(t("export_json"), size = 13, weight = FontWeight.ExtraBold, color = WColors.OnTerra)
                }
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(WColors.Paper2)
                        .clickable { importLauncher.launch(arrayOf("application/json", "*/*")) }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(t("import_json"), size = 13, weight = FontWeight.ExtraBold, color = WColors.Ink)
                }
            }
            backupMsgKey?.let { bk ->
                Spacer(Modifier.height(8.dp))
                Text(t(bk), size = 11, color = if (bk == "backup_ok") WColors.OliveInk else WColors.TerraDeep, weight = FontWeight.Bold)
            }
        }

        Spacer(Modifier.height(16.dp))

        // language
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

        // appearance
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
