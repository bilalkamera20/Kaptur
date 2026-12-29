package com.kaptur.kokpit

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.validation.HostValidator

/**
 * Android Auto / Android Automotive ana servisi (Car App Library 1.4.0).
 *
 * Çalışan sürümle aynı yapı:
 * - [KapturCarAppService]: şablon tabanlı ekranları sunar.
 * - [KapturProjectionCarService]: CATEGORY_PROJECTION servisi; uygulamanın
 *   araç ekranında görünmesini sağlayan kritik bileşendir.
 */
class KapturCarAppService : CarAppService() {

    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR

    override fun onCreateSession(): Session = object : Session() {
        override fun onCreateScreen(intent: Intent): Screen = KapturMainCarScreen(carContext)
    }
}

class KapturMainCarScreen(carContext: CarContext) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        val radioStations = listOf(
            "TRT FM — 89.5 MHz" to "https://turkradio.net:4443/trt_fm",
            "TRT Türkü — 101.5 MHz" to "https://turkradio.net:4443/trt_turku",
            "A Haber Radyo — 95.0 MHz" to "https://radio1.ahaber.com.tr/haber",
            "NTV Radyo — 102.0 MHz" to "https://ntvradyo.radyotvonline.com/ntvradyo"
        )
        val tvChannels = listOf(
            "TRT 1" to "https://tv-trt1.medya.trt.com.tr/hls/master.m3u8",
            "TRT Haber" to "https://tv-trthaber.medya.trt.com.tr/hls/master.m3u8",
            "TRT Belgesel" to "https://tv-belgesel.medya.trt.com.tr/hls/master.m3u8",
            "TRT Spor" to "https://tv-spor.medya.trt.com.tr/hls/master.m3u8",
            "TRT Müzik" to "https://tv-muzik.medya.trt.com.tr/hls/master.m3u8",
            "TRT Çocuk" to "https://tv-cocuk.medya.trt.com.tr/hls/master.m3u8"
        )

        val listBuilder = ItemList.Builder()

        // Radyo bölümü
        radioStations.forEach { (name, url) ->
            listBuilder.addItem(
                Row.Builder()
                    .setTitle(name)
                    .setBrowsable(false)
                    .setOnClickListener {
                        KapturPlayer.playUrl(carContext, url, name)
                        carContext.startCarApp(
                            Intent(carContext, KapturMediaCarScreen::class.java)
                                .putExtra("title", name)
                        )
                    }
                    .build()
            )
        }

        // TV bölümü (araçta sesli akış; Android Auto video oynatmaz)
        tvChannels.forEach { (name, url) ->
            listBuilder.addItem(
                Row.Builder()
                    .setTitle("TV · $name")
                    .setBrowsable(false)
                    .setOnClickListener {
                        KapturPlayer.playUrl(carContext, url, name)
                        carContext.startCarApp(
                            Intent(carContext, KapturMediaCarScreen::class.java)
                                .putExtra("title", name)
                        )
                    }
                    .build()
            )
        }

        // Namaz vakitleri ekranı
        listBuilder.addItem(
            Row.Builder()
                .setTitle("Namaz Vakitleri")
                .setBrowsable(true)
                .setOnClickListener {
                    carContext.startCarApp(Intent(carContext, KapturPrayerCarScreen::class.java))
                }
                .build()
        )

        return ListTemplate.Builder()
            .setTitle("KAPTUR Kokpit")
            .setHeaderAction(Action.BACK)
            .setSingleList(listBuilder.build())
            .build()
    }
}

/** Oynatılan içeriğin bilgisini gösteren basit ekran. */
class KapturMediaCarScreen(carContext: CarContext) : Screen(carContext) {
    override fun onGetTemplate(): Template {
        val pane = androidx.car.app.model.Pane.Builder().build()
        return androidx.car.app.model.PaneTemplate.Builder(pane)
            .setHeaderAction(Action.BACK)
            .setTitle("KAPTUR Kokpit")
            .build()
    }
}

/** Namaz vakitleri ekranı (liste şablonu). */
class KapturPrayerCarScreen(carContext: CarContext) : Screen(carContext) {
    override fun onGetTemplate(): Template {
        val rows = listOf(
            "İmsak" to "06:44",
            "Güneş" to "08:11",
            "Öğle" to "13:11",
            "İkindi" to "15:39",
            "Akşam" to "18:00",
            "Yatsı" to "19:22"
        )
        val builder = ItemList.Builder()
        rows.forEach { (name, _) ->
            builder.addItem(
                Row.Builder()
                    .setTitle(name)
                    .setBrowsable(false)
                    .build()
            )
        }
        return ListTemplate.Builder()
            .setTitle("Namaz Vakitleri · Denizli")
            .setHeaderAction(Action.BACK)
            .setSingleList(builder.build())
            .build()
    }
}
