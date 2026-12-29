package com.kaptur.kokpit

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import java.util.concurrent.Executors

/** Bridge from the Car App list to the single MediaLibraryService playback session. */
object KapturPlayer {
    private data class Request(val url: String, val title: String, val generation: Long)

    private val lock = Any()
    private val resolverExecutor = Executors.newSingleThreadExecutor()
    private var controller: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var pending: Request? = null
    private var generation = 0L

    private val controllerListener = object : MediaController.Listener {
        override fun onDisconnected(controller: MediaController) {
            synchronized(lock) {
                if (this@KapturPlayer.controller === controller) {
                    this@KapturPlayer.controller = null
                    controllerFuture = null
                }
            }
        }
    }

    /** Stop playback from the car screen or media controls. */
    fun stop() {
        synchronized(lock) {
            generation++
            pending = null
            runCatching { controller?.stop() }
        }
    }

    fun playUrl(context: Context, url: String, title: String) {
        val appContext = context.applicationContext
        val request: Request
        synchronized(lock) {
            generation++
            request = Request(url, title, generation)
            pending = request
        }
        // Radio Browser includes PLS and nested M3U entries; resolve those away from the car UI thread.
        resolverExecutor.execute {
            val resolved = KapturStreamResolver.resolve(request.url)
            val ready = request.copy(url = resolved)
            synchronized(lock) {
                if (pending?.generation != request.generation) return@execute
                pending = ready
                connectOrPlayLocked(appContext)
            }
        }
    }

    private fun connectOrPlayLocked(context: Context) {
        val request = pending ?: return
        val existing = controller
        if (existing != null) {
            pending = null
            playOnController(existing, request)
            return
        }
        if (controllerFuture != null) return

        val token = SessionToken(context, ComponentName(context, KapturMediaService::class.java))
        val future = MediaController.Builder(context, token)
            .setListener(controllerListener)
            .buildAsync()
        controllerFuture = future
        future.addListener({
            val connected = runCatching { future.get() }.getOrNull()
            synchronized(lock) {
                if (controllerFuture !== future) {
                    connected?.release()
                    return@addListener
                }
                controllerFuture = null
                if (connected == null) return@addListener
                controller = connected
                val latest = pending
                if (latest != null) {
                    pending = null
                    playOnController(connected, latest)
                }
            }
        }, MoreExecutors.directExecutor())
    }

    private fun playOnController(controller: MediaController, request: Request) {
        val item = MediaItem.Builder()
            .setMediaId(request.url)
            .setUri(request.url)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(request.title)
                    .setDisplayTitle(request.title)
                    .setArtist("KAPTUR Kokpit")
                    .build()
            )
            .build()
        runCatching {
            controller.setMediaItem(item)
            controller.prepare()
            controller.play()
        }
    }
}
