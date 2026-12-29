package com.kaptur.kokpit

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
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

/**
 * Android Auto medya servisi (Media3).
 *
 * Bu servis sayesinde uygulama Android Auto'da "medya uygulaması" olarak görünür:
 * araç ekranında KAPTUR Kokpit simgesi çıkar, Radyo / TV listeleri ve
 * oynatma kontrolleri (oynat, duraklat, sonraki) çalışır.
 *
 * Not: Android Auto video oynatmaz; TV kanalları burada sesli akış olarak
 * listelenir. Video, telefon ekranındaki kokpit arayüzünden izlenir.
 */
@OptIn(UnstableApi::class)
class KapturMediaService : MediaLibraryService() {

    private var librarySession: MediaLibrarySession? = null

    companion object {
        const val ROOT_RADIO = "radio"
        const val ROOT_TV = "tv"
        const val ROOT_ALL = "root_all"
    }

    private val radioStations = listOf(
        Triple("TRT FM", "https://turkradio.net:4443/trt_fm", "89.5 MHz"),
        Triple("TRT Türkü", "https://turkradio.net:4443/trt_turku", "101.5 MHz"),
        Triple("A Haber Radyo", "https://radio1.ahaber.com.tr/haber", "95.0 MHz"),
        Triple("NTV Radyo", "https://ntvradyo.radyotvonline.com/ntvradyo", "102.0 MHz")
    )

    private val tvChannels = listOf(
        Triple("TRT 1", "https://tv-trt1.medya.trt.com.tr/hls/master.m3u8", "Ulusal"),
        Triple("TRT Haber", "https://tv-trthaber.medya.trt.com.tr/hls/master.m3u8", "Haber"),
        Triple("TRT Belgesel", "https://tv-belgesel.medya.trt.com.tr/hls/master.m3u8", "Belgesel"),
        Triple("TRT Spor", "https://tv-spor.medya.trt.com.tr/hls/master.m3u8", "Spor"),
        Triple("TRT Müzik", "https://tv-muzik.medya.trt.com.tr/hls/master.m3u8", "Müzik"),
        Triple("TRT Çocuk", "https://tv-cocuk.medya.trt.com.tr/hls/master.m3u8", "Çocuk")
    )

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this).build()
        val sessionActivity = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        librarySession = MediaLibrarySession.Builder(this, player, SessionCallback())
            .setSessionActivity(sessionActivity)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        librarySession

    override fun onDestroy() {
        librarySession?.run {
            player.release()
            release()
        }
        librarySession = null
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

    private fun playableItem(prefix: String, index: Int, name: String, url: String, sub: String): MediaItem =
        MediaItem.Builder()
            .setMediaId("$prefix://$index")
            .setUri(url)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(name)
                    .setDisplayTitle(name)
                    .setSubtitle(sub)
                    .setArtist("KAPTUR Kokpit")
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .build()
            )
            .build()

    private inner class SessionCallback : MediaLibrarySession.Callback {

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val root = browsableItem(ROOT_ALL, "KAPTUR Kokpit", "Radyo · TV · Medya")
            return Futures.immediateFuture(LibraryResult.ofItem(root, params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val children: List<MediaItem> = when (parentId) {
                ROOT_RADIO -> radioStations.mapIndexed { i, (name, url, freq) ->
                    playableItem("radio", i, name, url, freq)
                }
                ROOT_TV -> tvChannels.mapIndexed { i, (name, url, cat) ->
                    playableItem("tv", i, name, url, "$cat · Canlı")
                }
                else -> listOf(
                    browsableItem(ROOT_RADIO, "Radyo", "Canlı istasyonlar"),
                    browsableItem(ROOT_TV, "TV Kanalları", "Canlı yayınlar (ses)")
                )
            }
            return Futures.immediateFuture(
                LibraryResult.ofItemList(ImmutableList.copyOf(children), params)
            )
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String
        ): ListenableFuture<LibraryResult<MediaItem>> {
            var found: MediaItem? = null
            radioStations.forEachIndexed { i, (name, url, freq) ->
                if (mediaId == "radio://$i") found = playableItem("radio", i, name, url, freq)
            }
            tvChannels.forEachIndexed { i, (name, url, cat) ->
                if (mediaId == "tv://$i") found = playableItem("tv", i, name, url, "$cat · Canlı")
            }
            val resultItem = found ?: browsableItem(ROOT_ALL, "KAPTUR Kokpit", "Radyo · TV · Medya")
            return Futures.immediateFuture(LibraryResult.ofItem(resultItem, null))
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            val resolved = mediaItems.map { item ->
                val id = item.mediaId
                when {
                    id.startsWith("radio://") -> {
                        val idx = id.substringAfter("://").toIntOrNull()
                        val st = idx?.let { radioStations.getOrNull(it) }
                        if (st != null && idx != null) playableItem("radio", idx, st.first, st.second, st.third) else item
                    }
                    id.startsWith("tv://") -> {
                        val idx = id.substringAfter("://").toIntOrNull()
                        val ch = idx?.let { tvChannels.getOrNull(it) }
                        if (ch != null && idx != null) playableItem("tv", idx, ch.first, ch.second, "${ch.third} · Canlı") else item
                    }
                    else -> item
                }
            }.toMutableList()
            return Futures.immediateFuture(resolved)
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<Void>> =
            Futures.immediateFuture(LibraryResult.ofVoid(params))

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
