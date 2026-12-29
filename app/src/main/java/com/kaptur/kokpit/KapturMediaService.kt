package com.kaptur.kokpit

import android.app.PendingIntent
import android.content.Intent
import android.util.Base64
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.nio.charset.StandardCharsets
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** Android Auto media-library service with the same persistent MediaSession model as the working reference player. */
@OptIn(UnstableApi::class)
class KapturMediaService : MediaLibraryService() {
    private var librarySession: MediaLibrarySession? = null
    private val libraryExecutor: ExecutorService = Executors.newFixedThreadPool(2)

    companion object {
        const val ROOT_RADIO = "radio"
        const val ROOT_TV = "tv"
        const val ROOT_ALL = "root_all"
        private const val TV_GROUP_PREFIX = "tvgroup://"
    }

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this).build().apply {
            // Explicitly request media audio focus, matching a native car-media player.
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
        }
        val sessionActivity = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        librarySession = MediaLibrarySession.Builder(this, player, SessionCallback())
            .setSessionActivity(sessionActivity)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = librarySession

    override fun onDestroy() {
        librarySession?.run {
            player.release()
            release()
        }
        librarySession = null
        libraryExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun browsableItem(id: String, title: String, subtitle: String): MediaItem =
        MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setDisplayTitle(title)
                    .setSubtitle(subtitle)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .build()
            )
            .build()

    private fun playableItem(prefix: String, entry: KapturPlaylistEntry): MediaItem =
        MediaItem.Builder()
            .setMediaId("$prefix://${encode(entry.url)}")
            .setUri(entry.url)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(entry.title)
                    .setDisplayTitle(entry.title)
                    .setSubtitle(entry.group.ifBlank { if (prefix == "radio") "Türkiye · Canlı" else "Canlı yayın" })
                    .setArtist("KAPTUR Kokpit")
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .build()
            )
            .build()

    private fun groupItem(group: String, count: Int): MediaItem =
        browsableItem("$TV_GROUP_PREFIX${encode(group)}", group, "$count kanal")

    private fun encode(value: String): String =
        Base64.encodeToString(value.toByteArray(StandardCharsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    private fun decode(value: String): String? = runCatching {
        String(Base64.decode(value, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), StandardCharsets.UTF_8)
    }.getOrNull()

    private fun page(items: List<MediaItem>, page: Int, pageSize: Int): List<MediaItem> {
        if (pageSize <= 0) return emptyList()
        val start = (page.coerceAtLeast(0).toLong() * pageSize.toLong()).coerceAtMost(items.size.toLong()).toInt()
        return items.drop(start).take(pageSize)
    }

    private fun listResult(
        params: LibraryParams?,
        page: Int,
        pageSize: Int,
        items: () -> List<MediaItem>
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = Futures.submit(
        Callable {
            val rows = runCatching { page(items(), page, pageSize) }.getOrDefault(emptyList())
            LibraryResult.ofItemList(ImmutableList.copyOf(rows), params)
        },
        libraryExecutor
    )

    private inner class SessionCallback : MediaLibrarySession.Callback {
        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val root = browsableItem(ROOT_ALL, "KAPTUR Kokpit", "Radyo Browser Türkiye · TV Mola IPTV")
            return Futures.immediateFuture(LibraryResult.ofItem(root, params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = when {
            parentId == ROOT_RADIO -> listResult(params, page, pageSize) {
                KapturPlaylists.loadRadioBlocking(this@KapturMediaService).map { playableItem("radio", it) }
            }
            parentId == ROOT_TV -> listResult(params, page, pageSize) {
                val channels = KapturPlaylists.loadTvBlocking(this@KapturMediaService)
                channels.groupBy { it.group.ifBlank { "Diğer" } }
                    .toSortedMap(String.CASE_INSENSITIVE_ORDER)
                    .map { (group, groupChannels) -> groupItem(group, groupChannels.size) }
            }
            parentId.startsWith(TV_GROUP_PREFIX) -> listResult(params, page, pageSize) {
                val group = decode(parentId.removePrefix(TV_GROUP_PREFIX)) ?: return@listResult emptyList()
                KapturPlaylists.loadTvBlocking(this@KapturMediaService)
                    .filter { (it.group.ifBlank { "Diğer" }) == group }
                    .map { playableItem("tv", it) }
            }
            else -> Futures.immediateFuture(
                LibraryResult.ofItemList(
                    ImmutableList.of(
                        browsableItem(ROOT_RADIO, "Radyo", "Radio Browser Türkiye · İstasyonlar"),
                        browsableItem(ROOT_TV, "TV Kanalları", "Mola IPTV · Gruplara göre kanallar")
                    ),
                    params
                )
            )
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String
        ): ListenableFuture<LibraryResult<MediaItem>> = Futures.submit(
            Callable {
                val result = when {
                    mediaId == ROOT_RADIO -> browsableItem(ROOT_RADIO, "Radyo", "Radio Browser Türkiye · İstasyonlar")
                    mediaId == ROOT_TV -> browsableItem(ROOT_TV, "TV Kanalları", "Mola IPTV · Gruplara göre kanallar")
                    mediaId.startsWith(TV_GROUP_PREFIX) -> {
                        val group = decode(mediaId.removePrefix(TV_GROUP_PREFIX)).orEmpty()
                        val count = runCatching {
                            KapturPlaylists.loadTvBlocking(this@KapturMediaService).count { (it.group.ifBlank { "Diğer" }) == group }
                        }.getOrDefault(0)
                        groupItem(group, count)
                    }
                    mediaId.startsWith("radio://") -> {
                        val url = decode(mediaId.removePrefix("radio://"))
                        val entry = url?.let { target -> KapturPlaylists.loadRadioBlocking(this@KapturMediaService).firstOrNull { it.url == target } }
                        entry?.let { playableItem("radio", it) }
                    }
                    mediaId.startsWith("tv://") -> {
                        val url = decode(mediaId.removePrefix("tv://"))
                        val entry = url?.let { target -> KapturPlaylists.loadTvBlocking(this@KapturMediaService).firstOrNull { it.url == target } }
                        entry?.let { playableItem("tv", it) }
                    }
                    else -> null
                } ?: browsableItem(ROOT_ALL, "KAPTUR Kokpit", "Radyo Browser Türkiye · TV Mola IPTV")
                LibraryResult.ofItem(result, null)
            },
            libraryExecutor
        )

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> = Futures.submit(
            Callable {
                mediaItems.map { item ->
                    val id = item.mediaId
                    val prefix = when {
                        id.startsWith("radio://") -> "radio"
                        id.startsWith("tv://") -> "tv"
                        else -> null
                    }
                    val encodedUrl = prefix?.let { id.removePrefix("$it://") }
                    val sourceUrl = encodedUrl?.let(::decode)
                        ?: item.localConfiguration?.uri?.toString()
                    if (prefix == null || sourceUrl.isNullOrBlank()) {
                        item
                    } else {
                        val entries = if (prefix == "radio") KapturPlaylists.loadRadioBlocking(this@KapturMediaService)
                        else KapturPlaylists.loadTvBlocking(this@KapturMediaService)
                        val entry = entries.firstOrNull { it.url == sourceUrl }
                            ?: KapturPlaylistEntry(item.mediaMetadata.title?.toString().orEmpty().ifBlank { "Canlı yayın" }, sourceUrl)
                        val resolved = KapturStreamResolver.resolve(sourceUrl)
                        playableItem(prefix, entry.copy(url = resolved))
                    }
                }.toMutableList()
            },
            libraryExecutor
        )

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<Void>> = Futures.immediateFuture(LibraryResult.ofVoid(params))

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
            onGetChildren(session, browser, ROOT_RADIO, page, pageSize, params)
    }
}
