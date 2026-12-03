package app.whispers

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

/** SharedPreferences-backed state: language, progress, completion, bookmarks, playlists, stats, FX, and cloud sync. */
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
        val sys = Locale.getDefault().language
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
        sp.edit().putString("progress_" + p.bookKey, o.toString()).putString("last_book", p.bookKey).apply()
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
        saveHistoryList(list)
    }

    private fun saveHistoryList(list: List<HistoryEntry>) {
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
        return runCatching { parseSavedArray(JSONArray(s)) }.getOrDefault(emptyList())
    }

    private fun parseSavedArray(a: JSONArray): List<BookSummary> = (0 until a.length()).mapNotNull { i ->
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

    private fun saveSavedList(list: List<BookSummary>) {
        val a = JSONArray()
        list.forEach { item ->
            val s = item.sources.firstOrNull() ?: return@forEach
            a.put(JSONObject().put("key", item.key).put("title", item.title)
                .put("author", item.author).put("cover", item.cover)
                .put("language", item.language).put("src", s.src).put("srcId", s.id))
        }
        sp.edit().putString("saved_books", a.toString()).apply()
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
        saveSavedList(list)
        return nowSaved
    }

    // ---- completed chapters per book ----
    private fun loadCompletedObj(): JSONObject = runCatching {
        JSONObject(sp.getString("completed_v1", "{}") ?: "{}")
    }.getOrDefault(JSONObject())

    fun completedChapters(bookKey: String): Set<Int> {
        val arr = loadCompletedObj().optJSONArray(bookKey) ?: return emptySet()
        return (0 until arr.length()).map { arr.optInt(it) }.filter { it > 0 }.toSet()
    }

    fun isChapterDone(bookKey: String, chN: Int): Boolean = chN in completedChapters(bookKey)

    fun setChapterDone(bookKey: String, chN: Int, done: Boolean) {
        if (chN <= 0 || bookKey.isBlank()) return
        val obj = loadCompletedObj()
        val set = completedChapters(bookKey).toMutableSet()
        if (done) set.add(chN) else set.remove(chN)
        if (set.isEmpty()) obj.remove(bookKey)
        else obj.put(bookKey, JSONArray(set.sorted()))
        sp.edit().putString("completed_v1", obj.toString()).apply()
    }

    fun bookCompletionFraction(bookKey: String, totalChapters: Int): Float {
        if (totalChapters <= 0) return 0f
        return (completedChapters(bookKey).size.toFloat() / totalChapters).coerceIn(0f, 1f)
    }

    fun totalCompletedChapters(): Int {
        val obj = loadCompletedObj()
        var sum = 0
        for (k in obj.keys()) sum += obj.optJSONArray(k)?.length() ?: 0
        return sum
    }

    // ---- bookmarks & notes ----
    data class Bookmark(
        val id: String,
        val bookKey: String,
        val bookTitle: String,
        val chapterIndex: Int,
        val chapterTitle: String?,
        val positionMs: Long,
        val note: String,
        val createdAt: Long,
    )

    fun allBookmarks(): List<Bookmark> = runCatching {
        val a = JSONArray(sp.getString("bookmarks_v1", "[]") ?: "[]")
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            Bookmark(
                id = o.getString("id"),
                bookKey = o.getString("bookKey"),
                bookTitle = o.optString("bookTitle"),
                chapterIndex = o.optInt("chapterIndex", 0),
                chapterTitle = o.strOrNull("chapterTitle"),
                positionMs = o.optLong("positionMs", 0L),
                note = o.optString("note"),
                createdAt = o.optLong("createdAt", 0L),
            )
        }
    }.getOrDefault(emptyList())

    fun bookmarksFor(bookKey: String): List<Bookmark> = allBookmarks().filter { it.bookKey == bookKey }

    private fun saveBookmarks(list: List<Bookmark>) {
        val a = JSONArray()
        list.take(300).forEach { b ->
            a.put(JSONObject()
                .put("id", b.id).put("bookKey", b.bookKey).put("bookTitle", b.bookTitle)
                .put("chapterIndex", b.chapterIndex).put("chapterTitle", b.chapterTitle)
                .put("positionMs", b.positionMs).put("note", b.note).put("createdAt", b.createdAt))
        }
        sp.edit().putString("bookmarks_v1", a.toString()).apply()
    }

    fun addBookmark(bookKey: String, bookTitle: String, chapterIndex: Int, chapterTitle: String?, positionMs: Long, note: String): Bookmark {
        val bm = Bookmark(
            id = UUID.randomUUID().toString(),
            bookKey = bookKey,
            bookTitle = bookTitle,
            chapterIndex = chapterIndex,
            chapterTitle = chapterTitle,
            positionMs = positionMs,
            note = note.trim(),
            createdAt = System.currentTimeMillis(),
        )
        val list = allBookmarks().toMutableList()
        list.add(0, bm)
        saveBookmarks(list)
        return bm
    }

    fun deleteBookmark(id: String) {
        saveBookmarks(allBookmarks().filterNot { it.id == id })
    }

    // ---- custom playlists ----
    data class Playlist(val id: String, val name: String, val books: List<BookSummary>, val updatedAt: Long)

    fun playlists(): List<Playlist> = runCatching {
        val a = JSONArray(sp.getString("playlists_v1", "[]") ?: "[]")
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val books = parseSavedArray(o.optJSONArray("books") ?: JSONArray())
            Playlist(o.getString("id"), o.getString("name"), books, o.optLong("updatedAt", 0L))
        }
    }.getOrDefault(emptyList())

    private fun savePlaylists(list: List<Playlist>) {
        val a = JSONArray()
        for (pl in list) {
            val ba = JSONArray()
            for (b in pl.books) {
                val s = b.sources.firstOrNull() ?: continue
                ba.put(JSONObject().put("key", b.key).put("title", b.title)
                    .put("author", b.author).put("cover", b.cover)
                    .put("language", b.language).put("src", s.src).put("srcId", s.id))
            }
            a.put(JSONObject().put("id", pl.id).put("name", pl.name).put("books", ba).put("updatedAt", pl.updatedAt))
        }
        sp.edit().putString("playlists_v1", a.toString()).apply()
    }

    fun createPlaylist(name: String): Playlist {
        val clean = name.trim()
        val pl = Playlist(UUID.randomUUID().toString(), clean, emptyList(), System.currentTimeMillis())
        val list = playlists().toMutableList()
        list.add(0, pl)
        savePlaylists(list)
        return pl
    }

    fun deletePlaylist(id: String) {
        savePlaylists(playlists().filterNot { it.id == id })
    }

    fun addBookToPlaylist(playlistId: String, book: BookSummary, src: AudioSource) {
        val list = playlists().map { pl ->
            if (pl.id != playlistId) pl
            else {
                val filtered = pl.books.filterNot { it.key == book.key }
                pl.copy(books = listOf(book.copy(sources = listOf(src))) + filtered, updatedAt = System.currentTimeMillis())
            }
        }
        savePlaylists(list)
    }

    fun removeBookFromPlaylist(playlistId: String, bookKey: String) {
        val list = playlists().map { pl ->
            if (pl.id != playlistId) pl
            else pl.copy(books = pl.books.filterNot { it.key == bookKey }, updatedAt = System.currentTimeMillis())
        }
        savePlaylists(list)
    }

    // ---- per-book playback speed ----
    private fun speedsObj(): JSONObject = runCatching {
        JSONObject(sp.getString("speeds_v1", "{}") ?: "{}")
    }.getOrDefault(JSONObject())

    fun speedFor(bookKey: String): Float? {
        val o = speedsObj()
        return if (o.has(bookKey)) o.optDouble(bookKey, 1.0).toFloat() else null
    }

    fun setSpeedFor(bookKey: String, speed: Float) {
        if (bookKey.isBlank()) return
        val o = speedsObj().put(bookKey, speed.toDouble())
        sp.edit().putString("speeds_v1", o.toString()).apply()
    }

    // ---- pro audio effects ----
    var skipSilence: Boolean
        get() = sp.getBoolean("skip_silence", false)
        set(v) = sp.edit().putBoolean("skip_silence", v).apply()

    var loudnessBoost: Boolean
        get() = sp.getBoolean("loudness_boost", false)
        set(v) = sp.edit().putBoolean("loudness_boost", v).apply()

    var eqEnabled: Boolean
        get() = sp.getBoolean("eq_enabled", false)
        set(v) = sp.edit().putBoolean("eq_enabled", v).apply()

    var eqPreset: Int
        get() = sp.getInt("eq_preset", 0)
        set(v) = sp.edit().putInt("eq_preset", v).apply()

    var eqBands: List<Int>
        get() = runCatching {
            val a = JSONArray(sp.getString("eq_bands", "[0,0,0,0,0]") ?: "[0,0,0,0,0]")
            (0 until 5).map { i -> a.optInt(i, 0) }
        }.getOrDefault(listOf(0, 0, 0, 0, 0))
        set(v) = sp.edit().putString("eq_bands", JSONArray(v.take(5)).toString()).apply()

    // ---- listening stats & daily goal ----
    var dailyGoalMin: Int
        get() = sp.getInt("daily_goal_min", 20).coerceIn(5, 240)
        set(v) = sp.edit().putInt("daily_goal_min", v.coerceIn(5, 240)).apply()

    private fun dateKey(offsetDays: Int = 0): String {
        val cal = Calendar.getInstance()
        if (offsetDays != 0) cal.add(Calendar.DAY_OF_YEAR, offsetDays)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(cal.timeInMillis))
    }

    fun dailyStatsMap(): Map<String, Int> = runCatching {
        val o = JSONObject(sp.getString("stats_daily_v1", "{}") ?: "{}")
        val m = LinkedHashMap<String, Int>()
        for (k in o.keys()) m[k] = o.optInt(k, 0)
        m
    }.getOrDefault(emptyMap())

    fun addListeningSeconds(secs: Int) {
        if (secs <= 0) return
        val o = runCatching { JSONObject(sp.getString("stats_daily_v1", "{}") ?: "{}") }.getOrDefault(JSONObject())
        val today = dateKey(0)
        o.put(today, o.optInt(today, 0) + secs)
        sp.edit().putString("stats_daily_v1", o.toString()).apply()
    }

    fun todaySeconds(): Int = dailyStatsMap()[dateKey(0)] ?: 0

    fun last7Days(): List<Pair<String, Int>> {
        val map = dailyStatsMap()
        return (-6..0).map { off ->
            val k = dateKey(off)
            k.substring(5) to (map[k] ?: 0)
        }
    }

    fun totalListeningSeconds(): Long = dailyStatsMap().values.sumOf { it.toLong() }

    fun currentStreak(): Int {
        val map = dailyStatsMap()
        val goalSecs = dailyGoalMin * 60
        var streak = 0
        var offset = 0
        if ((map[dateKey(0)] ?: 0) < goalSecs) offset = -1
        while (offset > -365) {
            if ((map[dateKey(offset)] ?: 0) >= goalSecs) {
                streak++
                offset--
            } else {
                break
            }
        }
        return streak
    }

    // ---- full state export / merge import (used by JSON backup) ----
    fun exportStateObject(): JSONObject {
        val progressMap = JSONObject()
        for ((k, v) in sp.all) {
            if (k.startsWith("progress_") && v is String) {
                runCatching { progressMap.put(k.removePrefix("progress_"), JSONObject(v)) }
            }
        }
        return JSONObject()
            .put("version", 2)
            .put("updatedAt", System.currentTimeMillis())
            .put("saved", JSONArray(sp.getString("saved_books", "[]") ?: "[]"))
            .put("history", JSONArray(sp.getString("history_v1", "[]") ?: "[]"))
            .put("progressMap", progressMap)
            .put("lastBook", sp.getString("last_book", null))
            .put("completed", loadCompletedObj())
            .put("bookmarks", JSONArray(sp.getString("bookmarks_v1", "[]") ?: "[]"))
            .put("playlists", JSONArray(sp.getString("playlists_v1", "[]") ?: "[]"))
            .put("speeds", speedsObj())
            .put("stats", JSONObject(sp.getString("stats_daily_v1", "{}") ?: "{}"))
            .put("dailyGoalMin", dailyGoalMin)
            .put("skipSilence", skipSilence)
            .put("loudnessBoost", loudnessBoost)
            .put("eqEnabled", eqEnabled)
            .put("eqPreset", eqPreset)
            .put("eqBands", JSONArray(eqBands))
    }

    fun exportBackupJson(): String = exportStateObject().toString(2)

    fun importStateObject(root: JSONObject, merge: Boolean = true): Boolean = runCatching {
        // 1. Saved books
        val remoteSaved = parseSavedArray(root.optJSONArray("saved") ?: JSONArray())
        val mergedSaved = if (merge) {
            val map = LinkedHashMap<String, BookSummary>()
            saved().forEach { map[it.key] = it }
            remoteSaved.forEach { map.putIfAbsent(it.key, it) }
            map.values.toList()
        } else remoteSaved
        saveSavedList(mergedSaved)

        // 2. Progress map (newest updatedAt wins per bookKey)
        val remoteProg = root.optJSONObject("progressMap") ?: JSONObject()
        val editor = sp.edit()
        for (bk in remoteProg.keys()) {
            val rpObj = remoteProg.optJSONObject(bk) ?: continue
            val rp = readProgress(rpObj.toString()) ?: continue
            val lp = progressFor(bk)
            if (!merge || lp == null || rp.updatedAt > lp.updatedAt) {
                editor.putString("progress_" + bk, rpObj.toString())
            }
        }
        val remoteLast = root.strOrNull("lastBook")
        if (remoteLast != null && (!merge || sp.getString("last_book", null) == null)) {
            editor.putString("last_book", remoteLast)
        }

        // 3. Completed chapters (union)
        val remoteComp = root.optJSONObject("completed") ?: JSONObject()
        val mergedComp = if (merge) loadCompletedObj() else JSONObject()
        for (bk in remoteComp.keys()) {
            val rArr = remoteComp.optJSONArray(bk) ?: continue
            val set = LinkedHashSet<Int>()
            mergedComp.optJSONArray(bk)?.let { lArr -> for (i in 0 until lArr.length()) set.add(lArr.optInt(i)) }
            for (i in 0 until rArr.length()) { val n = rArr.optInt(i); if (n > 0) set.add(n) }
            if (set.isNotEmpty()) mergedComp.put(bk, JSONArray(set.sorted()))
        }
        editor.putString("completed_v1", mergedComp.toString())

        // 4. Bookmarks (merge by id)
        val remoteBmArr = root.optJSONArray("bookmarks") ?: JSONArray()
        val remoteBms = (0 until remoteBmArr.length()).mapNotNull { i ->
            val o = remoteBmArr.optJSONObject(i) ?: return@mapNotNull null
            Bookmark(
                o.getString("id"), o.getString("bookKey"), o.optString("bookTitle"),
                o.optInt("chapterIndex", 0), o.strOrNull("chapterTitle"),
                o.optLong("positionMs", 0L), o.optString("note"), o.optLong("createdAt", 0L),
            )
        }
        val mergedBms = if (merge) {
            val map = LinkedHashMap<String, Bookmark>()
            allBookmarks().forEach { map[it.id] = it }
            remoteBms.forEach { map.putIfAbsent(it.id, it) }
            map.values.sortedByDescending { it.createdAt }
        } else remoteBms
        editor.apply()
        saveBookmarks(mergedBms)

        // 5. Playlists (merge by id)
        val remotePlArr = root.optJSONArray("playlists") ?: JSONArray()
        val remotePls = (0 until remotePlArr.length()).mapNotNull { i ->
            val o = remotePlArr.optJSONObject(i) ?: return@mapNotNull null
            Playlist(o.getString("id"), o.getString("name"), parseSavedArray(o.optJSONArray("books") ?: JSONArray()), o.optLong("updatedAt", 0L))
        }
        val mergedPls = if (merge) {
            val map = LinkedHashMap<String, Playlist>()
            playlists().forEach { map[it.id] = it }
            remotePls.forEach { rpl ->
                val cur = map[rpl.id]
                if (cur == null || rpl.updatedAt > cur.updatedAt) map[rpl.id] = rpl
            }
            map.values.sortedByDescending { it.updatedAt }
        } else remotePls
        savePlaylists(mergedPls)

        // 6. History (newest per bookKey, sorted desc)
        val rHistArr = root.optJSONArray("history") ?: JSONArray()
        val rHist = (0 until rHistArr.length()).mapNotNull { i ->
            val o = rHistArr.optJSONObject(i) ?: return@mapNotNull null
            HistoryEntry(
                o.getString("bookKey"), o.optInt("gradIndex", -1), o.getString("title"),
                o.optString("author").ifBlank { null }, o.optString("cover").ifBlank { null },
                o.getString("src"), o.getString("srcId"), o.getInt("chapterIndex"), o.getInt("chapterCount"),
                o.getLong("positionMs"), if (o.isNull("chapterSecs")) null else o.getLong("chapterSecs"), o.getLong("updatedAt"),
            )
        }
        val mergedHist = if (merge) {
            val map = LinkedHashMap<String, HistoryEntry>()
            (history() + rHist).forEach { h ->
                val prev = map[h.bookKey]
                if (prev == null || h.updatedAt > prev.updatedAt) map[h.bookKey] = h
            }
            map.values.sortedByDescending { it.updatedAt }.take(100)
        } else rHist
        saveHistoryList(mergedHist)

        // 7. Daily stats (max per date)
        val rStats = root.optJSONObject("stats") ?: JSONObject()
        val mergedStats = if (merge) JSONObject(sp.getString("stats_daily_v1", "{}") ?: "{}") else JSONObject()
        for (d in rStats.keys()) {
            mergedStats.put(d, maxOf(mergedStats.optInt(d, 0), rStats.optInt(d, 0)))
        }
        sp.edit().putString("stats_daily_v1", mergedStats.toString()).apply()

        // 8. Speeds & settings
        val rSpeeds = root.optJSONObject("speeds") ?: JSONObject()
        val mergedSpeeds = if (merge) speedsObj() else JSONObject()
        for (bk in rSpeeds.keys()) mergedSpeeds.put(bk, rSpeeds.optDouble(bk, 1.0))
        sp.edit().putString("speeds_v1", mergedSpeeds.toString()).apply()

        if (root.has("dailyGoalMin")) dailyGoalMin = root.optInt("dailyGoalMin", 20)
        if (root.has("skipSilence")) skipSilence = root.optBoolean("skipSilence", false)
        if (root.has("loudnessBoost")) loudnessBoost = root.optBoolean("loudnessBoost", false)
        if (root.has("eqEnabled")) eqEnabled = root.optBoolean("eqEnabled", false)
        if (root.has("eqPreset")) eqPreset = root.optInt("eqPreset", 0)
        root.optJSONArray("eqBands")?.let { arr ->
            if (arr.length() >= 5) eqBands = (0 until 5).map { arr.optInt(it, 0) }
        }
        true
    }.getOrDefault(false)

    fun importBackupJson(jsonStr: String, merge: Boolean = true): Boolean = runCatching {
        importStateObject(JSONObject(jsonStr), merge)
    }.getOrDefault(false)
}
