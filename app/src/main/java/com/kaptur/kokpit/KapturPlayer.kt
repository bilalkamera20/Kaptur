package com.kaptur.kokpit

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors

/**
 * Araç ekranı (Car App) ile medya servisi arasındaki köprü.
 * Listeden bir radyo/TV seçilince bu oynatıcı KapturMediaService üzerinden çalar.
 */
object KapturPlayer {

    private var controller: MediaController? = null

    /** Çalan radyo/TV akışını durdurur (araç ekranındaki DURDUR düğmesi). */
    fun stop() {
        try {
            controller?.stop()
        } catch (e: Exception) {
            // Servis henüz bağlı değilse sessizce geç
        }
    }

    fun playUrl(context: Context, url: String, title: String) {
        val appContext = context.applicationContext
        if (controller != null) {
            controller?.setMediaItem(MediaItem.Builder().setUri(url).setMediaId(url).build())
            controller?.prepare()
            controller?.play()
            return
        }
        val token = SessionToken(appContext, ComponentName(appContext, KapturMediaService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        future.addListener({
            try {
                controller = future.get()
                controller?.setMediaItem(MediaItem.Builder().setUri(url).setMediaId(url).build())
                controller?.prepare()
                controller?.play()
            } catch (e: Exception) {
                // Sessizce geç: araç ekranı yine de açılır, oynatma telefon kokpitinden sürer
            }
        }, MoreExecutors.directExecutor())
    }
}
