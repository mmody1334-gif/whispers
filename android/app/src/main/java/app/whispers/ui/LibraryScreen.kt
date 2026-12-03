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

@Composable
fun LibraryScreen(prefs: Prefs, onOpenBook: (BookSummary, AudioSource) -> Unit) {
    val saved = remember { prefs.saved() }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(14.dp))
        Text(t("library"), size = 21, weight = FontWeight.Bold, display = true)
        Spacer(Modifier.height(14.dp))

        if (saved.isEmpty()) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                WIcon(WIcons.Books, null, tint = WColors.Muted2, size = 44.dp)
                Spacer(Modifier.height(14.dp))
                Text(t("empty_library"), size = 14, color = WColors.Muted, align = TextAlign.Center)
            }
            return@Column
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
}
