package app.whispers.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ripple.rememberRipple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.whispers.*
import app.whispers.R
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

/** Deterministic generative artwork, seeded per book: every cover is its own small scene
 *  (sun over dunes, arches, waves, palm sprig) in the warm Whispers palette. */
@Composable
fun GenerativeArt(seedIn: Int, c1: Color, c2: Color, modifier: Modifier = Modifier) {
    val seed = kotlin.math.abs(seedIn)
    val scene = seed % 4
    val accent = Color(0xFFF7EFE1)
    val gold = Color(0xFFD9A441)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(listOf(c1, c2)))
        when (scene) {
            0 -> {
                val sunX = w * (0.55f + (seed shr 3) % 30 / 100f)
                drawCircle(gold.copy(alpha = 0.95f), radius = w * 0.17f, center = Offset(sunX, h * 0.30f))
                drawCircle(accent.copy(alpha = 0.22f), radius = w * 0.26f, center = Offset(sunX, h * 0.30f))
                for (i in 0..2) {
                    val yBase = h * (0.62f + i * 0.14f)
                    val p = Path()
                    p.moveTo(0f, yBase)
                    p.quadraticBezierTo(w * (0.3f + i * 0.15f), yBase - h * 0.13f, w, yBase + h * 0.02f)
                    p.lineTo(w, h); p.lineTo(0f, h); p.close()
                    drawPath(p, c2.copy(alpha = 0.35f + i * 0.2f))
                }
            }
            1 -> {
                val n = 3
                for (i in 0 until n) {
                    val aw = w * 0.24f
                    val left = w * 0.5f + (i - 1) * aw * 1.25f - aw / 2
                    val top = h * 0.34f + (i % 2) * h * 0.06f
                    val p = Path()
                    p.moveTo(left, h)
                    p.lineTo(left, top + aw / 2)
                    p.arcTo(androidx.compose.ui.geometry.Rect(left, top, left + aw, top + aw), 180f, 180f, false)
                    p.lineTo(left + aw, h)
                    p.close()
                    drawPath(p, accent.copy(alpha = 0.16f + i * 0.07f))
                }
                drawCircle(gold.copy(alpha = 0.85f), radius = w * 0.045f, center = Offset(w * 0.5f, h * 0.22f))
            }
            2 -> {
                val cx = if ((seed shr 2) % 2 == 0) 0f else w
                for (i in 1..5) {
                    drawCircle(
                        accent.copy(alpha = 0.28f - i * 0.04f),
                        radius = w * 0.22f * i,
                        center = Offset(cx, h * 0.75f),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.028f),
                    )
                }
                drawCircle(gold.copy(alpha = 0.9f), radius = w * 0.05f, center = Offset(w * 0.5f, h * 0.25f))
            }
            else -> {
                val stemX = w * 0.5f
                val stemTop = h * 0.24f
                val stemBot = h * 0.78f
                drawLine(accent.copy(alpha = 0.75f), Offset(stemX, stemTop), Offset(stemX, stemBot), strokeWidth = w * 0.018f)
                for (i in 0..4) {
                    val y = stemTop + (stemBot - stemTop) * i / 4.5f
                    val len = w * (0.20f - i * 0.016f)
                    for (dir in listOf(-1, 1)) {
                        val p = Path()
                        p.moveTo(stemX, y)
                        p.quadraticBezierTo(stemX + dir * len * 0.6f, y - h * 0.05f, stemX + dir * len, y - h * 0.02f)
                        p.quadraticBezierTo(stemX + dir * len * 0.55f, y + h * 0.015f, stemX, y)
                        drawPath(p, accent.copy(alpha = 0.32f))
                    }
                }
                drawCircle(gold.copy(alpha = 0.9f), radius = w * 0.04f, center = Offset(stemX, stemTop - h * 0.045f))
            }
        }
        var g = seed
        repeat(28) {
            g = (g * 1103515245 + 12345) and 0x7fffffff
            val x = (g % 1000) / 1000f * w
            g = (g * 1103515245 + 12345) and 0x7fffffff
            val y = (g % 1000) / 1000f * h
            drawCircle(accent.copy(alpha = 0.10f), radius = w * 0.006f, center = Offset(x, y))
        }
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, c2.copy(alpha = 0.55f)), startY = h * 0.55f, endY = h),
        )
    }
}

/** Book cover: generative art underneath, network image on top when available (graceful fallback on failure). */
@Composable
fun CoverImage(cover: String?, title: String, author: String?, gradIndex: Int, modifier: Modifier = Modifier, big: Boolean = false) {
    val (c1, c2) = WColors.coverGradients[gradIndex.coerceIn(0, WColors.coverGradients.lastIndex)]
    Box(modifier = modifier.clip(RoundedCornerShape(14.dp))) {
        GenerativeArt(title.hashCode() + gradIndex * 31, c1, c2, Modifier.matchParentSize())
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp)
        ) {
            Text(
                title, color = Color(0xFFFFF6EA), size = if (big) 17 else 12,
                weight = FontWeight.Bold, display = true, maxLines = 3,
                lineHeight = if (big) 22 else 16,
            )
            if (!author.isNullOrBlank()) {
                Text(
                    author, color = Color(0xE6FFF6EA),
                    size = if (big) 11 else 9, maxLines = 1, weight = FontWeight.Medium,
                )
            }
        }
        if (cover != null) {
            AsyncImage(
                model = Api.imgUrl(cover),
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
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
    val lang = LocalLang.current
    val (bg, ink, label) = when (src) {
        "rw" -> Triple(WColors.OliveSoft, WColors.OliveInk, if (lang == "ar") "راوي" else "Rawy")
        "ih" -> Triple(WColors.GoldSoft, WColors.GoldInk, if (lang == "ar") "دار الإسلام" else "IslamHouse")
        "ga" -> Triple(WColors.TerraSoft, WColors.TerraDeep, "Golden")
        "lv" -> Triple(WColors.OliveSoft, WColors.OliveInk, "LibriVox")
        "ia" -> Triple(WColors.BlueSoft, WColors.BlueInk, "Archive")
        "pod" -> Triple(WColors.GoldSoft, WColors.GoldInk, if (lang == "ar") "بودكاست" else "Podcast")
        "lnk" -> Triple(WColors.TerraSoft, WColors.TerraDeep, if (lang == "ar") "رابط" else "Link")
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
    val gi = if (ui.gradIndex >= 0) ui.gradIndex else (ui.bookKey ?: "").hashCode().ushr(1) % WColors.coverGradients.size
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
        CoverImage(ui.cover, ui.bookTitle, ui.author, gi, Modifier.size(44.dp))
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
        Image(painterResource(R.drawable.whispers_mark), null, Modifier.size(56.dp))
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
