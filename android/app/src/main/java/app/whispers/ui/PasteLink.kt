package app.whispers.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.whispers.*
import kotlinx.coroutines.launch

/** Side-menu content: the "paste a link" entry plus quick jumps. */
@Composable
fun MenuDrawer(onPasteLink: () -> Unit, onGoLibrary: () -> Unit, onGoSettings: () -> Unit) {
    Column(
        Modifier
            .fillMaxHeight()
            .width(300.dp)
            .background(WColors.Paper)
            .padding(horizontal = 18.dp)
    ) {
        Spacer(Modifier.height(28.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(WColors.Terra),
                contentAlignment = Alignment.Center,
            ) { WIcon(WIcons.Logo, null, tint = WColors.OnTerra, size = 24.dp) }
            Spacer(Modifier.width(12.dp))
            Text(t("app_name"), size = 20, weight = FontWeight.Bold, display = true)
        }
        Spacer(Modifier.height(24.dp))

        @Composable
        fun item(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onClick)
                    .padding(horizontal = 12.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WIcon(icon, null, tint = WColors.Terra, size = 21.dp)
                Spacer(Modifier.width(12.dp))
                Text(label, size = 15, weight = FontWeight.Bold)
            }
            Spacer(Modifier.height(4.dp))
        }

        item(WIcons.Link, t("paste_link"), onPasteLink)
        item(WIcons.Books, t("library"), onGoLibrary)
        item(WIcons.Gear, t("settings"), onGoSettings)
    }
}

/** Dialog: paste a link, we extract the audio and open it as a book. */
@Composable
fun PasteLinkDialog(onDismiss: () -> Unit, onOpen: (BookSummary, AudioSource) -> Unit) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var link by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var errMsg by remember { mutableStateOf<String?>(null) }
    // resolve strings here: t() is composable and submit() is not
    val errBad = t("link_err_bad")
    val errYoutube = t("link_err_youtube")
    val errNoAudio = t("link_err_no_audio")
    val errFetch = t("link_err_fetch")

    fun submit() {
        val u = link.trim()
        if (!u.startsWith("https://") && !u.startsWith("http://")) {
            errMsg = errBad
            return
        }
        busy = true
        errMsg = null
        scope.launch {
            runCatching { Api.book("lnk", u) }
                .onSuccess { d ->
                    val src = AudioSource("lnk", u, d.cover)
                    onOpen(
                        BookSummary("lnk:" + u, d.title, d.author, d.cover, d.language, null, listOf(src)),
                        src,
                    )
                }
                .onFailure { e ->
                    busy = false
                    val m = e.message ?: ""
                    errMsg = when {
                        "youtube_blocked" in m -> errYoutube
                        "no_audio" in m -> errNoAudio
                        "bad_link" in m -> errBad
                        else -> errFetch
                    }
                }
        }
    }

    Dialog(onDismissRequest = { if (!busy) onDismiss() }) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(WColors.Paper)
                .padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WIcon(WIcons.Link, null, tint = WColors.Terra, size = 22.dp)
                Spacer(Modifier.width(10.dp))
                Text(t("paste_link"), size = 18, weight = FontWeight.Bold, display = true)
            }
            Spacer(Modifier.height(6.dp))
            Text(t("paste_link_sub"), size = 12, color = WColors.Muted, weight = FontWeight.Medium, lineHeight = 17)
            Spacer(Modifier.height(14.dp))

            Row(
                Modifier
                    .fillMaxWidth()
                    .wCard(16.dp)
                    .border(1.5.dp, if (link.isNotEmpty()) WColors.Terra else WColors.Line, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    if (link.isEmpty()) Text(t("paste_link_hint"), size = 13, color = WColors.Muted)
                    BasicTextField(
                        value = link,
                        onValueChange = { link = it; errMsg = null },
                        singleLine = true,
                        enabled = !busy,
                        textStyle = TextStyle(color = WColors.Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = BodyFont),
                        cursorBrush = SolidColor(WColors.Terra),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { submit() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text(
                    t("paste_btn"), size = 12, weight = FontWeight.ExtraBold, color = WColors.Terra,
                    modifier = Modifier.clickable(enabled = !busy) {
                        clipboard.getText()?.text?.let { link = it; errMsg = null }
                    },
                )
            }

            errMsg?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, size = 12, color = WColors.TerraDeep, weight = FontWeight.Bold)
            }
            if (busy) {
                Spacer(Modifier.height(12.dp))
                Text(t("link_loading"), size = 13, color = WColors.Muted, weight = FontWeight.Medium)
            }

            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                WChip(t("fetch_btn"), icon = WIcons.Spark, active = true, onClick = if (busy) null else ({ submit() }))
            }
        }
    }
}
