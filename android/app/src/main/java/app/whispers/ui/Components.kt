package app.whispers.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ripple.rememberRipple
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.whispers.*
import coil.compose.AsyncImage

@Composable
fun WIcon(icon: ImageVector, contentDescription: String?, modifier: Modifier = Modifier, tint: Color = WColors.Ink, size: Dp = 22.dp) {
    androidx.compose.foundation.Image(
        imageVector = icon,
        contentDescription = contentDescription,
        modifier = modifier.size(size),
        colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(tint),
    )
}

/** Book cover: network image over a warm gradient with the title (never an empty box). */
@Composable
fun CoverImage(cover: String?, title: String, author: String?, gradIndex: Int, modifier: Modifier = Modifier, big: Boolean = false) {
    val (c1, c2) = WColors.coverGradients[gradIndex.coerceIn(0, WColors.coverGradients.lastIndex)]
    Box(modifier = modifier.clip(RoundedCornerShape(14.dp))) {
        Box(
            Modifier
                .matchParentSize()
                .background(Brush.linearGradient(listOf(c1, c2)))
        )
        AsyncImage(
            model = Api.imgUrl(cover),
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
        )
        if (cover == null) {
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
            ) {
                Text(
                    title, color = Color(0xFFFFF6EA),
                    fontFamily = DisplayFont, fontWeight = FontWeight.Bold,
                    fontSize = if (big) 17.sp else 12.sp, lineHeight = if (big) 22.sp else 16.sp,
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
                if (!author.isNullOrBlank()) Text(
                    author, color = Color(0xE6FFF6EA), fontSize = if (big) 11.sp else 9.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
fun Text(text: String, modifier: Modifier = Modifier, color: Color = WColors.Ink, size: Int = 14,
         weight: FontWeight = FontWeight.Normal, display: Boolean = false, maxLines: Int = Int.MAX_VALUE,
         align: TextAlign? = null, lineHeight: Int? = null) {
    androidx.compose.material.Text(
        text = text,
        modifier = modifier,
        color = color,
        fontSize = size.sp,
        fontWeight = weight,
        fontFamily = if (display) DisplayFont else BodyFont,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        textAlign = align,
        lineHeight = (lineHeight ?: (size * 1.35).toInt()).sp,
    )
}

@Composable
fun SectionTitle(title: String, modifier: Modifier = Modifier, trailing: String? = null) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, size = 16, weight = FontWeight.ExtraBold)
        if (trailing != null) Text(trailing, size = 11, weight = FontWeight.Bold, color = WColors.Terra)
    }
}

@Composable
fun WChip(label: String, icon: ImageVector? = null, active: Boolean = false, onClick: (() -> Unit)? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(if (active) WColors.Terra else WColors.Card)
            .then(
                if (onClick != null) Modifier.clickable(
                    interactionSource = androidx.compose.foundation.interaction.MutableInteractionSource(),
                    indication = rememberRipple(bounded = true),
                    onClick = onClick,
                ) else Modifier
            )
            .then(if (!active) Modifier.background(Color.Transparent) else Modifier)
            .padding(horizontal = 13.dp, vertical = 8.dp),
    ) {
        if (icon != null) {
            WIcon(icon, null, tint = if (active) WColors.OnTerra else WColors.Ink, size = 15.dp)
            Spacer(Modifier.width(6.dp))
        }
        Text(label, size = 12, weight = FontWeight.Bold, color = if (active) WColors.OnTerra else WColors.Ink)
    }
}

/** Card outline style used across the app. */
fun Modifier.wCard(radius: Dp = 18.dp): Modifier = this
    .clip(RoundedCornerShape(radius))
    .background(WColors.Card)

@Composable
fun SourceTag(src: String) {
    val (bg, ink, label) = when (src) {
        "ga" -> Triple(WColors.TerraSoft, WColors.TerraDeep, "Tokybook")
        "lv" -> Triple(WColors.OliveSoft, WColors.OliveInk, "LibriVox")
        else -> Triple(WColors.BlueSoft, WColors.BlueInk, src)
    }
    Box(
        Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) { Text(label, size = 9, weight = FontWeight.ExtraBold, color = ink) }
}

@Composable
fun BottomNavBar(current: String, onSelect: (String) -> Unit) {
    val items = listOf(
        Triple("home", WIcons.Home, "home"),
        Triple("search", WIcons.Search, "search"),
        Triple("library", WIcons.Books, "library"),
        Triple("settings", WIcons.Gear, "settings"),
    )
    Row(
        Modifier
            .fillMaxWidth()
            .height(68.dp)
            .background(WColors.Card)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { (id, icon, labelKey) ->
            val on = current == id
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelect(id) }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                WIcon(icon, t(labelKey), tint = if (on) WColors.Terra else WColors.Muted2, size = 23.dp)
                Text(t(labelKey), size = 10, weight = FontWeight.Bold, color = if (on) WColors.Terra else WColors.Muted2)
                if (on) Box(Modifier.size(4.dp).clip(CircleShape).background(WColors.Terra))
            }
        }
    }
}

@Composable
fun MiniPlayer(ui: PlayerUi, onClick: () -> Unit) {
    if (ui.bookTitle == null) return
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .shadow(10.dp, RoundedCornerShape(18.dp))
            .wCard(18.dp)
            .clickable { onClick() }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(ui.cover, ui.bookTitle, ui.author, 0, Modifier.size(44.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(ui.bookTitle, size = 13, weight = FontWeight.Bold, maxLines = 1)
            Text(ui.chapterTitle ?: "", size = 11, color = WColors.Muted, maxLines = 1)
        }
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(WColors.Terra)
                .clickable { PlayerManager.toggle() },
            contentAlignment = Alignment.Center,
        ) {
            WIcon(if (ui.isPlaying) WIcons.Pause else WIcons.Play, "play/pause", tint = WColors.OnTerra, size = 18.dp)
        }
    }
    // thin progress line
    if (ui.durationMs > 0) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(3.dp).clip(RoundedCornerShape(99.dp)).background(WColors.Line)) {
            Box(
                Modifier
                    .fillMaxWidth((ui.positionMs.toFloat() / ui.durationMs).coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(Brush.horizontalGradient(listOf(WColors.Terra, WColors.Gold)))
            )
        }
    }
}

@Composable
fun LoadingBox(msg: String) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        WIcon(WIcons.Logo, null, tint = WColors.Terra, size = 44.dp)
        Spacer(Modifier.height(14.dp))
        Text(msg, size = 14, color = WColors.Muted, weight = FontWeight.Medium)
    }
}

@Composable
fun ErrorBox(msg: String, onRetry: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        WIcon(WIcons.Globe, null, tint = WColors.Muted2, size = 44.dp)
        Spacer(Modifier.height(14.dp))
        Text(msg, size = 14, color = WColors.Muted, align = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        WChip(t("retry"), icon = WIcons.Spark, active = true, onClick = onRetry)
    }
}
