package app.whispers.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.whispers.*
import kotlinx.coroutines.delay

/** Library with three tabs, Spotify-style: Saved / Downloads / History. */
@Composable
fun LibraryScreen(prefs: Prefs, onOpenBook: (BookSummary, AudioSource) -> Unit) {
    var tab by remember { mutableStateOf(0) }
    val dlTick by Downloads.tick.collectAsState()

    // keep download statuses fresh while the downloads tab is visible
    LaunchedEffect(tab) {
        while (tab == 1) {
            Downloads.refresh()
            delay(2500)
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(14.dp))
        Text(t("library"), size = 21, weight = FontWeight.Bold, display = true)
        Spacer(Modifier.height(14.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WChip(t("tab_saved"), WIcons.Heart, active = tab == 0) { tab = 0 }
            WChip(t("tab_downloads"), WIcons.Download, active = tab == 1) { tab = 1 }
            WChip(t("tab_history"), WIcons.History, active = tab == 2) { tab = 2 }
        }
        Spacer(Modifier.height(14.dp))

        when (tab) {
            0 -> SavedTab(prefs, onOpenBook)
            1 -> DownloadsTab(dlTick, onOpenBook)
            2 -> HistoryTab(prefs, onOpenBook)
        }
    }
}

@Composable
private fun SavedTab(prefs: Prefs, onOpenBook: (BookSummary, AudioSource) -> Unit) {
    val saved = remember { prefs.saved() }
    if (saved.isEmpty()) {
        EmptyState(WIcons.Books, t("empty_library"))
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
        items(saved) { b ->
            val src = b.sources.firstOrNull() ?: return@items
            Row(
                Modifier
                    .fillMaxWidth()
                    .wCard(18.dp)
                    .clickable { onOpenBook(b, src) }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverImage(b.cover, b.title, b.author, b.gradIndex, Modifier.size(width = 50.dp, height = 70.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(b.title, size = 14, weight = FontWeight.ExtraBold, maxLines = 2)
                    Text(b.author ?: t("unknown_artist"), size = 11, color = WColors.Muted, weight = FontWeight.Medium, maxLines = 1)
                }
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(WColors.TerraSoft),
                    contentAlignment = Alignment.Center,
                ) { WIcon(WIcons.HeartFill, null, tint = WColors.TerraDeep, size = 15.dp) }
            }
        }
    }
}

@Composable
private fun DownloadsTab(tick: Int, onOpenBook: (BookSummary, AudioSource) -> Unit) {
    val groups = remember(tick) { Downloads.groups() }
    if (groups.isEmpty()) {
        EmptyState(WIcons.Download, t("empty_downloads"))
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
        items(groups, key = { it.bookKey }) { g ->
            val bytes = remember(tick) { Downloads.bookBytes(g.bookKey) }
            val done = remember(tick) { Downloads.doneCount(g.bookKey) }
            Row(
                Modifier
                    .fillMaxWidth()
                    .wCard(18.dp)
                    .clickable {
                        onOpenBook(
                            BookSummary(g.bookKey, g.title, g.author, g.cover, null, null, listOf(AudioSource(g.src, g.srcId, g.cover))),
                            AudioSource(g.src, g.srcId, g.cover),
                        )
                    }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverImage(g.cover, g.title, g.author, g.gradIndex, Modifier.size(width = 50.dp, height = 70.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(g.title, size = 14, weight = FontWeight.ExtraBold, maxLines = 2)
                    Text(g.author ?: t("unknown_artist"), size = 11, color = WColors.Muted, weight = FontWeight.Medium, maxLines = 1)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        tf("parts_mb_fmt", g.items.size, tf("mb_fmt", bytes / 1048576.0)) +
                            if (done == g.items.size) " · " + t("downloaded") else " · " + t("downloading"),
                        size = 10,
                        color = if (done == g.items.size) WColors.Terra else WColors.Muted,
                        weight = FontWeight.Bold,
                    )
                }
                WIcon(
                    WIcons.Trash, t("remove"), tint = WColors.Muted, size = 17.dp,
                    modifier = Modifier.clickable { Downloads.removeBook(g.bookKey) },
                )
            }
        }
    }
}

@Composable
private fun HistoryTab(prefs: Prefs, onOpenBook: (BookSummary, AudioSource) -> Unit) {
    var history by remember { mutableStateOf(prefs.history()) }
    LaunchedEffect(Unit) { history = prefs.history() }

    if (history.isEmpty()) {
        EmptyState(WIcons.History, t("empty_history"))
        return
    }
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Text(
                t("clear_history"), size = 11, weight = FontWeight.Bold, color = WColors.Muted,
                modifier = Modifier.clickable { prefs.clearHistory(); history = emptyList() },
            )
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
            items(history, key = { it.bookKey }) { h ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .wCard(18.dp)
                        .clickable {
                            onOpenBook(
                                BookSummary(h.bookKey, h.title, h.author, h.cover, null, null, listOf(AudioSource(h.src, h.srcId, h.cover))),
                                AudioSource(h.src, h.srcId, h.cover),
                            )
                        }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoverImage(h.cover, h.title, h.author, h.gradIndex, Modifier.size(width = 50.dp, height = 70.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(h.title, size = 14, weight = FontWeight.ExtraBold, maxLines = 2)
                        Text(h.author ?: t("unknown_artist"), size = 11, color = WColors.Muted, weight = FontWeight.Medium, maxLines = 1)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            tf("of_chapters_fmt", h.chapterIndex + 1, h.chapterCount) + " · " + agoLabel(h.updatedAt),
                            size = 10, color = WColors.Muted, weight = FontWeight.Bold,
                        )
                    }
                    WIcon(WIcons.Play, null, tint = WColors.Terra, size = 14.dp)
                }
            }
        }
    }
}

@Composable
private fun agoLabel(ts: Long): String {
    val m = (System.currentTimeMillis() - ts) / 60000
    return when {
        m < 1 -> t("just_now")
        m < 60 -> tf("ago_min_fmt", m.toInt())
        m < 1440 -> tf("ago_hour_fmt", (m / 60).toInt())
        else -> tf("ago_day_fmt", (m / 1440).toInt())
    }
}

@Composable
private fun EmptyState(icon: androidx.compose.ui.graphics.vector.ImageVector, msg: String) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        WIcon(icon, null, tint = WColors.Muted2, size = 44.dp)
        Spacer(Modifier.height(14.dp))
        Text(msg, size = 14, color = WColors.Muted, align = TextAlign.Center)
    }
}
