package app.whispers

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** SharedPreferences-backed state: language, listening progress, saved books. */
class Prefs(context: Context) {
    private val sp: SharedPreferences = context.getSharedPreferences("whispers", Context.MODE_PRIVATE)

    // ---- language: "en" | "ar" | null (follow system) ----
    var lang: String?
        get() = sp.getString("lang", null)
        set(v) = sp.edit().putString("lang", v).apply()

    // ---- theme: "system" | "light" | "dark" ----
    var themeMode: String
        get() = sp.getString("theme", "system") ?: "system"
        set(v) = sp.edit().putString("theme", v).apply()

    fun effectiveLang(): String {
        val stored = lang
        if (stored == "ar" || stored == "en") return stored
        val sys = java.util.Locale.getDefault().language
        return if (sys.startsWith("ar")) "ar" else "en"
    }

    // ---- recent searches: newest first, max 8 ----
    var recentSearches: List<String>
        get() = runCatching {
            val a = JSONArray(sp.getString("recent_searches", "[]") ?: "[]")
            (0 until a.length()).map { a.getString(it) }
        }.getOrDefault(emptyList())
        set(v) = sp.edit().putString("recent_searches", JSONArray(v.take(8)).toString()).apply()

    fun addRecentSearch(q: String) {
        val t = q.trim()
        if (t.length < 2) return
        val l = recentSearches.toMutableList()
        l.remove(t)
        l.add(0, t)
        recentSearches = l
    }

    // ---- progress: one in-progress book + per-book resume points ----
    data class Progress(
        val bookKey: String, val gradIndex: Int = -1, val title: String, val author: String?, val cover: String?,
        val src: String, val srcId: String,
        val chapterIndex: Int, val chapterCount: Int, val positionMs: Long, val chapterSecs: Long?,
        val updatedAt: Long,
    ) {
        val fraction: Float
            get() = chapterSecs?.takeIf { it > 0 }?.let { (positionMs / 1000f / it).coerceIn(0f, 1f) } ?: 0f
    }

    fun saveProgress(p: Progress) {
        val o = JSONObject()
            .put("bookKey", p.bookKey).put("gradIndex", p.gradIndex).put("title", p.title).put("author", p.author)
            .put("cover", p.cover).put("src", p.src).put("srcId", p.srcId)
            .put("chapterIndex", p.chapterIndex).put("chapterCount", p.chapterCount)
            .put("positionMs", p.positionMs).put("chapterSecs", p.chapterSecs)
            .put("updatedAt", p.updatedAt)
        sp.edit().putString("progress_" + p.bookKey, o.toString()).apply()
        sp.edit().putString("last_book", p.bookKey).apply()
    }

    fun progressFor(bookKey: String): Progress? = readProgress(sp.getString("progress_" + bookKey, null))

    fun lastProgress(): Progress? {
        val k = sp.getString("last_book", null) ?: return null
        return progressFor(k)
    }

    private fun readProgress(s: String?): Progress? = s?.let {
        runCatching {
            val o = JSONObject(it)
            Progress(
                o.getString("bookKey"), o.optInt("gradIndex", -1), o.getString("title"), o.optString("author").ifBlank { null },
                o.optString("cover").ifBlank { null }, o.getString("src"), o.getString("srcId"),
                o.getInt("chapterIndex"), o.getInt("chapterCount"), o.getLong("positionMs"),
                if (o.isNull("chapterSecs")) null else o.getLong("chapterSecs"),
                o.getLong("updatedAt"),
            )
        }.getOrNull()
    }

    // ---- downloads registry (owned by Downloads) ----
    var downloadsJson: String
        get() = sp.getString("downloads_v1", "[]") ?: "[]"
        set(v) = sp.edit().putString("downloads_v1", v).apply()

    // ---- listening history (most recent first, capped at 100) ----
    data class HistoryEntry(
        val bookKey: String, val gradIndex: Int, val title: String, val author: String?, val cover: String?,
        val src: String, val srcId: String, val chapterIndex: Int, val chapterCount: Int,
        val positionMs: Long, val chapterSecs: Long?, val updatedAt: Long,
    )

    fun recordHistory(p: Progress) {
        val list = history().filterNot { it.bookKey == p.bookKey }.toMutableList()
        list.add(0, HistoryEntry(p.bookKey, p.gradIndex, p.title, p.author, p.cover, p.src, p.srcId,
            p.chapterIndex, p.chapterCount, p.positionMs, p.chapterSecs, p.updatedAt))
        val arr = JSONArray()
        list.take(100).forEach { h ->
            arr.put(JSONObject()
                .put("bookKey", h.bookKey).put("gradIndex", h.gradIndex).put("title", h.title)
                .put("author", h.author).put("cover", h.cover).put("src", h.src).put("srcId", h.srcId)
                .put("chapterIndex", h.chapterIndex).put("chapterCount", h.chapterCount)
                .put("positionMs", h.positionMs).put("chapterSecs", h.chapterSecs).put("updatedAt", h.updatedAt))
        }
        sp.edit().putString("history_v1", arr.toString()).apply()
    }

    fun history(): List<HistoryEntry> = runCatching {
        val a = JSONArray(sp.getString("history_v1", "[]") ?: "[]")
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            HistoryEntry(
                o.getString("bookKey"), o.optInt("gradIndex", -1), o.getString("title"),
                o.optString("author").ifBlank { null }, o.optString("cover").ifBlank { null },
                o.getString("src"), o.getString("srcId"), o.getInt("chapterIndex"), o.getInt("chapterCount"),
                o.getLong("positionMs"), if (o.isNull("chapterSecs")) null else o.getLong("chapterSecs"), o.getLong("updatedAt"),
            )
        }
    }.getOrDefault(emptyList())

    fun clearHistory() = sp.edit().remove("history_v1").apply()

    // ---- saved books (library) ----
    fun saved(): List<BookSummary> {
        val s = sp.getString("saved_books", "[]") ?: "[]"
        return runCatching {
            val a = JSONArray(s)
            (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                BookSummary(
                    key = o.getString("key"), title = o.getString("title"),
                    author = o.optString("author").ifBlank { null },
                    cover = o.optString("cover").ifBlank { null },
                    language = o.optString("language").ifBlank { null },
                    year = null,
                    sources = listOf(AudioSource(o.getString("src"), o.getString("srcId"), o.optString("cover").ifBlank { null })),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun isSaved(bookKey: String): Boolean = saved().any { it.key == bookKey }

    fun toggleSaved(b: BookSummary, src: AudioSource): Boolean {
        val list = saved().toMutableList()
        val idx = list.indexOfFirst { it.key == b.key }
        val nowSaved: Boolean
        if (idx >= 0) {
            list.removeAt(idx); nowSaved = false
        } else {
            list.add(0, b.copy(sources = listOf(src))); nowSaved = true
        }
        val a = JSONArray()
        list.forEach { item ->
            val s = item.sources.first()
            a.put(JSONObject().put("key", item.key).put("title", item.title)
                .put("author", item.author).put("cover", item.cover)
                .put("language", item.language).put("src", s.src).put("srcId", s.id))
        }
        sp.edit().putString("saved_books", a.toString()).apply()
        return nowSaved
    }
}
