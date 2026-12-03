package app.whispers.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.whispers.*
import kotlinx.coroutines.delay

/** Library with Stats header + 4 tabs: Saved / Downloads / History / Playlists. */
@Composable
fun LibraryScreen(prefs: Prefs, onOpenBook: (BookSummary, AudioSource) -> Unit) {
    var tab by remember { mutableStateOf(0) }
    val dlTick by Downloads.tick.collectAsState()

    LaunchedEffect(tab) {
        while (tab == 1) {
            Downloads.refresh()
            delay(2500)
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(14.dp))
        Text(t("library"), size = 21, weight = FontWeight.Bold, display = true)
        Spacer(Modifier.height(12.dp))

        StatsCard(prefs)
        Spacer(Modifier.height(12.dp))

        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            WChip(t("tab_saved"), WIcons.Heart, active = tab == 0) { tab = 0 }
            WChip(t("tab_downloads"), WIcons.Download, active = tab == 1) { tab = 1 }
            WChip(t("tab_history"), WIcons.History, active = tab == 2) { tab = 2 }
            WChip(t("tab_playlists"), WIcons.Queue, active = tab == 3) { tab = 3 }
        }
        Spacer(Modifier.height(14.dp))

        when (tab) {
            0 -> SavedTab(prefs, onOpenBook)
            1 -> DownloadsTab(dlTick, onOpenBook)
            2 -> HistoryTab(prefs, onOpenBook)
            3 -> PlaylistsTab(prefs, onOpenBook)
        }
    }
}

@Composable
private fun StatsCard(prefs: Prefs) {
    val todayMin = remember { prefs.todaySeconds() / 60 }
    val goalMin = remember { prefs.dailyGoalMin }
    val streak = remember { prefs.currentStreak() }
    val totalSecs = remember { prefs.totalListeningSeconds() }
    val days = remember { prefs.last7Days() }
    val maxDay = (days.maxOfOrNull { it.second } ?: 0).coerceAtLeast(goalMin * 60)
    val frac = (todayMin.toFloat() / goalMin.coerceAtLeast(1)).coerceIn(0f, 1f)

    Column(Modifier.fillMaxWidth().wCard(18.dp).padding(14.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(t("stats_title"), size = 14, weight = FontWeight.ExtraBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (streak > 0) {
                    Box(Modifier.clip(RoundedCornerShape(99.dp)).background(WColors.GoldSoft).padding(horizontal = 8.dp, vertical = 3.dp)) {
                        Text(tf("streak_fmt", streak), size = 10, weight = FontWeight.ExtraBold, color = WColors.GoldInk)
                    }
                }
                Text("${t("total_listened")}: ${fmtDuration(totalSecs)}", size = 10, color = WColors.Muted, weight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(tf("today_goal_fmt", todayMin, goalMin), size = 11, color = WColors.TerraDeep, weight = FontWeight.Bold)
            Text("${(frac * 100).toInt()}%", size = 11, color = WColors.Muted, weight = FontWeight.Bold)
        }
        Spacer(Modifier.height(5.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)).background(WColors.Paper2)) {
            Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(Brush.horizontalGradient(listOf(WColors.Terra, WColors.Gold))))
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().height(34.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            days.forEach { (label, secs) ->
                val hFrac = (secs.toFloat() / maxDay.coerceAtLeast(1)).coerceIn(0.12f, 1f)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height((22f * hFrac).dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (secs >= goalMin * 60) WColors.Terra else if (secs > 0) WColors.Gold else WColors.Line)
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(label.takeLast(2), size = 8, color = WColors.Muted2, weight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SavedTab(prefs: Prefs, onOpenBook: (BookSummary, AudioSource) -> Unit) {
    var saved by remember { mutableStateOf(prefs.saved()) }
    LaunchedEffect(Unit) { saved = prefs.saved() }
    if (saved.isEmpty()) {
        EmptyState(WIcons.Books, t("empty_library"))
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
        items(saved, key = { it.key }) { b ->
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
private fun PlaylistsTab(prefs: Prefs, onOpenBook: (BookSummary, AudioSource) -> Unit) {
    var playlists by remember { mutableStateOf(prefs.playlists()) }
    var expandedId by remember { mutableStateOf<String?>(null) }
    var showCreate by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            WChip(t("new_playlist"), WIcons.Spark, active = true) { showCreate = true }
        }
        Spacer(Modifier.height(10.dp))
        if (playlists.isEmpty()) {
            EmptyState(WIcons.Queue, t("empty_playlists"))
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                items(playlists, key = { it.id }) { pl ->
                    val open = expandedId == pl.id
                    Column(Modifier.fillMaxWidth().wCard(18.dp).padding(12.dp)) {
                        Row(
                            Modifier.fillMaxWidth().clickable { expandedId = if (open) null else pl.id },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            WIcon(WIcons.Queue, null, tint = WColors.Terra, size = 19.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(pl.name, size = 15, weight = FontWeight.ExtraBold)
                                Text(tf("works_count", pl.books.size), size = 11, color = WColors.Muted, weight = FontWeight.Medium)
                            }
                            WIcon(
                                WIcons.Trash,
                                t("remove"),
                                tint = WColors.Muted2,
                                size = 17.dp,
                                modifier = Modifier.clickable {
                                    prefs.deletePlaylist(pl.id)
                                    playlists = prefs.playlists()
                                },
                            )
                        }
                        if (open && pl.books.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            pl.books.forEach { b ->
                                val src = b.sources.firstOrNull() ?: return@forEach
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(WColors.Paper2)
                                        .clickable { onOpenBook(b, src) }
                                        .padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CoverImage(b.cover, b.title, b.author, b.gradIndex, Modifier.size(width = 36.dp, height = 50.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(b.title, size = 13, weight = FontWeight.Bold, maxLines = 1)
                                        Text(b.author ?: t("unknown_artist"), size = 10, color = WColors.Muted, maxLines = 1)
                                    }
                                    WIcon(
                                        WIcons.Close,
                                        t("remove"),
                                        tint = WColors.Muted,
                                        size = 15.dp,
                                        modifier = Modifier.clickable {
                                            prefs.removeBookFromPlaylist(pl.id, b.key)
                                            playlists = prefs.playlists()
                                        },
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        var name by remember { mutableStateOf("") }
        Dialog(onDismissRequest = { showCreate = false }) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(WColors.Paper).padding(20.dp)) {
                Text(t("new_playlist"), size = 18, weight = FontWeight.Bold, display = true)
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .wCard(14.dp)
                        .border(1.dp, WColors.Line, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                ) {
                    if (name.isEmpty()) Text(t("playlist_name_hint"), size = 13, color = WColors.Muted)
                    BasicTextField(
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        textStyle = TextStyle(color = WColors.Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = BodyFont),
                        cursorBrush = SolidColor(WColors.Terra),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    WChip(t("create"), active = name.trim().isNotEmpty()) {
                        if (name.trim().isNotEmpty()) {
                            prefs.createPlaylist(name)
                            playlists = prefs.playlists()
                            showCreate = false
                        }
                    }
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
