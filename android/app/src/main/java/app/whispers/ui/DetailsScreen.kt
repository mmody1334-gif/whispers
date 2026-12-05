package app.whispers.ui

import android.content.Intent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.whispers.*
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun DetailsScreen(
    summary: BookSummary,
    source: AudioSource,
    prefs: Prefs,
    onBack: () -> Unit,
    onOpenAuthor: (String, String) -> Unit,
    onOpenBook: (BookSummary, AudioSource) -> Unit,
    onPlayAll: (BookDetails, Int, Long, Int) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val lang = LocalLang.current
    var activeSource by remember(source.key) { mutableStateOf(source) }
    val bookKey = summary.key.ifBlank { activeSource.key }
    val fixedSummary = remember(summary, bookKey) { if (summary.key.isBlank()) summary.copy(key = bookKey) else summary }

    var details by remember { mutableStateOf<BookDetails?>(null) }
    var reversed by remember(activeSource.key) { mutableStateOf(false) }
    var showPlaylistDialog by remember { mutableStateOf(false) }
    var similar by remember(activeSource.key) { mutableStateOf<List<BookSummary>>(emptyList()) }
    var compTick by remember { mutableStateOf(0) }
    var bmTick by remember { mutableStateOf(0) }

    val ctx = LocalContext.current
    val dlTick by Downloads.tick.collectAsState()
    val playerUi by PlayerManager.ui.collectAsState()

    LaunchedEffect(activeSource.key, dlTick) {
        Downloads.refresh()
        while (Downloads.hasActive()) {
            kotlinx.coroutines.delay(2500)
            Downloads.refresh()
        }
    }

    var failed by remember { mutableStateOf(false) }
    var saved by remember(bookKey) { mutableStateOf(prefs.isSaved(bookKey)) }
    val resume = remember(activeSource.key, playerUi.bookKey, playerUi.chapterIndex, playerUi.positionMs) {
        prefs.progressFor(activeSource.key)
    }

    fun load() {
        scope.launch {
            failed = false; details = null
            runCatching { Api.book(activeSource.src, activeSource.id) }
                .onSuccess { details = it }
                .onFailure { failed = true }
        }
    }
    LaunchedEffect(activeSource.key) { load() }

    LaunchedEffect(details) {
        val d = details ?: return@LaunchedEffect
        val authors = listOfNotNull(d.author).filter { it.isNotBlank() }
        val titles = listOf(d.title)
        val excl = listOf(activeSource.key, d.title)
        runCatching { Api.recommend(authors, titles, excl, lang) }
            .onSuccess { similar = it }
    }

    Column(Modifier.fillMaxSize()) {
        if (failed) {
            Spacer(Modifier.height(14.dp))
            Row(Modifier.padding(horizontal = 18.dp)) {
                WIcon(WIcons.Back, "back", tint = WColors.Muted, modifier = Modifier.clickable { onBack() })
            }
            ErrorBox(t("error_network")) { load() }
            return@Column
        }
        val d = details
        if (d == null) {
            Spacer(Modifier.height(14.dp))
            Row(Modifier.padding(horizontal = 18.dp)) {
                WIcon(WIcons.Back, "back", tint = WColors.Muted, modifier = Modifier.clickable { onBack() })
            }
            LoadingBox(t("loading"))
            return@Column
        }

        val completedSet = remember(activeSource.key, compTick, playerUi.positionMs, playerUi.chapterIndex) {
            prefs.completedChapters(activeSource.key)
        }
        val completionFrac = if (d.chapters.isNotEmpty()) (completedSet.size.toFloat() / d.chapters.size).coerceIn(0f, 1f) else 0f
        val bookmarks = remember(activeSource.key, bmTick, playerUi.positionMs) {
            prefs.bookmarksFor(activeSource.key)
        }
        val displayedChapters = remember(d.chapters, reversed) {
            if (reversed) d.chapters.reversed() else d.chapters
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item(key = "hero") {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(WColors.Paper2, WColors.Paper)), RoundedCornerShape(bottomStart = 34.dp, bottomEnd = 34.dp))
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        WIcon(WIcons.Back, "back", tint = WColors.Muted, modifier = Modifier.clickable { onBack() })
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            WIcon(
                                WIcons.Share, t("share"), tint = WColors.Muted,
                                modifier = Modifier.clickable {
                                    val link = "https://whispers-dku.pages.dev/book/?src=" + activeSource.src + "&id=" + android.net.Uri.encode(activeSource.id)
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, d.title + (d.author?.let { " - $it" } ?: "") + "\n" + link)
                                    }
                                    ctx.startActivity(Intent.createChooser(send, null))
                                },
                            )
                            Spacer(Modifier.width(14.dp))
                            SourceTag(activeSource.src)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    CoverImage(
                        d.cover ?: summary.cover, d.title, d.author, fixedSummary.gradIndex,
                        Modifier.size(width = 148.dp, height = 210.dp).shadow(20.dp, RoundedCornerShape(18.dp)), big = true,
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(d.title, size = 22, weight = FontWeight.Bold, display = true, maxLines = 2, align = TextAlign.Center)

                    // clickable author & narrator chips
                    if (!d.author.isNullOrBlank() || !d.narrator.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            d.author?.takeIf { it.isNotBlank() }?.let { auth ->
                                WChip(tf("by_fmt", auth), WIcons.User) { onOpenAuthor(auth, "author") }
                            }
                            d.narrator?.takeIf { it.isNotBlank() }?.let { narr ->
                                WChip(tf("narrated_by_fmt", narr), WIcons.Logo) { onOpenAuthor(narr, "narrator") }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        WChip(tf("chapters_count", d.chapters.size), WIcons.List)
                        d.totalSecs?.takeIf { it > 60 }?.let { WChip(fmtDuration(it), WIcons.Clock) }
                        d.language?.let { WChip(it.replaceFirstChar { c -> c.uppercase() }, WIcons.Globe) }
                    }

                    if (completionFrac > 0f) {
                        Spacer(Modifier.height(10.dp))
                        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(tf("completed_fmt", (completionFrac * 100f).roundToInt()), size = 11, weight = FontWeight.ExtraBold, color = WColors.OliveInk)
                                Text("${completedSet.size}/${d.chapters.size}", size = 11, weight = FontWeight.Bold, color = WColors.Muted)
                            }
                            Spacer(Modifier.height(4.dp))
                            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)).background(WColors.Paper)) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(completionFrac)
                                        .fillMaxHeight()
                                        .background(Brush.horizontalGradient(listOf(WColors.Olive, WColors.Terra)))
                                )
                            }
                        }
                    }

                    if (summary.sources.size > 1) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            summary.sources.forEach { src ->
                                val selected = src.key == activeSource.key
                                val label = when (src.src) {
                                    "rw" -> "Rawy"
                                    "ih" -> "IslamHouse"
                                    "ga" -> "Golden"
                                    "lv" -> "LibriVox"
                                    "ia" -> "Archive"
                                    "pod" -> "Podcast"
                                    else -> src.src
                                }
                                WChip(label, active = selected) { activeSource = src }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(WColors.Terra)
                                .clickable {
                                    val playDetails = d.copy(chapters = displayedChapters)
                                    val idx = if (!reversed) (resume?.chapterIndex ?: 0) else 0
                                    val ms = if (!reversed) (resume?.positionMs ?: 0L) else 0L
                                    onPlayAll(playDetails, idx, ms, fixedSummary.gradIndex)
                                }
                                .padding(vertical = 13.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            WIcon(WIcons.Play, null, tint = WColors.OnTerra, size = 17.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(t("listen"), size = 15, weight = FontWeight.ExtraBold, color = WColors.OnTerra)
                        }
                        Box(
                            Modifier
                                .size(52.dp)
                                .wCard(18.dp)
                                .clickable { Downloads.enqueueBook(activeSource, d.title, d.author, d.cover ?: summary.cover, fixedSummary.gradIndex, d.chapters) },
                            contentAlignment = Alignment.Center,
                        ) {
                            val bState = Downloads.bookState(activeSource.key)
                            WIcon(
                                if (bState == Downloads.State.DONE) WIcons.Check else WIcons.Download,
                                t("download"),
                                tint = if (bState != Downloads.State.NONE) WColors.Terra else WColors.Ink,
                                size = 21.dp,
                            )
                        }
                        Box(
                            Modifier
                                .size(52.dp)
                                .wCard(18.dp)
                                .clickable { showPlaylistDialog = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            WIcon(WIcons.Queue, t("add_to_playlist"), tint = WColors.Ink, size = 21.dp)
                        }
                        Box(
                            Modifier
                                .size(52.dp)
                                .wCard(18.dp)
                                .clickable {
                                    saved = prefs.toggleSaved(fixedSummary, activeSource)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            WIcon(if (saved) WIcons.HeartFill else WIcons.Heart, t("save"), tint = if (saved) WColors.Terra else WColors.Ink, size = 21.dp)
                        }
                    }
                }
            }

            if (bookmarks.isNotEmpty()) {
                item(key = "bookmarks_header") {
                    SectionTitle(t("bookmarks"), modifier = Modifier.padding(top = 14.dp, start = 20.dp, end = 20.dp, bottom = 6.dp), trailing = "${bookmarks.size}")
                }
                items(bookmarks, key = { "bm_${it.id}" }) { bm ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp)
                            .wCard(14.dp)
                            .clickable {
                                onPlayAll(d, bm.chapterIndex.coerceIn(0, d.chapters.lastIndex.coerceAtLeast(0)), bm.positionMs, fixedSummary.gradIndex)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        WIcon(WIcons.Clock, null, tint = WColors.Terra, size = 16.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                (bm.chapterTitle ?: tf("part_fmt", bm.chapterIndex + 1)) + " · " + fmtClock(bm.positionMs),
                                size = 12,
                                weight = FontWeight.Bold,
                            )
                            if (bm.note.isNotBlank()) {
                                Text(bm.note, size = 11, color = WColors.Muted, maxLines = 2)
                            }
                        }
                        WIcon(
                            WIcons.Trash,
                            t("remove"),
                            tint = WColors.Muted2,
                            size = 16.dp,
                            modifier = Modifier.clickable {
                                prefs.deleteBookmark(bm.id)
                                bmTick++
                            },
                        )
                    }
                }
            }

            item(key = "chapters_header") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp, start = 22.dp, end = 22.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(t("chapters"), size = 16, weight = FontWeight.ExtraBold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(tf("chapters_count", d.chapters.size), size = 11, weight = FontWeight.Bold, color = WColors.Terra)
                        if (d.chapters.size > 1) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(if (reversed) WColors.Terra else WColors.Card)
                                    .clickable { reversed = !reversed }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    t(if (reversed) "order_desc" else "order_asc"),
                                    size = 11,
                                    weight = FontWeight.ExtraBold,
                                    color = if (reversed) WColors.OnTerra else WColors.Ink,
                                )
                            }
                        }
                    }
                }
            }

            itemsIndexed(displayedChapters, key = { idx, ch -> "${ch.url}#$idx" }) { i, ch ->
                val chNum = ch.n ?: (i + 1)
                val playing = resume != null && !reversed && resume.chapterIndex == i
                val done = chNum in completedSet
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .then(
                                if (playing) Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Brush.horizontalGradient(listOf(WColors.TerraSoft, WColors.TerraSoft.copy(alpha = 0f))))
                                else Modifier
                            )
                            .clickable { onPlayAll(d.copy(chapters = displayedChapters), i, 0L, fixedSummary.gradIndex) }
                            .padding(horizontal = 6.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(33.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    when {
                                        playing -> WColors.Terra
                                        done -> WColors.OliveSoft
                                        else -> WColors.Card
                                    }
                                )
                                .border(
                                    1.5.dp,
                                    when {
                                        playing -> WColors.Terra
                                        done -> WColors.Olive
                                        else -> WColors.Line
                                    },
                                    RoundedCornerShape(12.dp),
                                )
                                .clickable {
                                    prefs.setChapterDone(activeSource.key, chNum, !done)
                                    compTick++
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            when {
                                playing -> WIcon(WIcons.Play, null, tint = WColors.OnTerra, size = 13.dp)
                                done -> WIcon(WIcons.Check, t("mark_done"), tint = WColors.OliveInk, size = 15.dp)
                                else -> Text("$chNum", size = 12, weight = FontWeight.ExtraBold, color = WColors.Terra)
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                ch.title ?: tf("part_fmt", chNum),
                                size = 13,
                                weight = FontWeight.Bold,
                                color = when {
                                    playing -> WColors.TerraDeep
                                    done -> WColors.Muted
                                    else -> WColors.Ink
                                },
                                maxLines = 1,
                            )
                            if (playing && resume != null) Text(tf("stopped_at", fmtClock(resume.positionMs)), size = 10, color = WColors.Muted2, weight = FontWeight.Medium)
                        }
                        ch.secs?.let { Text(fmtDuration(it), size = 10, color = WColors.Muted, weight = FontWeight.Bold) }
                        Spacer(Modifier.width(8.dp))
                        val dlState = Downloads.state(activeSource.key, chNum)
                        WIcon(
                            if (dlState == Downloads.State.DONE) WIcons.Check else WIcons.Download,
                            t("download"),
                            tint = when (dlState) {
                                Downloads.State.DONE -> WColors.Terra
                                Downloads.State.ACTIVE -> WColors.Terra.copy(alpha = 0.55f)
                                Downloads.State.NONE -> WColors.Muted2
                            },
                            size = 16.dp,
                            modifier = Modifier.clickable {
                                Downloads.enqueueChapter(activeSource, d.title, d.author, d.cover ?: summary.cover, fixedSummary.gradIndex, ch, chNum)
                            },
                        )
                    }
                    if (i < displayedChapters.lastIndex) Box(Modifier.fillMaxWidth().height(1.5.dp).background(WColors.Paper2))
                }
            }

            if (d.description.isNotBlank()) {
                item(key = "about") {
                    SectionTitle(t("about_book"), modifier = Modifier.padding(top = 14.dp, start = 20.dp, end = 20.dp))
                    Text(d.description, size = 12, color = WColors.Muted, weight = FontWeight.Medium, lineHeight = 19, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
                }
            }

            if (similar.isNotEmpty()) {
                item(key = "similar") {
                    SectionTitle(t("similar_books"), modifier = Modifier.padding(top = 16.dp, start = 20.dp, end = 20.dp, bottom = 10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(similar, key = { it.key }) { b ->
                            Column(
                                Modifier
                                    .width(96.dp)
                                    .clickable { b.sources.firstOrNull()?.let { onOpenBook(b, it) } }
                            ) {
                                CoverImage(b.cover, b.title, b.author, b.gradIndex, Modifier.size(width = 96.dp, height = 130.dp))
                                Spacer(Modifier.height(6.dp))
                                Text(b.title, size = 12, weight = FontWeight.Bold, maxLines = 1)
                                Text(b.author ?: "", size = 10, color = WColors.Muted, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPlaylistDialog) {
        AddToPlaylistDialog(
            prefs = prefs,
            book = fixedSummary,
            source = activeSource,
            onDismiss = { showPlaylistDialog = false },
        )
    }
}

@Composable
private fun AddToPlaylistDialog(
    prefs: Prefs,
    book: BookSummary,
    source: AudioSource,
    onDismiss: () -> Unit,
) {
    var playlists by remember { mutableStateOf(prefs.playlists()) }
    var newName by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(WColors.Paper)
                .padding(20.dp)
        ) {
            Text(t("add_to_playlist"), size = 18, weight = FontWeight.Bold, display = true)
            Spacer(Modifier.height(12.dp))

            Row(
                Modifier
                    .fillMaxWidth()
                    .wCard(14.dp)
                    .border(1.dp, WColors.Line, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    if (newName.isEmpty()) Text(t("playlist_name_hint"), size = 13, color = WColors.Muted)
                    BasicTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        singleLine = true,
                        textStyle = TextStyle(color = WColors.Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = BodyFont),
                        cursorBrush = SolidColor(WColors.Terra),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.width(8.dp))
                WChip(t("create"), active = newName.trim().isNotEmpty()) {
                    val clean = newName.trim()
                    if (clean.isNotEmpty()) {
                        val pl = prefs.createPlaylist(clean)
                        prefs.addBookToPlaylist(pl.id, book, source)
                        playlists = prefs.playlists()
                        newName = ""
                        onDismiss()
                    }
                }
            }

            if (playlists.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    playlists.forEach { pl ->
                        val has = pl.books.any { it.key == book.key }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .wCard(14.dp)
                                .clickable {
                                    if (has) prefs.removeBookFromPlaylist(pl.id, book.key)
                                    else prefs.addBookToPlaylist(pl.id, book, source)
                                    playlists = prefs.playlists()
                                }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(pl.name, size = 14, weight = FontWeight.Bold)
                            if (has) WIcon(WIcons.Check, null, tint = WColors.Terra, size = 18.dp)
                        }
                    }
                }
            }
        }
    }
}
