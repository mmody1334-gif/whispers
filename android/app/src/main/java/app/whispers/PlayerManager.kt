package app.whispers

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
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
    val sleepEndOfChapter: Boolean = false,
    val skipSilence: Boolean = false,
    val loudnessBoost: Boolean = false,
    val eqEnabled: Boolean = false,
    val eqPreset: Int = 0,
    val eqBands: List<Int> = listOf(0, 0, 0, 0, 0),
    val error: String? = null,
)

object PlayerManager {
    private var controller: MediaController? = null
    private var prefs: Prefs? = null
    private var appContext: Context? = null
    private val scope = CoroutineScope(Dispatchers.Main)

    private val _ui = MutableStateFlow(PlayerUi())
    val ui: StateFlow<PlayerUi> = _ui

    val expanded = mutableStateOf(false)

    private var ticker: Job? = null
    private var sleepJob: Job? = null
    private var lastSave = 0L
    private var lastHistoryKey: String? = null
    private var lastChapterKey: String? = null
    private var lastChapterN: Int = 0
    private var halfSecCounter = 0

    fun init(context: Context) {
        if (controller != null) return
        val app = context.applicationContext
        appContext = app
        val p = Prefs(app)
        prefs = p
        _ui.value = _ui.value.copy(
            skipSilence = p.skipSilence,
            loudnessBoost = p.loudnessBoost,
            eqEnabled = p.eqEnabled,
            eqPreset = p.eqPreset,
            eqBands = p.eqBands,
        )

        val token = SessionToken(app, ComponentName(app, PlayerService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        future.addListener({
            runCatching {
                controller = future.get().also { c ->
                    c.addListener(object : Player.Listener {
                        override fun onEvents(player: Player, events: Player.Events) = refresh()

                        override fun onIsPlayingChanged(isPlaying: Boolean) {
                            if (isPlaying) {
                                _ui.value = _ui.value.copy(error = null)
                                startTicker()
                            } else {
                                ticker?.cancel()
                                flushListeningStats()
                                saveProgressNow(recordHistory = false)
                            }
                            refresh()
                            appContext?.let { WhispersWidgetProvider.updateAll(it) }
                        }

                        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                            // Auto-mark previous chapter done if natural transition
                            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                                val prevKey = lastChapterKey
                                val prevN = lastChapterN
                                if (prevKey != null && prevN > 0) {
                                    prefs?.setChapterDone(prevKey, prevN, true)
                                }
                            }
                            // Sleep at end of chapter
                            if (_ui.value.sleepEndOfChapter && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                                controller?.pause()
                                PlayerService.setVolume(1f)
                                _ui.value = _ui.value.copy(sleepEndOfChapter = false)
                            }
                            refresh()
                            saveProgressNow(recordHistory = true)
                            appContext?.let { WhispersWidgetProvider.updateAll(it) }
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            ticker?.cancel()
                            flushListeningStats()
                            _ui.value = _ui.value.copy(
                                isPlaying = false,
                                error = error.localizedMessage ?: "Playback error",
                            )
                        }
                    })
                    if (c.isPlaying) startTicker()
                    refresh()
                }
            }
        }, ContextCompat.getMainExecutor(app))
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (controller?.isPlaying == true) {
                halfSecCounter++
                if (halfSecCounter >= 20) {
                    halfSecCounter = 0
                    prefs?.addListeningSeconds(10)
                }
                refresh()
                val u = _ui.value
                // Auto-mark chapter done at >= 90%
                if (u.durationMs > 10_000L && u.positionMs >= (u.durationMs * 9L) / 10L) {
                    val bk = u.bookKey
                    val cn = currentChapterNumber()
                    if (bk != null && cn > 0 && prefs?.isChapterDone(bk, cn) == false) {
                        prefs?.setChapterDone(bk, cn, true)
                    }
                }
                // Fade volume smoothly in final 10s when sleeping at end of chapter
                if (u.sleepEndOfChapter && u.durationMs > 12_000L) {
                    val rem = u.durationMs - u.positionMs
                    if (rem in 1L..10_000L) {
                        PlayerService.setVolume((rem / 10_000f).coerceIn(0.08f, 1f))
                    }
                }
                delay(500)
            }
        }
    }

    private fun flushListeningStats() {
        val secs = halfSecCounter / 2
        halfSecCounter = 0
        if (secs > 0) {
            prefs?.addListeningSeconds(secs)
        }
    }

    private fun currentChapterNumber(): Int {
        val c = controller ?: return 0
        val extrasN = c.currentMediaItem?.mediaMetadata?.extras?.getInt("chapterN", 0) ?: 0
        return if (extrasN > 0) extrasN else (c.currentMediaItemIndex + 1)
    }

    private fun refresh() {
        val c = controller ?: return
        val md = c.mediaMetadata
        val rawCover = md.artworkUri?.toString()
        val cover = rawCover?.let { raw ->
            if (raw.contains("?u=")) {
                raw.substringAfter("?u=").let { enc ->
                    runCatching { java.net.URLDecoder.decode(enc, "UTF-8") }.getOrDefault(raw)
                }
            } else {
                raw
            }
        }
        val queue = if (_ui.value.queue.size == c.mediaItemCount && _ui.value.queue.isNotEmpty()) {
            _ui.value.queue
        } else {
            (0 until c.mediaItemCount).map { i -> c.getMediaItemAt(i).mediaMetadata.title?.toString() ?: "" }
        }
        val bookKey = md.extras?.getString("bookKey")
        lastChapterKey = bookKey
        lastChapterN = currentChapterNumber()

        _ui.value = _ui.value.copy(
            connected = true,
            isPlaying = c.isPlaying,
            bookKey = bookKey,
            gradIndex = md.extras?.getInt("gradIndex", -1) ?: -1,
            bookTitle = md.albumTitle?.toString() ?: md.title?.toString(),
            author = md.artist?.toString(),
            cover = cover,
            chapterIndex = c.currentMediaItemIndex,
            chapterCount = c.mediaItemCount,
            chapterTitle = md.title?.toString(),
            queue = queue,
            positionMs = c.currentPosition,
            durationMs = c.duration.takeIf { it > 0 } ?: 0,
            speed = c.playbackParameters.speed,
        )
        maybeSaveProgress()
    }

    private fun maybeSaveProgress() {
        val now = System.currentTimeMillis()
        if (now - lastSave < 5000) return
        saveProgressNow(recordHistory = false)
    }

    private fun saveProgressNow(recordHistory: Boolean) {
        val u = _ui.value
        val key = u.bookKey ?: return
        val now = System.currentTimeMillis()
        lastSave = now
        val src = key.substringBefore(":")
        val id = key.substringAfter(":", "")
        val progress = Prefs.Progress(
            bookKey = key, gradIndex = u.gradIndex, title = u.bookTitle ?: "", author = u.author, cover = u.cover,
            src = src, srcId = id,
            chapterIndex = u.chapterIndex, chapterCount = u.chapterCount,
            positionMs = u.positionMs, chapterSecs = u.durationMs / 1000,
            updatedAt = now,
        )
        prefs?.saveProgress(progress)
        val histKey = "$key#${u.chapterIndex}"
        if (recordHistory || lastHistoryKey != histKey) {
            lastHistoryKey = histKey
            prefs?.recordHistory(progress)
        }
    }

    /** Start (or resume) a book. `startIndex`/`startMs` resume from a saved point. */
    fun playBook(details: BookDetails, startIndex: Int = 0, startMs: Long = 0, gradIndex: Int = -1) {
        val c = controller ?: return
        val direct = details.source.src == "lnk"
        val artwork = (if (direct) details.cover else Api.imgUrl(details.cover))?.let { android.net.Uri.parse(it) }
        val labels = mutableListOf<String>()
        val items = details.chapters.mapIndexed { idx, ch ->
            val lang = prefs?.effectiveLang() ?: "en"
            val chN = ch.n ?: (idx + 1)
            val label = ch.title ?: L.get("part_fmt", lang).format(chN)
            labels.add(label)
            val mdb = MediaMetadata.Builder()
                .setTitle(label)
                .setAlbumTitle(details.title)
                .setArtist(details.author ?: "")
                .setExtras(Bundle().apply {
                    putString("bookKey", details.source.key)
                    putInt("gradIndex", gradIndex)
                    putInt("chapterN", chN)
                })
            if (artwork != null) mdb.setArtworkUri(artwork)
            val local = Downloads.localFile(details.source.key, chN)
            val uri = local?.let { android.net.Uri.fromFile(it) } ?: android.net.Uri.parse(if (direct) ch.url else Api.streamUrl(ch.url))
            MediaItem.Builder()
                .setMediaId(details.source.key + "#" + chN)
                .setUri(uri)
                .setMediaMetadata(mdb.build())
                .build()
        }
        val start = if (startMs > 8000) startMs - 5000 else startMs
        lastHistoryKey = null
        _ui.value = _ui.value.copy(queue = labels, error = null)
        PlayerService.setVolume(1f)
        val savedSpeed = prefs?.speedFor(details.source.key) ?: 1f
        c.setPlaybackSpeed(savedSpeed)
        c.setMediaItems(items, startIndex.coerceIn(0, items.lastIndex.coerceAtLeast(0)), start.coerceAtLeast(0))
        c.prepare()
        c.play()
        appContext?.let { PlayerService.applyAudioEffects(it) }
        expanded.value = true
    }

    fun toggle() = controller?.let {
        if (it.isPlaying) {
            it.pause()
        } else {
            _ui.value = _ui.value.copy(error = null)
            PlayerService.setVolume(1f)
            if (it.playbackState == Player.STATE_IDLE) it.prepare()
            it.play()
        }
    }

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

    fun setSpeed(s: Float) {
        controller?.setPlaybackSpeed(s)
        _ui.value.bookKey?.let { bk ->
            prefs?.setSpeedFor(bk, s)
        }
    }

    fun setSleepTimer(minutes: Int?) {
        sleepJob?.cancel()
        PlayerService.setVolume(1f)
        if (minutes == null) {
            _ui.value = _ui.value.copy(sleepAtMs = null, sleepEndOfChapter = false)
            return
        }
        val totalMs = minutes * 60_000L
        val at = System.currentTimeMillis() + totalMs
        _ui.value = _ui.value.copy(sleepAtMs = at, sleepEndOfChapter = false)
        sleepJob = scope.launch {
            val fadeMs = 10_000L
            if (totalMs > fadeMs) delay(totalMs - fadeMs)
            val steps = 10
            for (step in steps downTo 1) {
                PlayerService.setVolume((step / steps.toFloat()).coerceAtLeast(0.05f))
                delay(1000L)
            }
            controller?.pause()
            PlayerService.setVolume(1f)
            _ui.value = _ui.value.copy(sleepAtMs = null)
        }
    }

    fun setSleepEndOfChapter() {
        sleepJob?.cancel()
        PlayerService.setVolume(1f)
        val next = !_ui.value.sleepEndOfChapter
        _ui.value = _ui.value.copy(sleepAtMs = null, sleepEndOfChapter = next)
    }

    fun setSkipSilence(context: Context, on: Boolean) {
        prefs?.skipSilence = on
        _ui.value = _ui.value.copy(skipSilence = on)
        PlayerService.applyAudioEffects(context)
    }

    fun setLoudnessBoost(context: Context, on: Boolean) {
        prefs?.loudnessBoost = on
        _ui.value = _ui.value.copy(loudnessBoost = on)
        PlayerService.applyAudioEffects(context)
    }

    fun setEqEnabled(context: Context, on: Boolean) {
        prefs?.eqEnabled = on
        _ui.value = _ui.value.copy(eqEnabled = on)
        PlayerService.applyAudioEffects(context)
    }

    fun setEqPreset(context: Context, preset: Int) {
        prefs?.eqPreset = preset
        _ui.value = _ui.value.copy(eqPreset = preset, eqEnabled = true)
        prefs?.eqEnabled = true
        PlayerService.applyAudioEffects(context)
    }

    fun setEqBand(context: Context, bandIndex: Int, levelMb: Int) {
        val cur = _ui.value.eqBands.toMutableList()
        while (cur.size < 5) cur.add(0)
        if (bandIndex in 0..4) cur[bandIndex] = levelMb
        prefs?.eqBands = cur
        prefs?.eqPreset = 5
        prefs?.eqEnabled = true
        _ui.value = _ui.value.copy(eqBands = cur, eqPreset = 5, eqEnabled = true)
        PlayerService.applyAudioEffects(context)
    }

    fun chapterProgressKey(): String? = _ui.value.bookKey
}
