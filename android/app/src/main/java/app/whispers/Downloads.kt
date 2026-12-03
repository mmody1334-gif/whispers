package app.whispers

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Offline MP3 downloads, powered by the system DownloadManager: it survives process
 * death, retries on its own and shows progress in the system notification shade.
 * Files land in app-private storage (no permissions needed); the registry lives in
 * Prefs so the Downloads page survives restarts. Multi-part books download in one
 * tap (enqueueBook) - the book stays one playlist, parts play from disk when ready.
 */
object Downloads {
    data class Item(
        val bookKey: String, val chapterN: Int, val chapterTitle: String?,
        val title: String, val author: String?, val cover: String?, val gradIndex: Int,
        val src: String, val srcId: String, val url: String, val secs: Long?,
        val dmId: Long, val addedAt: Long,
    ) {
        val key get() = "$bookKey|$chapterN"
    }

    enum class State { NONE, ACTIVE, DONE }

    private lateinit var app: Context
    private var prefs: Prefs? = null
    private val items = LinkedHashMap<String, Item>()
    private val states = HashMap<String, State>()

    /** Bumped whenever a status changes, so Compose screens recompose. */
    val tick = MutableStateFlow(0)

    fun init(context: Context, prefs: Prefs) {
        app = context.applicationContext
        this.prefs = prefs
        load()
        refresh()
    }

    // ---------- persistence ----------
    private fun load() {
        items.clear()
        runCatching {
            val a = JSONArray(prefs?.downloadsJson ?: "[]")
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val it = Item(
                    o.getString("bookKey"), o.getInt("chapterN"), o.optString("chapterTitle").ifBlank { null },
                    o.getString("title"), o.optString("author").ifBlank { null }, o.optString("cover").ifBlank { null },
                    o.optInt("gradIndex", -1), o.getString("src"), o.getString("srcId"), o.getString("url"),
                    if (o.isNull("secs")) null else o.getLong("secs"), o.getLong("dmId"), o.getLong("addedAt"),
                )
                items[it.key] = it
            }
        }
    }

    private fun save() {
        val a = JSONArray()
        items.values.forEach {
            a.put(
                JSONObject()
                    .put("bookKey", it.bookKey).put("chapterN", it.chapterN).put("chapterTitle", it.chapterTitle)
                    .put("title", it.title).put("author", it.author).put("cover", it.cover)
                    .put("gradIndex", it.gradIndex).put("src", it.src).put("srcId", it.srcId).put("url", it.url)
                    .put("secs", it.secs).put("dmId", it.dmId).put("addedAt", it.addedAt)
            )
        }
        prefs?.downloadsJson = a.toString()
    }

    // ---------- files ----------
    private fun dirFor(bookKey: String): File =
        File(app.getExternalFilesDir(Environment.DIRECTORY_MUSIC), bookKey.replace(Regex("[^A-Za-z0-9_.-]"), "_"))

    private fun fileFor(it: Item): File = File(dirFor(it.bookKey), "part-${it.chapterN}.mp3")

    /** Local file for playback, only when fully downloaded. */
    fun localFile(bookKey: String, chapterN: Int): File? {
        val k = "$bookKey|$chapterN"
        if (states[k] != State.DONE) return null
        val f = items[k]?.let { fileFor(it) } ?: return null
        return if (f.exists() && f.length() > 0) f else null
    }

    // ---------- status ----------
    fun state(bookKey: String, chapterN: Int): State = states["$bookKey|$chapterN"] ?: State.NONE

    fun bookState(bookKey: String): State {
        val ks = items.keys.filter { it.startsWith("$bookKey|") }
        if (ks.isEmpty()) return State.NONE
        return if (ks.all { states[it] == State.DONE }) State.DONE else State.ACTIVE
    }

    fun hasActive(): Boolean = states.values.any { it == State.ACTIVE }

    /** Reconcile registry with the DownloadManager and the files on disk. */
    fun refresh() {
        if (!::app.isInitialized) return
        val dm = app.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        var changed = false
        val dead = mutableListOf<String>()
        for (item in items.values) {
            if (states[item.key] == State.DONE) {
                val f = fileFor(item)
                if (!f.exists() || f.length() == 0L) { dead.add(item.key) }
                continue
            }
            val q = dm.query(DownloadManager.Query().setFilterById(item.dmId))
            val st = if (q.moveToFirst()) q.getInt(q.getColumnIndex(DownloadManager.COLUMN_STATUS)) else DownloadManager.STATUS_FAILED
            q.close()
            when (st) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    val f = fileFor(item)
                    if (f.exists() && f.length() > 0) {
                        if (states[item.key] != State.DONE) { states[item.key] = State.DONE; changed = true }
                    } else if (states[item.key] != State.ACTIVE) { states[item.key] = State.ACTIVE; changed = true }
                }
                DownloadManager.STATUS_FAILED -> dead.add(item.key)
                else -> if (states[item.key] != State.ACTIVE) { states[item.key] = State.ACTIVE; changed = true }
            }
        }
        if (dead.isNotEmpty()) {
            dead.forEach { k -> items.remove(k)?.let { fileFor(it).delete() }; states.remove(k); changed = true }
            save()
        }
        if (changed) tick.value = tick.value + 1
    }

    // ---------- enqueue ----------
    private fun enqueue(item: Item) {
        val dm = app.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val f = fileFor(item)
        f.parentFile?.mkdirs()
        if (f.exists()) f.delete()
        // pasted-link books stream straight from their host; the proxy whitelist is for catalog sources
        val req = DownloadManager.Request(Uri.parse(if (item.src == "lnk") item.url else Api.streamUrl(item.url)))
            .setTitle(item.title)
            .setDescription(item.chapterTitle ?: ("Part " + item.chapterN))
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setDestinationUri(Uri.fromFile(f))
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(true)
        val id = dm.enqueue(req)
        val withId = item.copy(dmId = id, addedAt = System.currentTimeMillis())
        items[withId.key] = withId
        states[withId.key] = State.ACTIVE
        save()
        tick.value = tick.value + 1
    }

    /** Download every part of a book in one tap. */
    fun enqueueBook(source: AudioSource, title: String, author: String?, cover: String?, gradIndex: Int, chapters: List<Chapter>): Int {
        var n = 0
        chapters.forEachIndexed { i, ch ->
            val cn = ch.n ?: (i + 1)
            if (state(source.key, cn) == State.NONE) {
                enqueue(Item(source.key, cn, ch.title, title, author, cover, gradIndex, source.src, source.id, ch.url, ch.secs, 0, 0))
                n++
            }
        }
        return n
    }

    fun enqueueChapter(source: AudioSource, title: String, author: String?, cover: String?, gradIndex: Int, ch: Chapter, n: Int) {
        val cn = ch.n ?: n
        if (state(source.key, cn) == State.NONE) {
            enqueue(Item(source.key, cn, ch.title, title, author, cover, gradIndex, source.src, source.id, ch.url, ch.secs, 0, 0))
        }
    }

    // ---------- downloads page ----------
    data class Group(
        val bookKey: String, val title: String, val author: String?, val cover: String?,
        val gradIndex: Int, val src: String, val srcId: String, val items: List<Item>,
    )

    fun groups(): List<Group> = items.values.groupBy { it.bookKey }.map { (k, v) ->
        val f = v.first()
        Group(k, f.title, f.author, f.cover, f.gradIndex, f.src, f.srcId, v.sortedBy { it.chapterN })
    }.sortedByDescending { g -> g.items.maxOf { it.addedAt } }

    fun bookBytes(bookKey: String): Long =
        items.values.filter { it.bookKey == bookKey }.sumOf { fileFor(it).let { f -> if (f.exists()) f.length() else 0L } }

    fun doneCount(bookKey: String): Int =
        items.values.count { it.bookKey == bookKey && states[it.key] == State.DONE }

    fun removeBook(bookKey: String) {
        if (!::app.isInitialized) return
        val dm = app.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        items.values.filter { it.bookKey == bookKey }.forEach {
            runCatching { dm.remove(it.dmId) }
            fileFor(it).delete()
            items.remove(it.key)
            states.remove(it.key)
        }
        runCatching { dirFor(bookKey).deleteRecursively() }
        save()
        tick.value = tick.value + 1
    }
}
