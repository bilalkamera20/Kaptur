package com.kaptur.kokpit

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.regex.Pattern

/** A single playable entry parsed from an M3U playlist. */
data class KapturPlaylistEntry(
    val title: String,
    val url: String,
    val group: String = ""
)

/** Shared asynchronous loader for the user-selected Radio Browser and TV playlists. */
object KapturPlaylists {
    const val RADIO_URL = "https://all.api.radio-browser.info/m3u/stations/search?countrycode=TR&order=votes&reverse=true&hidebroken=true&limit=950"
    const val TV_URL = "https://raw.githubusercontent.com/vavvmola/tv/refs/heads/main/mola.m3u"

    private const val CACHE_TTL_MS = 6 * 60 * 60 * 1000L
    private const val MAX_PLAYLIST_BYTES = 8 * 1024 * 1024
    private val io = Executors.newCachedThreadPool()
    private val main = Handler(Looper.getMainLooper())
    private val radioLock = Any()
    private val tvLock = Any()
    @Volatile private var radioCache: List<KapturPlaylistEntry>? = null
    @Volatile private var tvCache: List<KapturPlaylistEntry>? = null

    fun loadRadio(context: Context, callback: (Result<List<KapturPlaylistEntry>>) -> Unit) =
        load(context.applicationContext, true, callback)

    fun loadTv(context: Context, callback: (Result<List<KapturPlaylistEntry>>) -> Unit) =
        load(context.applicationContext, false, callback)

    private fun load(
        context: Context,
        radio: Boolean,
        callback: (Result<List<KapturPlaylistEntry>>) -> Unit
    ) {
        io.execute {
            val result = runCatching { loadBlocking(context, radio) }
            main.post { callback(result) }
        }
    }

    /** Called only from a worker thread by MediaLibraryService callbacks. */
    fun loadRadioBlocking(context: Context): List<KapturPlaylistEntry> = loadBlocking(context.applicationContext, true)

    /** Called only from a worker thread by MediaLibraryService callbacks. */
    fun loadTvBlocking(context: Context): List<KapturPlaylistEntry> = loadBlocking(context.applicationContext, false)

    private fun loadBlocking(context: Context, radio: Boolean): List<KapturPlaylistEntry> {
        val lock = if (radio) radioLock else tvLock
        synchronized(lock) {
            val cached = if (radio) radioCache else tvCache
            if (cached != null) return cached

            val cacheFile = File(context.cacheDir, if (radio) "radio-browser-tr.m3u" else "mola-tv.m3u")
            val diskFresh = cacheFile.isFile && System.currentTimeMillis() - cacheFile.lastModified() < CACHE_TTL_MS
            if (diskFresh) {
                val parsed = parse(cacheFile.readText(Charsets.UTF_8))
                if (parsed.isNotEmpty()) {
                    setCache(radio, parsed)
                    return parsed
                }
            }

            try {
                val body = download(if (radio) RADIO_URL else TV_URL)
                val parsed = parse(body)
                if (parsed.isEmpty()) throw IOException("M3U list did not contain playable entries")
                val tmp = File(cacheFile.parentFile, cacheFile.name + ".tmp")
                tmp.writeText(body, Charsets.UTF_8)
                if (cacheFile.exists()) cacheFile.delete()
                if (!tmp.renameTo(cacheFile)) tmp.copyTo(cacheFile, overwrite = true)
                cacheFile.setLastModified(System.currentTimeMillis())
                setCache(radio, parsed)
                return parsed
            } catch (e: Exception) {
                // If the network is unavailable, preserve the last successfully cached playlist.
                if (cacheFile.isFile) {
                    val parsed = runCatching { parse(cacheFile.readText(Charsets.UTF_8)) }.getOrDefault(emptyList())
                    if (parsed.isNotEmpty()) {
                        setCache(radio, parsed)
                        return parsed
                    }
                }
                throw e
            }
        }
    }

    private fun setCache(radio: Boolean, entries: List<KapturPlaylistEntry>) {
        if (radio) radioCache = entries else tvCache = entries
    }

    private fun download(address: String): String {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "KAPTUR-Kokpit/3 Android")
            setRequestProperty("Accept", "application/x-mpegURL, application/vnd.apple.mpegurl, text/plain, */*")
        }
        try {
            connection.connect()
            if (connection.responseCode !in 200..299) throw IOException("Playlist HTTP ${connection.responseCode}")
            val output = StringBuilder()
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val buffer = CharArray(16 * 1024)
                var total = 0
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > MAX_PLAYLIST_BYTES) throw IOException("Playlist is larger than the allowed cache size")
                    output.append(buffer, 0, count)
                }
            }
            return output.toString().removePrefix("\uFEFF")
        } finally {
            connection.disconnect()
        }
    }

    fun parse(text: String): List<KapturPlaylistEntry> {
        val groupPattern = Pattern.compile("group-title=\"([^\"]*)\"", Pattern.CASE_INSENSITIVE)
        val entries = ArrayList<KapturPlaylistEntry>()
        val seenUrls = HashSet<String>()
        var pendingTitle: String? = null
        var pendingGroup = ""

        text.lineSequence().forEach { raw ->
            val line = raw.trim().removePrefix("\uFEFF")
            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                val comma = line.lastIndexOf(',')
                pendingTitle = if (comma >= 0) line.substring(comma + 1).trim().ifBlank { "İsimsiz kanal" } else "İsimsiz kanal"
                val matcher = groupPattern.matcher(line)
                pendingGroup = if (matcher.find()) matcher.group(1)?.trim().orEmpty() else ""
            } else if (line.startsWith("#EXTGRP:", ignoreCase = true)) {
                pendingGroup = line.substringAfter(':').trim()
            } else if (line.isNotBlank() && !line.startsWith('#') && pendingTitle != null) {
                val url = line.trim()
                if ((url.startsWith("http://", true) || url.startsWith("https://", true)) && seenUrls.add(url)) {
                    entries += KapturPlaylistEntry(pendingTitle!!.ifBlank { url }, url, pendingGroup)
                }
                pendingTitle = null
                pendingGroup = ""
            }
        }
        return entries
    }
}

/** Resolve a PLS or plain M3U station file to its actual first stream URL. */
object KapturStreamResolver {
    fun resolve(address: String): String {
        val path = runCatching { URL(address).path.lowercase() }.getOrDefault("")
        if (!(path.endsWith(".pls") || path.endsWith(".m3u"))) return address
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 12_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "KAPTUR-Kokpit/3 Android")
        }
        try {
            connection.connect()
            if (connection.responseCode !in 200..299) return address
            val contentType = connection.contentType.orEmpty().lowercase()
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText().take(128 * 1024) }
            val lines = body.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }
            val stream = if (contentType.contains("audio/")) {
                null
            } else {
                lines.firstOrNull { line ->
                    val equals = line.indexOf('=')
                    line.startsWith("File", true) && equals > 4 && line.substring(4, equals).all(Char::isDigit)
                }
                    ?.substringAfter('=')
                    ?: lines.firstOrNull { !it.startsWith('#') && (it.startsWith("http://", true) || it.startsWith("https://", true)) }
            }
            return stream?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
                ?: connection.url.toString().takeIf { it != address && contentType.contains("audio/") }
                ?: address
        } catch (_: Exception) {
            return address
        } finally {
            connection.disconnect()
        }
    }
}
