package app.whispers

import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * whispers custom icon set — hand-drawn rounded line icons (no emoji, no stock icons).
 * All icons share: 24dp viewport, 1.9 rounded stroke unless filled.
 */
object WIcons {
    private fun line(name: String, data: String, strokeW: Float = 1.9f): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).addPath(
            pathData = addPathNodes(data),
            fill = null,
            stroke = SolidColor(androidx.compose.ui.graphics.Color.Black),
            strokeLineWidth = strokeW,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()

    private fun filled(name: String, data: String): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).addPath(pathData = addPathNodes(data), fill = SolidColor(androidx.compose.ui.graphics.Color.Black)).build()

    val Logo by lazy { line("logo", "M5 9.5v5M9.5 6.5v11M14 4v16M18.5 8v8", 2.2f) }
    val Home by lazy { line("home", "M4.5 11.2 12 4.8l7.5 6.4M6.3 9.8V19h3.9v-4.6h3.6V19h3.9V9.8") }
    val Search by lazy { line("search", "M11 4.8a6.2 6.2 0 1 0 0 12.4 6.2 6.2 0 0 0 0-12.4zM15.8 15.8 20.5 20.5") }
    val Books by lazy { line("books", "M3.6 5.9a1.3 1.3 0 0 1 1.3-1.3h1.6a1.3 1.3 0 0 1 1.3 1.3v12.2a1.3 1.3 0 0 1-1.3 1.3H4.9a1.3 1.3 0 0 1-1.3-1.3zM9.4 5.9a1.3 1.3 0 0 1 1.3-1.3h1.6a1.3 1.3 0 0 1 1.3 1.3v12.2a1.3 1.3 0 0 1-1.3 1.3h-1.6a1.3 1.3 0 0 1-1.3-1.3zM14.9 5.6l4-1.1 2.6 13.7-4 1.1z") }
    val User by lazy { line("user", "M12 4.4a3.8 3.8 0 1 0 0 7.6 3.8 3.8 0 0 0 0-7.6zM5 19.6c.8-3.9 3.6-5.6 7-5.6s6.2 1.7 7 5.6") }
    val Sun by lazy { line("sun", "M12 7.6a4.4 4.4 0 1 0 0 8.8 4.4 4.4 0 0 0 0-8.8zM12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6l1.4 1.4M17 17l1.4 1.4M18.4 5.6 17 7M7 17l-1.4 1.4") }
    val Gear by lazy { line("gear", "M12 8.8a3.2 3.2 0 1 0 0 6.4 3.2 3.2 0 0 0 0-6.4zM12 3.5v2.2M12 18.3v2.2M3.5 12h2.2M18.3 12h2.2M6 6l1.6 1.6M16.4 16.4 18 18M18 6l-1.6 1.6M7.6 16.4 6 18") }
    val Play by lazy { filled("play", "M8.6 5.8 18 12l-9.4 6.2z") }
    val Pause by lazy { filled("pause", "M7 6.9a1.4 1.4 0 0 1 1.4-1.4h.6a1.4 1.4 0 0 1 1.4 1.4v10.2a1.4 1.4 0 0 1-1.4 1.4h-.6A1.4 1.4 0 0 1 7 17.1zM13.6 6.9a1.4 1.4 0 0 1 1.4-1.4h.6a1.4 1.4 0 0 1 1.4 1.4v10.2a1.4 1.4 0 0 1-1.4 1.4H15a1.4 1.4 0 0 1-1.4-1.4z") }
    val Download by lazy { line("download", "M12 4.5v10M7.6 10.6l4.4 4.4 4.4-4.4M5 19.2h14") }
    val Share by lazy { line("share", "M16.6 8.1a2.5 2.5 0 1 0-2.4-3.1L8.9 8.9a2.5 2.5 0 1 0 0 3.7l5.3 3.9a2.5 2.5 0 1 0 .9-1.4l-5.3-3.9a2.6 2.6 0 0 0 0-1.1l5.3-3.9c.4.5 1 .9 1.5.9z") }
    val Check by lazy { line("check", "M5 12.6l4.4 4.4L19 7.4") }
    val Trash by lazy { line("trash", "M5 7h14M10 7V5.4A1.4 1.4 0 0 1 11.4 4h1.2A1.4 1.4 0 0 1 14 5.4V7M6.6 7l.7 11.3a1.6 1.6 0 0 0 1.6 1.5h6.2a1.6 1.6 0 0 0 1.6-1.5L17.4 7M10 11v5.4M14 11v5.4") }
    val History by lazy { line("history", "M4.6 12a7.4 7.4 0 1 1 2.1 5.2M4.6 12H3M4.6 12l1.7-1.9M12 8.2v4l3 1.7") }
    val Queue by lazy { line("queue", "M9.4 6.2h10.4M9.4 12h10.4M9.4 17.8h10.4M3.8 5.4v5.2l4.2-2.6z") }
    val Heart by lazy { line("heart", "M12 19.8S4.6 14.9 4.6 9.8C4.6 7 6.8 5 9.3 5c1.3 0 2.2.5 2.7 1.3C12.5 5.5 13.4 5 14.7 5c2.5 0 4.7 2 4.7 4.8 0 5.1-7.4 10-7.4 10z") }
    val HeartFill by lazy { filled("heartFill", "M12 19.8S4.6 14.9 4.6 9.8C4.6 7 6.8 5 9.3 5c1.3 0 2.2.5 2.7 1.3C12.5 5.5 13.4 5 14.7 5c2.5 0 4.7 2 4.7 4.8 0 5.1-7.4 10-7.4 10z") }
    val Moon by lazy { line("moon", "M19.8 14.2A8.3 8.3 0 1 1 9.8 4.2a6.8 6.8 0 0 0 10 10z") }
    val Leaf by lazy { line("leaf", "M5.5 18.5C5.5 10.5 10.5 5.5 18.5 5.5c0 8-5 13-13 13zM5.5 18.5C9 15 12.5 11.5 16 8") }
    val Mystery by lazy { line("mystery", "M12 4.6a4.4 4.4 0 1 0 0 8.8 4.4 4.4 0 0 0 0-8.8zM10.7 12.6 9.3 19h5.4l-1.4-6.4") }
    val Dice by lazy { line("dice", "M9 4.5h6a4.5 4.5 0 0 1 4.5 4.5v6a4.5 4.5 0 0 1-4.5 4.5H9A4.5 4.5 0 0 1 4.5 15V9A4.5 4.5 0 0 1 9 4.5z") }
    val DiceDots by lazy { filled("diceDots", "M9.2 7.7a1.5 1.5 0 1 0 0 3 1.5 1.5 0 0 0 0-3zM14.8 7.7a1.5 1.5 0 1 0 0 3 1.5 1.5 0 0 0 0-3zM9.2 13.3a1.5 1.5 0 1 0 0 3 1.5 1.5 0 0 0 0-3zM14.8 13.3a1.5 1.5 0 1 0 0 3 1.5 1.5 0 0 0 0-3z") }
    val Spark by lazy { line("spark", "M12 3.5 13.7 10l6.5 1.7-6.5 1.7L12 19.9l-1.7-6.5-6.5-1.7L10.3 10z") }
    val List by lazy { line("list", "M9.2 6.2h11M9.2 12h11M9.2 17.8h11") }
    val ListDots by lazy { filled("listDots", "M4.9 4.8a1.4 1.4 0 1 0 0 2.8 1.4 1.4 0 0 0 0-2.8zM4.9 10.6a1.4 1.4 0 1 0 0 2.8 1.4 1.4 0 0 0 0-2.8zM4.9 16.4a1.4 1.4 0 1 0 0 2.8 1.4 1.4 0 0 0 0-2.8z") }
    val Gauge by lazy { line("gauge", "M4.5 15.5a7.5 7.5 0 0 1 15 0M12 15.5 15.8 9.8") }
    val GaugeDot by lazy { filled("gaugeDot", "M12 13.9a1.6 1.6 0 1 0 0 3.2 1.6 1.6 0 0 0 0-3.2z") }
    val Prev by lazy { filled("prev", "M18 6.2 9.8 12 18 17.8zM5.5 5.5h2v13h-2z") }
    val Next by lazy { filled("next", "M6 6.2 14.2 12 6 17.8zM16.5 5.5h2v13h-2z") }
    val Rewind by lazy { line("rewind", "M4.8 9A7.4 7.4 0 1 1 4.5 14M4.4 5.4 4.8 9l3.6-.4") }
    val Forward by lazy { line("forward", "M19.2 9a7.4 7.4 0 1 0 .3 5M19.6 5.4 19.2 9l-3.6-.4") }
    val ChevronDown by lazy { line("chevronDown", "M6 9.5l6 6 6-6") }
    val Back by lazy { line("back", "M14.5 6 8.5 12l6 6") }
    val More by lazy { filled("more", "M5.5 10.5a1.5 1.5 0 1 0 0 3 1.5 1.5 0 0 0 0-3zM12 10.5a1.5 1.5 0 1 0 0 3 1.5 1.5 0 0 0 0-3zM18.5 10.5a1.5 1.5 0 1 0 0 3 1.5 1.5 0 0 0 0-3z") }
    val Clock by lazy { line("clock", "M12 4.5a7.5 7.5 0 1 0 0 15 7.5 7.5 0 0 0 0-15zM12 8.2V12l3 2") }
    val Close by lazy { line("close", "M6 6l12 12M18 6 6 18") }
    val Menu by lazy { line("menu", "M4.5 7h15M4.5 12h15M4.5 17h15") }
    val Link by lazy { line("link", "M10 14.2a3.6 3.6 0 0 0 5.4.4l2.8-2.8a3.6 3.6 0 0 0-5.1-5.1l-1.6 1.6M14 9.8a3.6 3.6 0 0 0-5.4-.4l-2.8 2.8a3.6 3.6 0 0 0 5.1 5.1l1.6-1.6") }
    val Globe by lazy { line("globe", "M12 4.5a7.5 7.5 0 1 0 0 15 7.5 7.5 0 0 0 0-15zM4.5 12h15M12 4.5c-4.8 4.8-4.8 10.2 0 15M12 4.5c4.8 4.8 4.8 10.2 0 15") }
}
