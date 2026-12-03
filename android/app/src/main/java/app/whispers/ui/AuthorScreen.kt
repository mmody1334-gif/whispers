package app.whispers.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.whispers.*
import kotlinx.coroutines.launch

@Composable
fun AuthorScreen(
    name: String,
    role: String = "author",
    onBack: () -> Unit,
    onOpenBook: (BookSummary, AudioSource) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var profile by remember(name, role) { mutableStateOf<AuthorProfile?>(null) }
    var failed by remember(name, role) { mutableStateOf(false) }

    fun load() {
        scope.launch {
            failed = false
            profile = null
            runCatching { Api.author(name, role) }
                .onSuccess { profile = it }
                .onFailure { failed = true }
        }
    }

    LaunchedEffect(name, role) { load() }

    Column(Modifier.fillMaxSize()) {
        if (failed) {
            Spacer(Modifier.height(14.dp))
            Row(Modifier.padding(horizontal = 18.dp)) {
                WIcon(WIcons.Back, "back", tint = WColors.Muted, modifier = Modifier.clickable { onBack() })
            }
            ErrorBox(t("error_network")) { load() }
            return@Column
        }
        val p = profile
        if (p == null) {
            Spacer(Modifier.height(14.dp))
            Row(Modifier.padding(horizontal = 18.dp)) {
                WIcon(WIcons.Back, "back", tint = WColors.Muted, modifier = Modifier.clickable { onBack() })
            }
            LoadingBox(t("loading"))
            return@Column
        }

        Column(
            Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(WColors.Paper2, WColors.Paper)), RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                WIcon(WIcons.Back, "back", tint = WColors.Muted, modifier = Modifier.clickable { onBack() })
                WChip(t(if (role == "narrator") "narrator_profile" else "author_profile"), WIcons.User)
            }
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(WColors.TerraSoft),
                contentAlignment = Alignment.Center,
            ) {
                WIcon(WIcons.User, null, tint = WColors.TerraDeep, size = 30.dp)
            }
            Spacer(Modifier.height(10.dp))
            Text(p.name, size = 21, weight = FontWeight.Bold, display = true, align = TextAlign.Center, maxLines = 2)
            Spacer(Modifier.height(8.dp))
            WChip(tf("works_count", p.books.size), WIcons.Books)
        }

        if (p.books.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(t("no_results"), size = 14, color = WColors.Muted, align = TextAlign.Center)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(top = 12.dp, bottom = 20.dp),
            ) {
                items(p.books, key = { it.key }) { b ->
                    val src = b.sources.firstOrNull() ?: return@items
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .wCard(18.dp)
                            .clickable { onOpenBook(b, src) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverImage(b.cover ?: src.cover, b.title, b.author, b.gradIndex, Modifier.size(width = 50.dp, height = 70.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(b.title, size = 14, weight = FontWeight.ExtraBold, maxLines = 2)
                            Text(b.author ?: t("unknown_artist"), size = 11, color = WColors.Muted, weight = FontWeight.Medium, maxLines = 1)
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                b.sources.take(2).forEach { SourceTag(it.src) }
                                if (b.year != null) Text("${b.year}", size = 9, color = WColors.Muted2, weight = FontWeight.Bold)
                            }
                        }
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(WColors.TerraSoft),
                            contentAlignment = Alignment.Center,
                        ) { WIcon(WIcons.Play, null, tint = WColors.TerraDeep, size = 14.dp) }
                    }
                }
            }
        }
    }
}
