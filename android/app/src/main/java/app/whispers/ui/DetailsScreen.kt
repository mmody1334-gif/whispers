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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.whispers.*
import kotlinx.coroutines.launch

@Composable
fun DetailsScreen(
    summary: BookSummary,
    source: AudioSource,
    prefs: Prefs,
    onBack: () -> Unit,
    onPlayAll: (BookDetails, Int, Long, Int) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var details by remember { mutableStateOf<BookDetails?>(null) }
    val dlTick by Downloads.tick.collectAsState()
    LaunchedEffect(Unit) {
        while (true) {
            Downloads.refresh()
            kotlinx.coroutines.delay(3000)
        }
    }
    var failed by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(prefs.isSaved(summary.key)) }
    val resume = remember { prefs.progressFor(source.key) }

    fun load() {
        scope.launch {
            failed = false; details = null
            runCatching { Api.book(source.src, source.id) }
                .onSuccess { details = it }
                .onFailure { failed = true }
        }
    }
    LaunchedEffect(source.key) { load() }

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

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            // hero
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(WColors.Paper2, WColors.Paper)), RoundedCornerShape(bottomStart = 34.dp, bottomEnd = 34.dp))
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    WIcon(WIcons.Back, "back", tint = WColors.Muted, modifier = Modifier.clickable { onBack() })
                    SourceTag(source.src)
                }
                Spacer(Modifier.height(10.dp))
                CoverImage(
                    d.cover ?: summary.cover, d.title, d.author, summary.gradIndex,
                    Modifier.size(width = 148.dp, height = 210.dp).shadow(20.dp, RoundedCornerShape(18.dp)), big = true,
                )
                Spacer(Modifier.height(14.dp))
                Text(d.title, size = 22, weight = FontWeight.Bold, display = true, maxLines = 2, align = androidx.compose.ui.text.style.TextAlign.Center)
                Text(
                    listOfNotNull(d.author?.let { tf("by_fmt", it) }).joinToString(" • "),
                    size = 13, color = WColors.Muted, weight = FontWeight.Medium,
                )
                Spacer(Modifier.height(11.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    WChip(tf("chapters_count", d.chapters.size), WIcons.List)
                    d.language?.let { WChip(it.replaceFirstChar { c -> c.uppercase() }, WIcons.Globe) }
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(WColors.Terra)
                            .clickable { onPlayAll(d, resume?.chapterIndex ?: 0, resume?.positionMs ?: 0, summary.gradIndex) }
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
                            .clickable { Downloads.enqueueBook(source, d.title, d.author, d.cover ?: summary.cover, summary.gradIndex, d.chapters) },
                        contentAlignment = Alignment.Center,
                    ) {
                        val bState = Downloads.bookState(source.key)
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
                            .clickable { saved = prefs.toggleSaved(summary, source) },
                        contentAlignment = Alignment.Center,
                    ) {
                        WIcon(if (saved) WIcons.HeartFill else WIcons.Heart, t("save"), tint = if (saved) WColors.Terra else WColors.Ink, size = 21.dp)
                    }
                }
            }

            // chapters
            SectionTitle(t("chapters"), modifier = Modifier.padding(top = 14.dp, start = 20.dp, end = 20.dp), trailing = tf("chapters_count", d.chapters.size))
            Column(Modifier.padding(horizontal = 20.dp)) {
                d.chapters.take(40).forEachIndexed { i, ch ->
                    val playing = resume != null && resume.chapterIndex == i
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .then(
                                if (playing) Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Brush.horizontalGradient(listOf(WColors.TerraSoft, WColors.TerraSoft.copy(alpha = 0f))))
                                else Modifier
                            )
                            .clickable { onPlayAll(d, i, 0, summary.gradIndex) }
                            .padding(horizontal = 6.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(33.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (playing) WColors.Terra else WColors.Card)
                                .border(1.5.dp, if (playing) WColors.Terra else WColors.Line, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (playing) WIcon(WIcons.Play, null, tint = WColors.OnTerra, size = 13.dp)
                            else Text("${ch.n ?: (i + 1)}", size = 12, weight = FontWeight.ExtraBold, color = WColors.Terra)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(ch.title ?: tf("part_fmt", ch.n ?: (i + 1)), size = 13, weight = FontWeight.Bold, color = if (playing) WColors.TerraDeep else WColors.Ink, maxLines = 1)
                            if (playing && resume != null) Text(tf("stopped_at", fmtClock(resume.positionMs)), size = 10, color = WColors.Muted2, weight = FontWeight.Medium)
                        }
                        ch.secs?.let { Text(fmtDuration(it), size = 10, color = WColors.Muted, weight = FontWeight.Bold) }
                        Spacer(Modifier.width(8.dp))
                        val dlState = Downloads.state(source.key, ch.n ?: (i + 1))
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
                                Downloads.enqueueChapter(source, d.title, d.author, d.cover ?: summary.cover, summary.gradIndex, ch, i + 1)
                            },
                        )
                    }
                    if (i < d.chapters.lastIndex) Box(Modifier.fillMaxWidth().height(1.5.dp).background(WColors.Paper2))
                }
            }

            // about
            if (d.description.isNotBlank()) {
                SectionTitle(t("about_book"), modifier = Modifier.padding(top = 10.dp, start = 20.dp, end = 20.dp))
                Text(d.description, size = 12, color = WColors.Muted, weight = FontWeight.Medium, lineHeight = 19, modifier = Modifier.padding(horizontal = 20.dp))
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
