package app.whispers

import android.net.Uri
import java.net.URLDecoder

/**
 * Verifies and repairs chapter ordering on the client as a defense-in-depth layer.
 * Handles Arabic-Indic digits (٠-٩), Arabic ordinal words (المقدمة..التاسع والتسعون..الخاتمة),
 * structural labels (الجزء/الفصل/الباب/الحلقة/part/ch/track), and natural filename sorting.
 */
object ChapterOrdering {
    private val arUnits = mapOf(
        "اول" to 1, "اولي" to 1, "حادي" to 1, "حاديه" to 1, "واحد" to 1, "واحده" to 1,
        "ثاني" to 2, "ثانيه" to 2, "اثنين" to 2, "اتنين" to 2, "ثنتين" to 2,
        "ثالث" to 3, "ثالثه" to 3, "ثلاثه" to 3, "ثلاث" to 3,
        "رابع" to 4, "رابعه" to 4, "اربعه" to 4, "اربع" to 4,
        "خامس" to 5, "خامسه" to 5, "خمسه" to 5, "خمس" to 5,
        "سادس" to 6, "سادسه" to 6, "سته" to 6, "ست" to 6,
        "سابع" to 7, "سابعه" to 7, "سبعه" to 7, "سبع" to 7,
        "ثامن" to 8, "ثامنه" to 8, "ثمانيه" to 8, "ثمان" to 8,
        "تاسع" to 9, "تاسعه" to 9, "تسعه" to 9, "تسع" to 9,
        "عاشر" to 10, "عاشره" to 10, "عشره" to 10, "عشر" to 10,
    )

    private val arTens = mapOf(
        "عشرون" to 20, "عشرين" to 20,
        "ثلاثون" to 30, "ثلاثين" to 30,
        "اربعون" to 40, "اربعين" to 40,
        "خمسون" to 50, "خمسين" to 50,
        "ستون" to 60, "ستين" to 60,
        "سبعون" to 70, "سبعين" to 70,
        "ثمانون" to 80, "ثمانين" to 80,
        "تسعون" to 90, "تسعين" to 90,
    )

    private const val UNIT_PAT = "(?:اولي?|حادي[هة]?|واحد[هة]?|ثاني[هة]?|اثنين|اتنين|ثنتين|ثالث[هة]?|ثلاث[هة]?|رابع[هة]?|اربع[هة]?|خامس[هة]?|خمس[هة]?|سادس[هة]?|ست[هة]?|سابع[هة]?|سبع[هة]?|ثامن[هة]?|ثماني?[هة]?|تاسع[هة]?|تسع[هة]?|عاشر[هة]?|عشر[هة]?)"
    private const val TENS_PAT = "(?:عشرون|عشرين|ثلاثون|ثلاثين|اربعون|اربعين|خمسون|خمسين|ستون|ستين|سبعون|سبعين|ثمانون|ثمانين|تسعون|تسعين)"

    private val prologueRe = Regex("(?:^|[\\s_\\-:./])(?:ال?مقدم[هة]|تمهيد|مدخل|استهلال|تقديم|افتتاحي[هة]|prologue|intro(?:duction)?|preface)(?:$|[\\s_\\-:./])", RegexOption.IGNORE_CASE)
    private val epilogueRe = Regex("(?:^|[\\s_\\-:./])(?:ال?خاتم[هة]|ال?نهاي[هة]|ال?اخير[هة]?|epilogue|outro|conclusion)(?:$|[\\s_\\-:./])", RegexOption.IGNORE_CASE)
    private val comp20Re = Regex("(?:^|[\\s_\\-:.])(?:ال)?($UNIT_PAT)\\s+و\\s*(?:ال)?($TENS_PAT)(?:$|[\\s_\\-:.])")
    private val comp10Re = Regex("(?:^|[\\s_\\-:.])(?:ال)?($UNIT_PAT)\\s+(?:ال)?عشر[هة]?(?:$|[\\s_\\-:.])")
    private val tensRe = Regex("(?:^|[\\s_\\-:.])(?:ال)?($TENS_PAT)(?:$|[\\s_\\-:.])")
    private val unitRe = Regex("(?:^|[\\s_\\-:.])(?:ال)?($UNIT_PAT)(?:$|[\\s_\\-:.])")

    private val arOrNum = "(?:\\d{1,4}|(?:ال)?$UNIT_PAT(?:\\s+(?:و\\s*)?(?:ال)?(?:$TENS_PAT|عشر[هة]?))?|(?:ال)?$TENS_PAT)"
    private val groupRe = Regex("(?:مجلد|المجلد|كتاب|الكتاب|قسم|القسم|شريط|الشريط|موسم|الموسم|cd|disc|disk|vol|volume|book|season)\\s*[-_.:#]*\\s*($arOrNum)", RegexOption.IGNORE_CASE)
    private val subRe = Regex("(?:فصل|الفصل|باب|الباب|حلقه|الحلقه|درس|الدرس|لوحه|اللوحه|chapter|chap|ch|ep|episode|track|section|sec)\\s*[-_.:#]*\\s*($arOrNum)", RegexOption.IGNORE_CASE)
    private val partRe = Regex("(?:جزء|الجزء|part|pt)\\s*[-_.:#]*\\s*($arOrNum)", RegexOption.IGNORE_CASE)
    private val shortItemRe = Regex("(?:^|[\\s_\\-.])(?:ج|ف|ح|p)\\s*[-_.:#]*\\s*(\\d{1,4})(?:$|[\\s_\\-.])", RegexOption.IGNORE_CASE)
    private val leadNumRe = Regex("^\\s*(\\d{1,4})(?:[\\s_\\-.]|$)")
    private val trailNumRe = Regex("(?:[\\s_\\-.]|^)(\\d{1,4})\\s*$")

    private val bitrateRe = Regex("\\b(?:32|48|64|96|128|160|192|256|320)\\s*k(?:bps|b)?\\b", RegexOption.IGNORE_CASE)
    private val dateNoiseRe = Regex("\\b20\\d{6}\\b")
    private val yearNoiseRe = Regex("\\b(?:19\\d{2}|20[0-3]\\d)\\b")

    private fun toLatinDigits(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) {
            when (c) {
                in '\u0660'..'\u0669' -> sb.append(('0'.code + (c.code - 0x0660)).toChar())
                in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (c.code - 0x06F0)).toChar())
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun normAr(s: String): String = toLatinDigits(s)
        .replace(Regex("[\\u064B-\\u065F\\u0670\\u0640]"), "")
        .replace(Regex("[\\u0623\\u0625\\u0622\\u0671]"), "\u0627")
        .replace('\u0649', '\u064A')
        .replace('\u0626', '\u064A')
        .replace('\u0624', '\u0648')
        .replace('\u0629', '\u0647')

    private fun parseArabicOrdinal(raw: String): Int? {
        val s = normAr(raw).lowercase().trim()
        if (s.isEmpty()) return null
        if (prologueRe.containsMatchIn(s)) return 0
        if (epilogueRe.containsMatchIn(s)) return 999999

        comp20Re.find(s)?.let { m ->
            val u = arUnits[m.groupValues[1].removePrefix("ال")]
            val t = arTens[m.groupValues[2].removePrefix("ال")]
            if (u != null && t != null) return t + u
        }
        comp10Re.find(s)?.let { m ->
            val u = arUnits[m.groupValues[1].removePrefix("ال")]
            if (u != null && u in 1..9) return 10 + u
        }
        tensRe.find(s)?.let { m ->
            arTens[m.groupValues[1]]?.let { return it }
        }
        unitRe.find(s)?.let { m ->
            arUnits[m.groupValues[1]]?.let { return it }
        }
        return null
    }

    private fun cleanNoise(s: String): String = normAr(s)
        .replace(bitrateRe, " ")
        .replace(dateNoiseRe, " ")
        .replace(yearNoiseRe, " ")

    private fun parseVal(raw: String): Int? {
        val t = raw.trim()
        return t.toIntOrNull() ?: parseArabicOrdinal(t)
    }

    private fun extractKeys(text: String): Pair<Int?, Int?> {
        val cleaned = cleanNoise(text)
        if (prologueRe.containsMatchIn(cleaned)) return 0 to 0
        if (epilogueRe.containsMatchIn(cleaned)) return 0 to 999999

        var group = groupRe.find(cleaned)?.groupValues?.getOrNull(1)?.let(::parseVal)
        val partMatch = partRe.find(cleaned)
        val subMatch = subRe.find(cleaned)
        var item: Int? = null
        if (group == null && partMatch != null && subMatch != null) {
            group = partMatch.groupValues.getOrNull(1)?.let(::parseVal)
            item = subMatch.groupValues.getOrNull(1)?.let(::parseVal)
        }
        if (item == null) {
            item = (subMatch ?: partMatch)?.groupValues?.getOrNull(1)?.let(::parseVal)
        }
        if (item == null) item = shortItemRe.find(cleaned)?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (item == null) item = parseArabicOrdinal(cleaned)
        if (item == null) {
            item = leadNumRe.find(cleaned)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: trailNumRe.find(cleaned)?.groupValues?.getOrNull(1)?.toIntOrNull()
        }
        return group to item
    }

    private fun basename(url: String): String = runCatching {
        val seg = Uri.parse(url).lastPathSegment ?: url
        URLDecoder.decode(seg, "UTF-8").replace(Regex("\\.[a-z0-9]{2,5}$", RegexOption.IGNORE_CASE), "")
    }.getOrDefault(url)

    private fun naturalCompare(a: String, b: String): Int {
        val sa = toLatinDigits(a).lowercase()
        val sb = toLatinDigits(b).lowercase()
        var ia = 0
        var ib = 0
        while (ia < sa.length && ib < sb.length) {
            val ca = sa[ia]
            val cb = sb[ib]
            if (ca.isDigit() && cb.isDigit()) {
                var ea = ia
                while (ea < sa.length && sa[ea].isDigit()) ea++
                var eb = ib
                while (eb < sb.length && sb[eb].isDigit()) eb++
                val na = sa.substring(ia, ea).trimStart('0')
                val nb = sb.substring(ib, eb).trimStart('0')
                if (na.length != nb.length) return na.length.compareTo(nb.length)
                val cmp = na.compareTo(nb)
                if (cmp != 0) return cmp
                ia = ea
                ib = eb
            } else {
                if (ca != cb) return ca.compareTo(cb)
                ia++
                ib++
            }
        }
        return sa.length.compareTo(sb.length)
    }

    fun ensureOrdered(chapters: List<Chapter>, serverVerified: Boolean): List<Chapter> {
        if (chapters.size <= 1) {
            return chapters.mapIndexed { idx, ch -> ch.copy(n = idx + 1) }
        }
        if (serverVerified && chapters.withIndex().all { (i, c) -> c.n == i + 1 }) {
            return chapters
        }

        data class Node(val ch: Chapter, val idx: Int, val base: String, val group: Int?, val item: Int?)

        val nodes = chapters.mapIndexed { idx, ch ->
            val base = basename(ch.url)
            val tk = extractKeys(ch.title ?: "")
            val fk = extractKeys(base)
            val g = tk.first ?: fk.first
            val it = ch.n ?: tk.second ?: fk.second
            Node(ch, idx, base, g, it)
        }

        val withKeys = nodes.count { it.item != null }
        val distinctKeys = nodes.mapNotNull { it.item?.let { k -> "${it.group ?: 0}:$k" } }.toSet().size

        val sorted = if (withKeys >= maxOf(2, (nodes.size + 1) / 2) && distinctKeys >= 2) {
            nodes.sortedWith { a, b ->
                val ga = a.group ?: 0
                val gb = b.group ?: 0
                if (ga != gb) return@sortedWith ga.compareTo(gb)
                val ia = a.item ?: Int.MAX_VALUE
                val ib = b.item ?: Int.MAX_VALUE
                if (ia != ib) return@sortedWith ia.compareTo(ib)
                val nc = naturalCompare(a.base, b.base)
                if (nc != 0) nc else a.idx.compareTo(b.idx)
            }
        } else {
            nodes.sortedWith { a, b ->
                val nc = naturalCompare(a.base, b.base)
                if (nc != 0) nc else a.idx.compareTo(b.idx)
            }
        }

        return sorted.mapIndexed { idx, node -> node.ch.copy(n = idx + 1) }
    }
}
