package app.whispers.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.whispers.*
import app.whispers.R
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    prefs: Prefs,
    onOpenMenu: () -> Unit,
    onOpenSearch: (String) -> Unit,
    onOpenBook: (BookSummary, AudioSource) -> Unit,
    onResume: (Prefs.Progress) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<HomeRow>?>(null) }
    var recommended by remember { mutableStateOf<List<BookSummary>>(emptyList()) }
    var failed by remember { mutableStateOf(false) }
    val lang = LocalLang.current
    val playerUi by PlayerManager.ui.collectAsState()

    LaunchedEffect(Unit) {
        failed = false
        rows = null
        rows = runCatching { Api.home() }.onFailure { failed = true }.getOrNull()
    }

    LaunchedEffect(lang, playerUi.bookKey) {
        val hist = prefs.history()
        val sav = prefs.saved()
        val authors = (hist.mapNotNull { it.author } + sav.mapNotNull { it.author }).filter { it.isNotBlank() }.distinct().take(3)
        val titles = (hist.map { it.title } + sav.map { it.title }).filter { it.isNotBlank() }.distinct().take(3)
        val exclude = (hist.map { it.bookKey } + sav.map { it.key } + hist.map { it.title }).distinct()
        runCatching { Api.recommend(authors, titles, exclude, lang) }
            .onSuccess { recommended = it }
    }

    if (failed) {
        ErrorBox(t("error_network")) { scope.launch { failed = false; rows = runCatching { Api.home() }.onFailure { failed = true }.getOrNull() } }
        return
    }
    val data = rows
    if (data == null) {
        LoadingBox(t("loading"))
        return
    }

    val last = remember(playerUi.bookKey, playerUi.chapterIndex, playerUi.positionMs) { prefs.lastProgress() }
    val isMorning = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) < 12 }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(14.dp))
        // greeting
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            WIcon(WIcons.Menu, t("menu"), tint = WColors.Ink, size = 24.dp, modifier = Modifier.clickable { onOpenMenu() }.padding(4.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t(if (isMorning) "greeting_morning" else "greeting_evening"), size = 21, weight = FontWeight.Bold, display = true)
                    Spacer(Modifier.width(8.dp))
                    WIcon(WIcons.Spark, null, tint = WColors.Gold, size = 19.dp)
                }
                Text(t("greeting_sub"), size = 13, color = WColors.Muted, weight = FontWeight.Medium)
            }
            Image(
                painter = painterResource(R.drawable.whispers_mark),
                contentDescription = null,
                modifier = Modifier.size(44.dp),
            )
        }
        Spacer(Modifier.height(14.dp))

        // search pill
        Row(
            Modifier
                .fillMaxWidth()
                .wCard(18.dp)
                .clickable { onOpenSearch("") }
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WIcon(WIcons.Search, null, tint = WColors.Muted, size = 19.dp)
            Spacer(Modifier.width(10.dp))
            Text(t("search_hint"), size = 14, color = WColors.Muted, weight = FontWeight.Medium)
        }

        // continue listening
        if (last != null) {
            val compPct = (prefs.bookCompletionFraction(last.bookKey, last.chapterCount) * 100f).roundToInt()
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .wCard(22.dp)
                    .clickable { onResume(last) }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverImage(last.cover, last.title, last.author, if (last.gradIndex >= 0) last.gradIndex else last.bookKey.hashCode().ushr(1) % WColors.coverGradients.size, Modifier.size(width = 60.dp, height = 84.dp))
                Spacer(Modifier.width(13.dp))
                Column(Modifier.weight(1f)) {
                    Text(last.title, size = 15, weight = FontWeight.ExtraBold, maxLines = 1)
                    Text(
                        tf("of_chapters_fmt", last.chapterIndex + 1, last.chapterCount) +
                            if (compPct > 0) " · " + tf("completed_fmt", compPct) else "",
                        size = 11, color = WColors.Muted, weight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)).background(WColors.Paper2)) {
                        Box(
                            Modifier
                                .fillMaxWidth(last.fraction)
                                .fillMaxHeight()
                                .background(Brush.horizontalGradient(listOf(WColors.Terra, WColors.Gold)))
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(t("resume"), size = 10, color = WColors.Muted, weight = FontWeight.Bold)
                }
                Spacer(Modifier.width(10.dp))
                Box(Modifier.size(44.dp).clip(CircleShape).background(WColors.Terra), contentAlignment = Alignment.Center) {
                    WIcon(WIcons.Play, t("listen"), tint = WColors.OnTerra, size = 18.dp)
                }
            }
        }

        // category chips
        Row(
            Modifier
                .padding(top = 12.dp)
                .layout { measurable, constraints ->
                    val gutter = 18.dp.roundToPx()
                    val wider = constraints.copy(
                        maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth + gutter else constraints.maxWidth,
                    )
                    val placeable = measurable.measure(wider)
                    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                }
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val cats = if (lang == "ar") {
                listOf(
                    "روايات" to "رواية",
                    "أدب عربي" to "أدب عربي",
                    "تاريخ" to "تاريخ",
                    "فكر وثقافة" to "فكر",
                    "شعر" to "شعر",
                    "علم نفس" to "علم النفس",
                    "غموض" to "غموض",
                )
            } else {
                listOf(
                    "Novels" to "novel",
                    "Arabic Lit" to "أدب عربي",
                    "History" to "history",
                    "Philosophy" to "philosophy",
                    "Mystery" to "mystery",
                    "Fantasy" to "fantasy",
                )
            }
            cats.forEachIndexed { idx, (label, query) ->
                WChip(label, if (idx == 0) WIcons.Books else null, active = idx == 0) { onOpenSearch(query) }
            }
            WChip(if (lang == "ar") "همسة عشوائية" else "Random whisper", WIcons.Dice) {
                val all = data.flatMap { it.items }
                if (all.isNotEmpty()) {
                    val b = all.random()
                    b.sources.firstOrNull()?.let { onOpenBook(b, it) }
                }
            }
            Spacer(Modifier.width(18.dp))
        }

        // whisper of the day hero (first item of first row)
        data.firstOrNull()?.items?.firstOrNull()?.let { hero ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp)
                    .height(150.dp)
                    .shadow(12.dp, RoundedCornerShape(26.dp))
                    .clip(RoundedCornerShape(26.dp))
                    .background(Brush.linearGradient(listOf(WColors.Terra, WColors.TerraDeep)))
                    .clickable { hero.sources.firstOrNull()?.let { onOpenBook(hero, it) } }
            ) {
                Row(Modifier.align(Alignment.CenterStart).padding(start = 16.dp)) {
                    CoverImage(hero.cover, hero.title, hero.author, hero.gradIndex, Modifier.size(width = 62.dp, height = 88.dp).rotate(-7f))
                    CoverImage(hero.cover, hero.title, hero.author, (hero.gradIndex + 2) % WColors.coverGradients.size, Modifier.size(width = 62.dp, height = 88.dp).rotate(6f).offset(x = (-18).dp, y = 5.dp))
                }
                Column(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .fillMaxWidth()
                        .padding(start = 128.dp, end = 18.dp, top = 16.dp, bottom = 16.dp),
                    horizontalAlignment = Alignment.End,
                ) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(WColors.OnTerra.copy(alpha = 0.22f))
                            .padding(horizontal = 11.dp, vertical = 3.dp)
                    ) {
                        Text(t("whisper_of_day"), size = 10, weight = FontWeight.ExtraBold, color = WColors.OnTerra)
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(hero.title, size = 19, weight = FontWeight.Bold, display = true, color = WColors.OnTerra, maxLines = 2)
                    Text(
                        listOfNotNull(hero.author).joinToString(" • "),
                        size = 11, color = WColors.OnTerra.copy(alpha = 0.85f), weight = FontWeight.Medium, maxLines = 1,
                    )
                }
            }
        }

        // smart personalized recommendations row
        if (recommended.isNotEmpty()) {
            SectionTitle(t("recommended_for_you"), modifier = Modifier.padding(top = 16.dp), trailing = null)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(recommended, key = { "rec_${it.key}" }) { b ->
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

        // rows
        data.forEach { row ->
            SectionTitle(row.title(lang), modifier = Modifier.padding(top = 16.dp), trailing = null)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(row.items) { b ->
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
        Spacer(Modifier.height(18.dp))
    }
}
