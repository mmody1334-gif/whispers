package app.whispers.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.Slider
import androidx.compose.material.SliderDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.whispers.*
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun PlayerScreen(ui: PlayerUi, prefs: Prefs, onCollapse: () -> Unit) {
    val context = LocalContext.current
    var showSpeed by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var showAudioFx by remember { mutableStateOf(false) }
    var showBookmarkDialog by remember { mutableStateOf(false) }
    var bookmarkSavedToast by remember { mutableStateOf(false) }
    var barWidth by remember { mutableStateOf(0f) }
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    fun seekFromX(x: Float) {
        if (barWidth <= 0f || ui.durationMs <= 0L) return
        val raw = (x / barWidth).coerceIn(0f, 1f)
        val f = if (isRtl) 1f - raw else raw
        PlayerManager.seekMs((f * ui.durationMs).toLong())
    }

    LaunchedEffect(bookmarkSavedToast) {
        if (bookmarkSavedToast) {
            kotlinx.coroutines.delay(2000)
            bookmarkSavedToast = false
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            WIcon(WIcons.ChevronDown, "collapse", tint = WColors.Muted, modifier = Modifier.clickable { onCollapse() })
            Text(t("now_playing"), size = 12, weight = FontWeight.Bold, color = WColors.Muted)
            WIcon(
                WIcons.More,
                "more",
                tint = WColors.Muted,
                size = 20.dp,
                modifier = Modifier.clickable {
                    showAudioFx = !showAudioFx; showSpeed = false; showSleep = false; showQueue = false
                },
            )
        }
        Spacer(Modifier.height(18.dp))

        CoverImage(
            ui.cover, ui.bookTitle ?: "", ui.author, if (ui.gradIndex >= 0) ui.gradIndex else (ui.bookKey ?: "").hashCode().ushr(1) % WColors.coverGradients.size,
            Modifier.size(230.dp).shadow(26.dp, RoundedCornerShape(30.dp)), big = true,
        )
        Spacer(Modifier.height(18.dp))

        Text(ui.chapterTitle ?: ui.bookTitle ?: "", size = 20, weight = FontWeight.Bold, display = true, maxLines = 1)
        Text(
            listOfNotNull(ui.bookTitle, if (ui.chapterCount > 0) tf("of_chapters_fmt", ui.chapterIndex + 1, ui.chapterCount) else null).joinToString(" • "),
            size = 12, color = WColors.Muted, weight = FontWeight.Medium, maxLines = 1,
        )

        if (ui.error != null) {
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(WColors.TerraSoft)
                    .clickable { PlayerManager.toggle() }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(t("player_error"), size = 12, weight = FontWeight.Bold, color = WColors.TerraDeep, align = TextAlign.Center)
            }
        }
        if (bookmarkSavedToast) {
            Spacer(Modifier.height(8.dp))
            Text(t("bookmark_saved"), size = 12, weight = FontWeight.ExtraBold, color = WColors.OliveInk)
        }

        Spacer(Modifier.height(18.dp))

        // seekable whisper wave
        val frac = if (ui.durationMs > 0) (ui.positionMs.toFloat() / ui.durationMs).coerceIn(0f, 1f) else 0f
        Row(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .onSizeChanged { barWidth = it.width.toFloat() }
                .pointerInput(ui.durationMs, isRtl) {
                    detectTapGestures { offset -> seekFromX(offset.x) }
                }
                .pointerInput(ui.durationMs, isRtl) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        seekFromX(change.position.x)
                    }
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            val bars = 44
            for (i in 0 until bars) {
                val h = 8f + abs(sin(i * 0.55f) * 22f) + abs(sin(i * 1.7f) * 8f)
                val done = i < (bars * frac).toInt()
                Box(
                    Modifier
                        .weight(1f)
                        .height(h.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(
                            if (done) Brush.verticalGradient(listOf(WColors.Gold, WColors.Terra))
                            else Brush.verticalGradient(listOf(WColors.Line, WColors.Line))
                        )
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(fmtClock(ui.positionMs), size = 10, weight = FontWeight.Bold, color = WColors.Muted)
            Text(fmtClock(ui.durationMs.coerceAtLeast(0)), size = 10, weight = FontWeight.Bold, color = WColors.Muted)
        }

        Spacer(Modifier.height(16.dp))

        // main controls
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            WIcon(WIcons.Prev, "previous", tint = WColors.Ink.copy(alpha = 0.85f), size = 32.dp, modifier = Modifier.clickable { PlayerManager.prev() })
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { PlayerManager.back15() }) {
                WIcon(WIcons.Rewind, "-15s", tint = WColors.Ink.copy(alpha = 0.75f), size = 38.dp)
            }
            Box(
                Modifier
                    .size(70.dp)
                    .shadow(12.dp, CircleShape)
                    .clip(CircleShape)
                    .background(WColors.Terra)
                    .clickable { PlayerManager.toggle() },
                contentAlignment = Alignment.Center,
            ) {
                WIcon(if (ui.isPlaying) WIcons.Pause else WIcons.Play, "play", tint = WColors.OnTerra, size = 26.dp)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { PlayerManager.fwd30() }) {
                WIcon(WIcons.Forward, "+30s", tint = WColors.Ink.copy(alpha = 0.75f), size = 38.dp)
            }
            WIcon(WIcons.Next, "next", tint = WColors.Ink.copy(alpha = 0.85f), size = 32.dp, modifier = Modifier.clickable { PlayerManager.next() })
        }

        Spacer(Modifier.height(22.dp))

        // tools row
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            WChip("${ui.speed}×", WIcons.Gauge, active = showSpeed) {
                showSpeed = !showSpeed; showSleep = false; showQueue = false; showAudioFx = false
            }
            val sleepLabel = when {
                ui.sleepEndOfChapter -> t("sleep_end_chapter")
                ui.sleepAtMs != null -> tf("sleep_min_fmt", ((ui.sleepAtMs - System.currentTimeMillis()) / 60000).toInt().coerceAtLeast(1))
                else -> t("sleep_timer")
            }
            WChip(sleepLabel, WIcons.Moon, active = ui.sleepAtMs != null || ui.sleepEndOfChapter || showSleep) {
                showSleep = !showSleep; showSpeed = false; showQueue = false; showAudioFx = false
            }
            WChip(t("add_bookmark"), WIcons.Spark) {
                if (ui.bookKey != null) showBookmarkDialog = true
            }
            WChip(t("audio_fx"), WIcons.Logo, active = showAudioFx || ui.skipSilence || ui.loudnessBoost || ui.eqEnabled) {
                showAudioFx = !showAudioFx; showSpeed = false; showSleep = false; showQueue = false
            }
            if (ui.queue.size > 1) {
                WChip(t("queue"), WIcons.Queue, active = showQueue) {
                    showQueue = !showQueue; showSpeed = false; showSleep = false; showAudioFx = false
                }
            }
        }

        if (showQueue && ui.queue.size > 1) {
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .wCard(18.dp)
                    .padding(6.dp),
            ) {
                androidx.compose.foundation.lazy.LazyColumn {
                    items(ui.queue.size) { i ->
                        val current = i == ui.chapterIndex
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { PlayerManager.seekToChapter(i); showQueue = false }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("${i + 1}", size = 11, weight = FontWeight.ExtraBold, color = if (current) WColors.Terra else WColors.Muted2)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                ui.queue[i],
                                size = 13,
                                weight = if (current) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (current) WColors.TerraDeep else WColors.Ink,
                                maxLines = 1,
                                modifier = Modifier.weight(1f),
                            )
                            if (current) {
                                Spacer(Modifier.width(8.dp))
                                WIcon(WIcons.Logo, null, tint = WColors.Terra, size = 14.dp)
                            }
                        }
                    }
                }
            }
        }

        if (showSpeed) {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { s ->
                    WChip("${s}×", active = ui.speed == s) { PlayerManager.setSpeed(s); showSpeed = false }
                }
            }
        }

        if (showSleep) {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WChip(t("sleep_off"), active = ui.sleepAtMs == null && !ui.sleepEndOfChapter) { PlayerManager.setSleepTimer(null); showSleep = false }
                WChip(t("sleep_end_chapter"), active = ui.sleepEndOfChapter) { PlayerManager.setSleepEndOfChapter(); showSleep = false }
                listOf(5, 15, 30, 45, 60).forEach { m ->
                    WChip(tf("sleep_min_fmt", m), active = false) { PlayerManager.setSleepTimer(m); showSleep = false }
                }
            }
        }

        if (showAudioFx) {
            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth().wCard(18.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WChip(t("skip_silence"), active = ui.skipSilence) {
                        PlayerManager.setSkipSilence(context, !ui.skipSilence)
                    }
                    WChip(t("loudness_boost"), active = ui.loudnessBoost) {
                        PlayerManager.setLoudnessBoost(context, !ui.loudnessBoost)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(t("equalizer"), size = 13, weight = FontWeight.ExtraBold)
                    WChip(if (ui.eqEnabled) "ON" else "OFF", active = ui.eqEnabled) {
                        PlayerManager.setEqEnabled(context, !ui.eqEnabled)
                    }
                }
                val presetKeys = listOf("eq_normal", "eq_voice", "eq_podcast", "eq_bass", "eq_night", "eq_custom")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    presetKeys.forEachIndexed { idx, key ->
                        WChip(t(key), active = ui.eqEnabled && ui.eqPreset == idx) {
                            PlayerManager.setEqPreset(context, idx)
                        }
                    }
                }
                if (ui.eqEnabled && ui.eqPreset == 5) {
                    val bandLabels = listOf("60Hz", "230Hz", "910Hz", "3.6k", "14k")
                    bandLabels.forEachIndexed { idx, lbl ->
                        val lvl = ui.eqBands.getOrElse(idx) { 0 }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(lbl, size = 10, color = WColors.Muted, weight = FontWeight.Bold, modifier = Modifier.width(42.dp))
                            Slider(
                                value = lvl.toFloat(),
                                onValueChange = { PlayerManager.setEqBand(context, idx, it.roundToInt()) },
                                valueRange = -800f..800f,
                                colors = SliderDefaults.colors(
                                    thumbColor = WColors.Terra,
                                    activeTrackColor = WColors.Terra,
                                    inactiveTrackColor = WColors.Line,
                                ),
                                modifier = Modifier.weight(1f).height(28.dp),
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (showBookmarkDialog && ui.bookKey != null) {
        val bk = ui.bookKey
        var note by remember { mutableStateOf("") }
        Dialog(onDismissRequest = { showBookmarkDialog = false }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(WColors.Paper)
                    .padding(20.dp)
            ) {
                Text(t("add_bookmark"), size = 18, weight = FontWeight.Bold, display = true)
                Spacer(Modifier.height(6.dp))
                Text(
                    (ui.chapterTitle ?: tf("part_fmt", ui.chapterIndex + 1)) + " · " + fmtClock(ui.positionMs),
                    size = 12,
                    color = WColors.Muted,
                    weight = FontWeight.Bold,
                )
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .wCard(14.dp)
                        .border(1.dp, WColors.Line, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                ) {
                    if (note.isEmpty()) Text(t("bookmark_note_hint"), size = 13, color = WColors.Muted)
                    BasicTextField(
                        value = note,
                        onValueChange = { note = it },
                        textStyle = TextStyle(color = WColors.Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = BodyFont),
                        cursorBrush = SolidColor(WColors.Terra),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    WChip(t("save"), icon = WIcons.Check, active = true) {
                        prefs.addBookmark(
                            bookKey = bk,
                            bookTitle = ui.bookTitle ?: "",
                            chapterIndex = ui.chapterIndex,
                            chapterTitle = ui.chapterTitle,
                            positionMs = ui.positionMs,
                            note = note,
                        )
                        showBookmarkDialog = false
                        bookmarkSavedToast = true
                    }
                }
            }
        }
    }
}
