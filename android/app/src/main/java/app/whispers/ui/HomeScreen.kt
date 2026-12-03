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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.whispers.*
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    prefs: Prefs,
    onOpenMenu: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenBook: (BookSummary, AudioSource) -> Unit,
    onResume: (Prefs.Progress) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<HomeRow>?>(null) }
    var failed by remember { mutableStateOf(false) }
    val lang = LocalLang.current

    LaunchedEffect(Unit) {
        failed = false
        rows = null
        rows = runCatching { Api.home() }.onFailure { failed = true }.getOrNull()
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

    val last = remember { prefs.lastProgress() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(14.dp))
        // greeting
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            WIcon(WIcons.Menu, t("menu"), tint = WColors.Ink, size = 24.dp, modifier = Modifier.clickable { onOpenMenu() }.padding(4.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("greeting_evening"), size = 21, weight = FontWeight.Bold, display = true)
                    Spacer(Modifier.width(8.dp))
                    WIcon(WIcons.Spark, null, tint = WColors.Gold, size = 19.dp)
                }
                Text(t("greeting_sub"), size = 13, color = WColors.Muted, weight = FontWeight.Medium)
            }
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.linearGradient(listOf(WColors.Terra, WColors.TerraDeep))),
                contentAlignment = Alignment.Center,
            ) { WIcon(WIcons.Logo, null, tint = WColors.OnTerra, size = 22.dp) }
        }
        Spacer(Modifier.height(14.dp))

        // search pill
        Row(
            Modifier
                .fillMaxWidth()
                .wCard(18.dp)
                .clickable { onOpenSearch() }
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WIcon(WIcons.Search, null, tint = WColors.Muted, size = 19.dp)
            Spacer(Modifier.width(10.dp))
            Text(t("search_hint"), size = 14, color = WColors.Muted, weight = FontWeight.Medium)
        }

        // continue listening
        if (last != null) {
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
                        tf("of_chapters_fmt", last.chapterIndex + 1, last.chapterCount),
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

        // mood chips
        // full-bleed toward the end edge: widen the row past the parent's 18dp gutter so chips
        // scroll to the screen edge (negative padding is not allowed in Compose, hence layout{})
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
            WChip(if (lang == "ar") "قبل النوم" else "Before sleep", WIcons.Moon, active = true) { onOpenSearch() }
            WChip(if (lang == "ar") "هادي" else "Calm", WIcons.Leaf) { onOpenSearch() }
            WChip(if (lang == "ar") "غموض" else "Mystery", WIcons.Mystery) { onOpenSearch() }
            WChip(if (lang == "ar") "همسة عشوائية" else "Random whisper", WIcons.Dice) {
                val all = data.flatMap { it.items }
                if (all.isNotEmpty()) {
                    val b = all.random()
                    b.sources.firstOrNull()?.let { onOpenBook(b, it) }
                }
            }
            Spacer(Modifier.width(18.dp))
        }

        // whisper of the day hero (first bestseller item)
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
