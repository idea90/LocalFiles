package io.github.idea90.localfiles.music

import android.content.ComponentName
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import io.github.idea90.localfiles.Media

/** The app's side of the music player: a connection to [PlaybackService] plus state for the screens. */
object MusicPlayer {
    var controller by mutableStateOf<MediaController?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var hasMedia by mutableStateOf(false)
        private set
    var title by mutableStateOf("")
        private set
    var artist by mutableStateOf("")
        private set
    var artwork by mutableStateOf<ImageBitmap?>(null)
        private set
    var index by mutableIntStateOf(0)
        private set
    var count by mutableIntStateOf(0)
        private set
    var shuffle by mutableStateOf(false)
        private set
    var repeat by mutableIntStateOf(Player.REPEAT_MODE_OFF)
        private set
    /** Bumped whenever the queue changes, so the queue list redraws. */
    var queueVersion by mutableIntStateOf(0)
        private set

    private var future: ListenableFuture<MediaController>? = null
    private var users = 0
    private val pending = ArrayList<(MediaController) -> Unit>()
    private var artworkKey: Int = 0

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            sync(player)
            if (events.contains(Player.EVENT_TIMELINE_CHANGED)) queueVersion++
        }
    }

    fun attach(ctx: Context) {
        users++
        connect(ctx.applicationContext)
    }

    fun detach() {
        users = (users - 1).coerceAtLeast(0)
        if (users == 0) release()
    }

    private fun connect(app: Context) {
        if (future != null) return
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val f = MediaController.Builder(app, token).buildAsync()
        future = f
        f.addListener({
            if (future !== f) return@addListener
            val c = try {
                f.get()
            } catch (e: Exception) {
                future = null
                pending.clear()
                return@addListener
            }
            controller = c
            c.addListener(listener)
            sync(c)
            queueVersion++
            val todo = ArrayList(pending)
            pending.clear()
            todo.forEach { it(c) }
            if (users == 0) release()
        }, ContextCompat.getMainExecutor(app))
    }

    private fun release() {
        val f = future ?: return
        future = null
        controller?.removeListener(listener)
        controller = null
        MediaController.releaseFuture(f)
    }

    private fun run(ctx: Context, block: (MediaController) -> Unit) {
        val c = controller
        if (c != null) {
            block(c)
        } else {
            pending += block
            connect(ctx.applicationContext)
        }
    }

    fun play(ctx: Context, items: List<Media>, start: Int) = run(ctx) { c ->
        val mediaItems = items.map { m ->
            MediaItem.Builder()
                .setMediaId(m.uri.toString())
                .setUri(m.uri)
                .setMediaMetadata(MediaMetadata.Builder().setTitle(m.name.substringBeforeLast('.')).build())
                .build()
        }
        c.setMediaItems(mediaItems, start.coerceIn(0, (mediaItems.size - 1).coerceAtLeast(0)), 0L)
        c.prepare()
        c.play()
    }

    fun togglePlay() {
        val c = controller ?: return
        if (c.isPlaying) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_ENDED) c.seekToDefaultPosition(0)
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    fun next() = controller?.seekToNext()
    fun previous() = controller?.seekToPrevious()
    fun seekTo(ms: Long) = controller?.seekTo(ms)
    fun playAt(i: Int) = controller?.run {
        seekToDefaultPosition(i)
        play()
    }

    fun toggleShuffle() = controller?.run { shuffleModeEnabled = !shuffleModeEnabled }

    fun cycleRepeat() = controller?.run {
        repeatMode = when (repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun stopAll() = controller?.run {
        stop()
        clearMediaItems()
    }

    fun titleAt(i: Int): String {
        val c = controller ?: return ""
        if (i !in 0 until c.mediaItemCount) return ""
        val item = c.getMediaItemAt(i)
        return item.mediaMetadata.title?.toString() ?: Uri.parse(item.mediaId).lastPathSegment ?: ""
    }

    private fun sync(p: Player) {
        isPlaying = p.isPlaying
        hasMedia = p.mediaItemCount > 0
        count = p.mediaItemCount
        index = p.currentMediaItemIndex
        shuffle = p.shuffleModeEnabled
        repeat = p.repeatMode
        val md = p.mediaMetadata
        title = md.title?.toString() ?: md.displayTitle?.toString() ?: ""
        artist = (md.artist ?: md.albumArtist ?: md.albumTitle)?.toString() ?: ""
        val art = md.artworkData
        val key = art?.contentHashCode() ?: 0
        if (key != artworkKey) {
            artworkKey = key
            artwork = art?.let { bytes ->
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                var sample = 1
                while (opts.outWidth / sample > 1024 || opts.outHeight / sample > 1024) sample *= 2
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                    ?.asImageBitmap()
            }
        }
    }
}
