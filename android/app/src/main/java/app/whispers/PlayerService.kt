package app.whispers

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class PlayerService : MediaLibraryService() {
    private var session: MediaLibrarySession? = null
    private var exoPlayer: ExoPlayer? = null
    private var equalizer: Equalizer? = null
    private var loudness: LoudnessEnhancer? = null
    private var attachedSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val resolvedItems = ConcurrentHashMap<String, MediaItem>()

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        val notifications = DefaultMediaNotificationProvider.Builder(this).build()
        notifications.setSmallIcon(R.drawable.ic_notification)
        setMediaNotificationProvider(notifications)

        val player = ExoPlayer.Builder(this)
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(15000)
            .setSeekForwardIncrementMs(30000)
            .build()
        player.repeatMode = Player.REPEAT_MODE_OFF
        exoPlayer = player

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                mainHandler.post { applyAudioSettings() }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                WhispersWidgetProvider.updateAll(this@PlayerService)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                WhispersWidgetProvider.updateAll(this@PlayerService)
            }
        })

        session = MediaLibrarySession.Builder(this, player, AutoLibraryCallback())
            .setSessionActivity(sessionActivityIntent())
            .build()

        applyAudioSettings()
    }

    private fun sessionActivityIntent(): PendingIntent {
        val i = Intent(this, MainActivity::class.java).apply {
            putExtra("open_player", true)
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun applyAudioSettings() {
        val player = exoPlayer ?: return
        val prefs = Prefs(this)
        runCatching { player.skipSilenceEnabled = prefs.skipSilence }

        val sid = player.audioSessionId
        if (sid == C.AUDIO_SESSION_ID_UNSET || sid == 0) return

        if (attachedSessionId != sid) {
            runCatching { equalizer?.release() }
            runCatching { loudness?.release() }
            equalizer = null
            loudness = null
            attachedSessionId = sid
        }

        runCatching {
            if (loudness == null) loudness = LoudnessEnhancer(sid)
            loudness?.setTargetGain(if (prefs.loudnessBoost) 650 else 0)
            loudness?.enabled = prefs.loudnessBoost
        }

        runCatching {
            if (equalizer == null) equalizer = Equalizer(0, sid)
            val eq = equalizer ?: return@runCatching
            eq.enabled = prefs.eqEnabled
            if (prefs.eqEnabled) {
                val bands = presetLevels(prefs.eqPreset, prefs.eqBands)
                val range = eq.bandLevelRange
                val minL = range[0].toInt()
                val maxL = range[1].toInt()
                val num = eq.numberOfBands.toInt()
                for (b in 0 until num) {
                    val v = bands.getOrElse(b) { 0 }.coerceIn(minL, maxL).toShort()
                    eq.setBandLevel(b.toShort(), v)
                }
            }
        }
    }

    fun setPlayerVolume(vol: Float) {
        mainHandler.post {
            exoPlayer?.volume = vol.coerceIn(0f, 1f)
        }
    }

    fun handleWidgetAction(action: String) {
        mainHandler.post {
            val p = exoPlayer ?: return@post
            when (action) {
                WhispersWidgetProvider.ACTION_PLAY_PAUSE -> if (p.isPlaying) p.pause() else { if (p.playbackState == Player.STATE_IDLE) p.prepare(); p.play() }
                WhispersWidgetProvider.ACTION_REWIND -> p.seekBack()
                WhispersWidgetProvider.ACTION_FORWARD -> p.seekForward()
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onDestroy() {
        activeInstance = null
        serviceScope.cancel()
        runCatching { equalizer?.release() }
        runCatching { loudness?.release() }
        equalizer = null
        loudness = null
        session?.run {
            player.release()
            release()
        }
        session = null
        exoPlayer = null
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    private inner class AutoLibraryCallback : MediaLibrarySession.Callback {
        private fun folderItem(id: String, title: String): MediaItem =
            MediaItem.Builder()
                .setMediaId(id)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(title)
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                        .build()
                )
                .build()

        private fun bookItem(src: String, srcId: String, title: String, author: String?, cover: String?): MediaItem =
            MediaItem.Builder()
                .setMediaId("book:$src:$srcId")
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(title)
                        .setArtist(author ?: "")
                        .setArtworkUri((cover?.let { Api.imgUrl(it) })?.let { Uri.parse(it) })
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_AUDIO_BOOK)
                        .build()
                )
                .build()

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            return Futures.immediateFuture(LibraryResult.ofItem(folderItem("root", "whispers"), params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val prefs = Prefs(this@PlayerService)
            val lang = prefs.effectiveLang()

            if (parentId == "root") {
                val roots = ImmutableList.of(
                    folderItem("continue", L.get("continue_listening", lang)),
                    folderItem("saved", L.get("tab_saved", lang)),
                    folderItem("downloads", L.get("tab_downloads", lang)),
                    folderItem("history", L.get("tab_history", lang)),
                )
                return Futures.immediateFuture(LibraryResult.ofItemList(roots, params))
            }

            if (parentId == "continue") {
                val p = prefs.lastProgress()
                val items = if (p != null) {
                    ImmutableList.of(bookItem(p.src, p.srcId, p.title, p.author, p.cover))
                } else ImmutableList.of()
                return Futures.immediateFuture(LibraryResult.ofItemList(items, params))
            }

            if (parentId == "saved") {
                val list = prefs.saved().mapNotNull { b ->
                    val s = b.sources.firstOrNull() ?: return@mapNotNull null
                    bookItem(s.src, s.id, b.title, b.author, b.cover)
                }
                return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(list), params))
            }

            if (parentId == "downloads") {
                val list = Downloads.groups().map { g -> bookItem(g.src, g.srcId, g.title, g.author, g.cover) }
                return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(list), params))
            }

            if (parentId == "history") {
                val list = prefs.history().take(20).map { h -> bookItem(h.src, h.srcId, h.title, h.author, h.cover) }
                return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(list), params))
            }

            if (parentId.startsWith("book:")) {
                val rest = parentId.removePrefix("book:")
                val src = rest.substringBefore(":")
                val srcId = rest.substringAfter(":", "")
                val future = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
                serviceScope.launch {
                    runCatching {
                        val d = Api.book(src, srcId)
                        val direct = src == "lnk"
                        val artwork = (if (direct) d.cover else Api.imgUrl(d.cover))?.let { Uri.parse(it) }
                        val chapters = d.chapters.mapIndexed { idx, ch ->
                            val chN = ch.n ?: (idx + 1)
                            val label = ch.title ?: L.get("part_fmt", lang).format(chN)
                            val local = Downloads.localFile("$src:$srcId", chN)
                            val uri = local?.let { Uri.fromFile(it) } ?: Uri.parse(if (direct) ch.url else Api.streamUrl(ch.url))
                            val mid = "play:$src:$srcId#$idx"
                            val mdb = MediaMetadata.Builder()
                                .setTitle(label)
                                .setAlbumTitle(d.title)
                                .setArtist(d.author ?: "")
                                .setIsBrowsable(false)
                                .setIsPlayable(true)
                                .setMediaType(MediaMetadata.MEDIA_TYPE_AUDIO_BOOK_CHAPTER)
                            if (artwork != null) mdb.setArtworkUri(artwork)
                            val mi = MediaItem.Builder()
                                .setMediaId(mid)
                                .setUri(uri)
                                .setMediaMetadata(mdb.build())
                                .build()
                            resolvedItems[mid] = mi
                            mi
                        }
                        ImmutableList.copyOf(chapters)
                    }.onSuccess { list ->
                        future.set(LibraryResult.ofItemList(list, params))
                    }.onFailure {
                        future.set(LibraryResult.ofItemList(ImmutableList.of(), params))
                    }
                }
                return future
            }

            return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.of(), params))
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            val out = mediaItems.map { item ->
                if (item.localConfiguration?.uri != null) item
                else resolvedItems[item.mediaId] ?: item
            }.toMutableList()
            return Futures.immediateFuture(out)
        }
    }

    companion object {
        @Volatile
        private var activeInstance: PlayerService? = null

        fun presetLevels(preset: Int, customBands: List<Int>): List<Int> = when (preset) {
            1 -> listOf(-200, 100, 350, 300, 100)  // Clear Voice
            2 -> listOf(-150, 150, 400, 250, -50)  // Podcast
            3 -> listOf(350, 200, 0, 50, 100)      // Bass
            4 -> listOf(-250, 0, 200, 100, -150)   // Night
            5 -> customBands
            else -> listOf(0, 0, 0, 0, 0)          // Normal
        }

        fun applyAudioEffects(context: Context) {
            activeInstance?.mainHandler?.post { activeInstance?.applyAudioSettings() }
        }

        fun setVolume(vol: Float) {
            activeInstance?.setPlayerVolume(vol)
        }

        fun isRunning(): Boolean = activeInstance != null

        fun handleWidgetAction(action: String) {
            activeInstance?.handleWidgetAction(action)
        }
    }
}
