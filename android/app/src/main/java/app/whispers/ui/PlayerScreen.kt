package app.whispers.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.whispers.*
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun PlayerScreen(ui: PlayerUi, onCollapse: () -> Unit) {
    var showSpeed by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            WIcon(WIcons.ChevronDown, "collapse", tint = WColors.Muted, modifier = Modifier.clickable { onCollapse() })
            Text(t("now_playing"), size = 12, weight = FontWeight.Bold, color = WColors.Muted)
            WIcon(WIcons.More, "more", tint = WColors.Muted, size = 20.dp)
        }
        Spacer(Modifier.height(18.dp))

        CoverImage(
            ui.cover, ui.bookTitle ?: "", ui.author, if (ui.gradIndex >= 0) ui.gradIndex else (ui.bookKey ?: "").hashCode().ushr(1) % WColors.coverGradients.size,
            Modifier.size(240.dp).shadow(26.dp, RoundedCornerShape(30.dp)), big = true,
        )
        Spacer(Modifier.height(20.dp))

        Text(ui.chapterTitle ?: ui.bookTitle ?: "", size = 20, weight = FontWeight.Bold, display = true, maxLines = 1)
        Text(
            listOfNotNull(ui.bookTitle, if (ui.chapterCount > 0) tf("of_chapters_fmt", ui.chapterIndex + 1, ui.chapterCount) else null).joinToString(" • "),
            size = 12, color = WColors.Muted, weight = FontWeight.Medium, maxLines = 1,
        )
        Spacer(Modifier.height(20.dp))

        // whisper wave (decorative bars following progress)
        val frac = if (ui.durationMs > 0) (ui.positionMs.toFloat() / ui.durationMs).coerceIn(0f, 1f) else 0f
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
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

        Spacer(Modifier.height(18.dp))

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

        Spacer(Modifier.height(24.dp))

        // tools row
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            WChip("${ui.speed}×", WIcons.Gauge, active = showSpeed) { showSpeed = !showSpeed; showSleep = false; showQueue = false }
            WChip(
                if (ui.sleepAtMs != null) tf("sleep_min_fmt", ((ui.sleepAtMs - System.currentTimeMillis()) / 60000).toInt().coerceAtLeast(1)) else t("sleep_timer"),
                WIcons.Moon, active = ui.sleepAtMs != null || showSleep,
            ) { showSleep = !showSleep; showSpeed = false; showQueue = false }
            if (ui.queue.size > 1) {
                WChip(t("queue"), WIcons.Queue, active = showQueue) { showQueue = !showQueue; showSpeed = false; showSleep = false }
            }
        }

        if (showQueue && ui.queue.size > 1) {
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 230.dp)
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
                            )
                            if (current) {
                                Spacer(Modifier.weight(1f))
                                WIcon(WIcons.Logo, null, tint = WColors.Terra, size = 14.dp)
                            }
                        }
                    }
                }
            }
        }

        if (showSpeed) {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { s ->
                    WChip("${s}×", active = ui.speed == s) { PlayerManager.setSpeed(s); showSpeed = false }
                }
            }
        }
        if (showSleep) {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WChip(t("sleep_off"), active = ui.sleepAtMs == null) { PlayerManager.setSleepTimer(null); showSleep = false }
                listOf(5, 15, 30, 45, 60).forEach { m ->
                    WChip(tf("sleep_min_fmt", m), active = false) { PlayerManager.setSleepTimer(m); showSleep = false }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
