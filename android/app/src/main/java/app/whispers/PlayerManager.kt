package app.whispers

import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** UI-facing snapshot of the player. */
data class PlayerUi(
    val connected: Boolean = false,
    val isPlaying: Boolean = false,
    val bookKey: String? = null,
    val gradIndex: Int = -1,
    val bookTitle: String? = null,
    val author: String? = null,
    val cover: String? = null,
    val chapterIndex: Int = 0,
    val chapterCount: Int = 0,
    val chapterTitle: String? = null,
    val queue: List<String> = emptyList(),
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val speed: Float = 1f,
    val sleepAtMs: Long? = null,
)

object PlayerManager {
    private var controller: MediaController? = null
    private var prefs: Prefs? = null
    private val scope = CoroutineScope(Dispatchers.Main)

    private val _ui = MutableStateFlow(PlayerUi())
    val ui: StateFlow<PlayerUi> = _ui

    val expanded = mutableStateOf(false)

    private var ticker: Job? = null
    private var sleepJob: Job? = null
    private var lastSave = 0L

    fun init(context: Context) {
        if (controller != null) return
        prefs = Prefs(context.applicationContext)
        val token = SessionToken(context.applicationContext, ComponentName(context.applicationContext, PlayerService::class.java))
        val future = MediaController.Builder(context.applicationContext, token).buildAsync()
        future.addListener({
            runCatching {
                controller = future.get().also { c ->
                    c.addListener(object : Player.Listener {
                        override fun onEvents(player: Player, events: Player.Events) = refresh()
                    })
                    startTicker()
                    refresh()
                }
            }
        }, ContextCompat.getMainExecutor(context.applicationContext))
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (true) {
                refresh()
                delay(500)
            }
        }
    }

    private fun refresh() {
        val c = controller ?: return
        val md = c.mediaMetadata
        _ui.value = _ui.value.copy(
            connected = true,
            isPlaying = c.isPlaying,
            bookKey = md.extras?.getString("bookKey"),
            gradIndex = md.extras?.getInt("gradIndex", -1) ?: -1,
            bookTitle = md.albumTitle?.toString() ?: md.title?.toString(),
            author = md.artist?.toString(),
            cover = md.artworkUri?.toString()?.let { raw -> raw.substringAfter("?u=").let { enc -> try { java.net.URLDecoder.decode(enc, "UTF-8") } catch (e: Exception) { raw } } },
            chapterIndex = c.currentMediaItemIndex,
            chapterCount = c.mediaItemCount,
            chapterTitle = md.title?.toString(),
            positionMs = c.currentPosition,
            durationMs = c.duration.takeIf { it > 0 } ?: 0,
            speed = c.playbackParameters.speed,
        )
        maybeSaveProgress()
    }

    private fun maybeSaveProgress() {
        val c = controller ?: return
        val u = _ui.value
        val key = u.bookKey ?: return
        val now = System.currentTimeMillis()
        if (now - lastSave < 5000) return
        lastSave = now
        val src = u.bookKey.substringBefore(":")
        val id = u.bookKey.substringAfter(":", "")
        val progress = Prefs.Progress(
            bookKey = key, gradIndex = u.gradIndex, title = u.bookTitle ?: "", author = u.author, cover = u.cover,
            src = src, srcId = id,
            chapterIndex = u.chapterIndex, chapterCount = u.chapterCount,
            positionMs = u.positionMs, chapterSecs = u.durationMs / 1000,
            updatedAt = now,
        )
        prefs?.saveProgress(progress)
        prefs?.recordHistory(progress)
    }

    /** Start (or resume) a book. `startIndex`/`startMs` resume from a saved point. */
    fun playBook(details: BookDetails, startIndex: Int = 0, startMs: Long = 0, gradIndex: Int = -1) {
        val c = controller ?: return
        val direct = details.source.src == "lnk"
        val artwork = (if (direct) details.cover else Api.imgUrl(details.cover))?.let { android.net.Uri.parse(it) }
        val labels = mutableListOf<String>()
        val items = details.chapters.mapIndexed { idx, ch ->
            val lang = prefs?.effectiveLang() ?: "en"
            val label = ch.title ?: L.get("part_fmt", lang).format(ch.n ?: (idx + 1))
            labels.add(label)
            val mdb = MediaMetadata.Builder()
                .setTitle(label)
                .setAlbumTitle(details.title)
                .setArtist(details.author ?: "")
                .setExtras(android.os.Bundle().apply { putString("bookKey", details.source.key); putInt("gradIndex", gradIndex) })
            if (artwork != null) mdb.setArtworkUri(artwork)
            // play from disk when this part was downloaded, otherwise stream via the proxy
            val local = Downloads.localFile(details.source.key, ch.n ?: (idx + 1))
            val uri = local?.let { android.net.Uri.fromFile(it) } ?: android.net.Uri.parse(if (direct) ch.url else Api.streamUrl(ch.url))
            MediaItem.Builder()
                .setMediaId(details.source.key + "#" + (ch.n ?: idx))
                .setUri(uri)
                .setMediaMetadata(mdb.build())
                .build()
        }
        // auto-rewind a few seconds on resume so the sentence comes back (Voice-style)
        val start = if (startMs > 8000) startMs - 5000 else startMs
        _ui.value = _ui.value.copy(queue = labels)
        c.setMediaItems(items, startIndex.coerceIn(0, items.lastIndex.coerceAtLeast(0)), start.coerceAtLeast(0))
        c.prepare()
        c.play()
        expanded.value = true
    }

    fun toggle() = controller?.let { if (it.isPlaying) it.pause() else it.play() }
    fun next() = controller?.seekToNextMediaItem()
    fun prev() = controller?.seekToPreviousMediaItem()
    fun back15() = controller?.seekBack()
    fun fwd30() = controller?.seekForward()
    fun seekTo(index: Int, ms: Long = 0) = controller?.seekTo(index, ms)
    fun seekToChapter(index: Int) {
        controller?.seekTo(index, 0L)
        controller?.play()
    }
    fun seekMs(ms: Long) = controller?.seekTo(ms)
    fun setSpeed(s: Float) = controller?.setPlaybackSpeed(s)

    fun setSleepTimer(minutes: Int?) {
        sleepJob?.cancel()
        if (minutes == null) {
            _ui.value = _ui.value.copy(sleepAtMs = null)
            return
        }
        val at = System.currentTimeMillis() + minutes * 60_000L
        _ui.value = _ui.value.copy(sleepAtMs = at)
        sleepJob = scope.launch {
            delay(minutes * 60_000L)
            controller?.pause()
            _ui.value = _ui.value.copy(sleepAtMs = null)
        }
    }

    fun chapterProgressKey(): String? = _ui.value.bookKey
}
