package com.kaptur.kokpit

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.apps.auto.sdk.CarActivity
import com.google.android.apps.auto.sdk.CarActivityService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Android Auto projection servisi (Google Auto SDK).
 *
 * Çalışan sürümle aynı yapı: CATEGORY_PROJECTION intent-filter'lı
 * servis, [KapturProjectionCarActivity] sınıfını döndürür.
 * Uygulamanın araç ekranında görünmesini sağlayan kritik bileşendir.
 *
 * Not: Referans sürümde projection aktivitesi manifestte tanımlı değildir;
 * araç ana bilgisayarı (GMS) aktiviteyi servis üzerinden başlatır.
 * Bu yüzden manifestte <activity> kaydı YOKTUR (çalışan sürümle aynı).
 */
class KapturProjectionCarService : CarActivityService() {
    override fun getCarActivity(): Class<out CarActivity> = KapturProjectionCarActivity::class.java
}

/**
 * Projection aktivitesi: araç ekranında gösterilecek kokpit görünümü.
 *
 * Çalışan sürümün akışıyla aynı: üst başlığı ve menü düğmesini gizler,
 * medya servisini başlatır, gerçek bir kokpit arayüzü kurar
 * (setContentView) ve saat akışını başlatır.
 */
class KapturProjectionCarActivity : CarActivity() {

    private val handler = Handler(Looper.getMainLooper())
    private var clockView: TextView? = null
    private var statusView: TextView? = null

    private val clockTicker = object : Runnable {
        override fun run() {
            val now = Date()
            val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(now)
            val date = SimpleDateFormat("d MMMM yyyy EEEE", Locale("tr", "TR")).format(now)
            clockView?.text = "$time  ·  $date"
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Çalışan sürümdeki gibi: araç üst başlığını ve menü düğmesini gizle
        try {
            carUiController?.statusBarController?.hideAppHeader()
        } catch (e: Exception) {
            // Araç UI controller'ı yoksa bile aktivite açılır
        }
        try {
            carUiController?.menuController?.hideMenuButton()
        } catch (e: Exception) {
            // yok say
        }

        // Medya servisini başlat (araç medya listeleri buradan beslenir)
        try {
            startService(Intent(this, KapturMediaService::class.java))
        } catch (e: Exception) {
            // yok say: oynatma butonları servisi gerektiğinde bağlar
        }

        buildCarUi()
        handler.post(clockTicker)
    }

    override fun onStop() {
        handler.removeCallbacksAndMessages(null)
        super.onStop()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private data class Station(val name: String, val url: String, val info: String)

    private val radioStations = listOf(
        Station("TRT FM", "https://turkradio.net:4443/trt_fm", "89.5 MHz"),
        Station("TRT Türkü", "https://turkradio.net:4443/trt_turku", "101.5 MHz"),
        Station("A Haber Radyo", "https://radio1.ahaber.com.tr/haber", "95.0 MHz"),
        Station("NTV Radyo", "https://ntvradyo.radyotvonline.com/ntvradyo", "102.0 MHz")
    )

    private val tvChannels = listOf(
        Station("TRT 1", "https://tv-trt1.medya.trt.com.tr/hls/master.m3u8", "Ulusal · Canlı"),
        Station("TRT Haber", "https://tv-trthaber.medya.trt.com.tr/hls/master.m3u8", "Haber · Canlı"),
        Station("TRT Belgesel", "https://tv-belgesel.medya.trt.com.tr/hls/master.m3u8", "Belgesel · Canlı"),
        Station("TRT Spor", "https://tv-spor.medya.trt.com.tr/hls/master.m3u8", "Spor · Canlı"),
        Station("TRT Müzik", "https://tv-muzik.medya.trt.com.tr/hls/master.m3u8", "Müzik · Canlı"),
        Station("TRT Çocuk", "https://tv-cocuk.medya.trt.com.tr/hls/master.m3u8", "Çocuk · Canlı")
    )

    /** Kokpit arayüzünü programatik olarak kurar (çalışan sürümdeki gibi). */
    private fun buildCarUi() {
        val bg = Color.parseColor("#FF0D0205")          // Alpine derin arka plan
        val accent = Color.parseColor("#FFFF2E5F")      // Alpine kırmızı
        val gold = Color.parseColor("#FFFFC4B8")        // Alpine altın
        val sub = Color.parseColor("#FFEBC9C2")         // Alpine alt metin
        val cardBg = Color.parseColor("#FF4A0518")      // Alpine kart koyu kırmızı

        val root = FrameLayout(this)
        root.setBackgroundColor(bg)

        val scroll = ScrollView(this)
        root.addView(
            scroll,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        val column = LinearLayout(this)
        column.orientation = LinearLayout.VERTICAL
        val pad = dp(24)
        column.setPadding(pad, pad, pad, pad)
        scroll.addView(
            column,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        fun label(text: String, sizeSp: Float, color: Int, bold: Boolean = false): TextView {
            val tv = TextView(this)
            tv.text = text
            tv.textSize = sizeSp
            tv.setTextColor(color)
            if (bold) tv.setTypeface(tv.typeface, Typeface.BOLD)
            return tv
        }

        fun spaced(view: android.view.View, topDp: Int) {
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(topDp)
            view.layoutParams = lp
            column.addView(view)
        }

        fun section(title: String) {
            spaced(label(title, 18f, accent, true), 28)
        }

        fun playButton(station: Station): Button {
            val b = Button(this)
            b.text = "${station.name}  ·  ${station.info}"
            b.textSize = 18f
            b.setTextColor(Color.WHITE)
            b.typeface = Typeface.create(b.typeface, Typeface.BOLD)
            val gd = GradientDrawable()
            gd.shape = GradientDrawable.RECTANGLE
            gd.cornerRadius = dp(14).toFloat()
            gd.setColor(cardBg)
            gd.setStroke(dp(1), accent)
            b.background = gd
            b.setPadding(dp(16), dp(14), dp(16), dp(14))
            b.minimumHeight = dp(56)
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(10)
            b.layoutParams = lp
            b.setOnClickListener {
                KapturPlayer.playUrl(this, station.url, station.name)
                statusView?.text = "Şu an çalıyor: ${station.name}"
            }
            return b
        }

        column.addView(label("KAPTUR KOKPIT", 34f, gold, true))
        spaced(label("Renault Captur 2024 · Esprit Alpine", 16f, sub), 4)

        clockView = label("", 22f, accent, true)
        spaced(clockView!!, 16)

        statusView = label("Hazır — bir radyo veya TV kanalı seçin", 16f, sub)
        spaced(statusView!!, 6)

        section("RADYO")
        radioStations.forEach { column.addView(playButton(it)) }

        section("TV KANALLARI (araçta sesli akış)")
        tvChannels.forEach { column.addView(playButton(it)) }

        // Durdur düğmesi
        val stopButton = Button(this)
        stopButton.text = "■  DURDUR"
        stopButton.textSize = 18f
        stopButton.setTextColor(Color.WHITE)
        stopButton.typeface = Typeface.create(stopButton.typeface, Typeface.BOLD)
        val stopBg = GradientDrawable()
        stopBg.shape = GradientDrawable.RECTANGLE
        stopBg.cornerRadius = dp(14).toFloat()
        stopBg.setColor(Color.parseColor("#FF180409"))
        stopBg.setStroke(dp(1), gold)
        stopButton.background = stopBg
        stopButton.setPadding(dp(16), dp(14), dp(16), dp(14))
        stopButton.minimumHeight = dp(56)
        val stopLp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        stopLp.topMargin = dp(24)
        stopButton.layoutParams = stopLp
        stopButton.setOnClickListener {
            KapturPlayer.stop()
            statusView?.text = "Durduruldu"
        }
        column.addView(stopButton)

        spaced(
            label(
                "Not: TV kanalları Android Auto'da sesli akış olarak çalar. " +
                    "Görüntülü kokpit (hava, namaz, IPTV) telefon ekranındaki KAPTUR Kokpit uygulamasında açılır.",
                14f, sub
            ),
            24
        )

        setContentView(root)
    }
}
