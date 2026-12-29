package com.kaptur.kokpit

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.ScreenManager
import androidx.car.app.Session
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.validation.HostValidator

/** Android Auto / Android Automotive template-based application service. */
class KapturCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR

    override fun onCreateSession(): Session = object : Session() {
        override fun onCreateScreen(intent: Intent): Screen = KapturMainCarScreen(carContext)
    }
}

/** Root screen: keep the two user-provided sources clearly separated. */
class KapturMainCarScreen(carContext: CarContext) : Screen(carContext) {
    override fun onGetTemplate(): Template {
        val list = ItemList.Builder()
            .addItem(
                Row.Builder().setTitle("Radyo").addText("Radio Browser · Türkiye").setBrowsable(true)
                    .setOnClickListener { carContext.getCarService(ScreenManager::class.java).push(KapturBrowseScreen(carContext, isTv = false)) }
                    .build()
            )
            .addItem(
                Row.Builder().setTitle("TV Kanalları").addText("Mola IPTV · M3U").setBrowsable(true)
                    .setOnClickListener { carContext.getCarService(ScreenManager::class.java).push(KapturBrowseScreen(carContext, isTv = true)) }
                    .build()
            )
            .addItem(
                Row.Builder().setTitle("Namaz Vakitleri").setBrowsable(true)
                    .setOnClickListener { carContext.getCarService(ScreenManager::class.java).push(KapturPrayerCarScreen(carContext)) }
                    .build()
            )
            .build()

        return ListTemplate.Builder()
            .setTitle("KAPTUR Kokpit")
            .setHeaderAction(Action.APP_ICON)
            .setSingleList(list)
            .build()
    }
}

/** Loads the selected remote M3U source off the car UI thread and pages results. */
class KapturBrowseScreen(
    carContext: CarContext,
    private val isTv: Boolean,
    private val tvGroup: String? = null
) : Screen(carContext) {
    private var entries: List<KapturPlaylistEntry> = emptyList()
    private var loading = true
    private var errorText: String? = null
    private var page = 0

    init {
        reload()
    }

    private fun reload() {
        loading = true
        errorText = null
        val callback: (Result<List<KapturPlaylistEntry>>) -> Unit = { result ->
            result.fold(
                onSuccess = { entries = it; errorText = null },
                onFailure = { entries = emptyList(); errorText = "Liste yüklenemedi. İnternet bağlantısını kontrol edin." }
            )
            loading = false
            invalidate()
        }
        if (isTv) KapturPlaylists.loadTv(carContext, callback)
        else KapturPlaylists.loadRadio(carContext, callback)
    }

    override fun onGetTemplate(): Template {
        val title = when {
            !isTv -> "Radyo · Türkiye"
            tvGroup != null -> tvGroup
            else -> "TV Kanalları"
        }
        val rows = ItemList.Builder()
        when {
            loading -> rows.addItem(Row.Builder().setTitle("Liste yükleniyor…").addText("İlk açılışta kaynak internetten alınır").build())
            errorText != null -> rows.addItem(Row.Builder().setTitle("Liste açılamadı").addText(errorText!!).build())
            isTv && tvGroup == null -> buildGroups(rows)
            else -> buildChannels(rows)
        }
        return ListTemplate.Builder()
            .setTitle(title)
            .setHeaderAction(Action.BACK)
            .setSingleList(rows.build())
            .build()
    }

    private fun buildGroups(rows: ItemList.Builder) {
        val groups = entries.map { it.group.ifBlank { "Diğer" } }.distinct().sortedBy { it.lowercase() }
        val start = page * PAGE_SIZE
        val visible = groups.drop(start).take(PAGE_SIZE)
        visible.forEach { group ->
            val count = entries.count { (it.group.ifBlank { "Diğer" }) == group }
            rows.addItem(
                Row.Builder().setTitle(group).addText("$count kanal").setBrowsable(true)
                    .setOnClickListener { carContext.getCarService(ScreenManager::class.java).push(KapturBrowseScreen(carContext, isTv = true, tvGroup = group)) }
                    .build()
            )
        }
        addPageControls(rows, groups.size)
    }

    private fun buildChannels(rows: ItemList.Builder) {
        val filtered = if (isTv && tvGroup != null) {
            entries.filter { (it.group.ifBlank { "Diğer" }) == tvGroup }
        } else entries
        val start = page * PAGE_SIZE
        filtered.drop(start).take(PAGE_SIZE).forEach { entry ->
            val subtitle = if (entry.group.isNotBlank()) entry.group else "Canlı yayın"
            rows.addItem(
                Row.Builder().setTitle(entry.title.take(96)).addText(subtitle.take(96)).setBrowsable(false)
                    .setOnClickListener {
                        KapturPlayer.playUrl(carContext, entry.url, entry.title)
                        carContext.getCarService(ScreenManager::class.java).push(KapturMediaCarScreen(carContext, entry.title))
                    }
                    .build()
            )
        }
        addPageControls(rows, filtered.size)
    }

    private fun addPageControls(rows: ItemList.Builder, total: Int) {
        val pageCount = ((total + PAGE_SIZE - 1) / PAGE_SIZE).coerceAtLeast(1)
        if (page > 0) {
            rows.addItem(
                Row.Builder().setTitle("← Önceki sayfa").addText("${page}/$pageCount")
                    .setOnClickListener { page--; invalidate() }
                    .build()
            )
        }
        if ((page + 1) * PAGE_SIZE < total) {
            rows.addItem(
                Row.Builder().setTitle("Sonraki sayfa →").addText("${page + 1}/$pageCount · toplam $total")
                    .setOnClickListener { page++; invalidate() }
                    .build()
            )
        }
    }

    companion object {
        // Car App hosts cap template list sizes; keep comfortably below the cap.
        private const val PAGE_SIZE = 45
    }
}

/** Now-playing details remain on screen while the Media3 session supplies controls. */
class KapturMediaCarScreen(carContext: CarContext, private val playingTitle: String) : Screen(carContext) {
    override fun onGetTemplate(): Template {
        val pane = Pane.Builder()
            .addRow(
                Row.Builder()
                    .setTitle(playingTitle.take(96))
                    .addText("Canlı yayın oynatılıyor. Oynat/duraklat kontrolleri araç medya panelindedir.")
                    .build()
            )
            .addAction(Action.Builder().setTitle("Durdur").setOnClickListener { KapturPlayer.stop() }.build())
            .build()
        return PaneTemplate.Builder(pane)
            .setHeaderAction(Action.BACK)
            .setTitle("KAPTUR · Şimdi Çalıyor")
            .build()
    }
}

/** Prayer-time list screen. */
class KapturPrayerCarScreen(carContext: CarContext) : Screen(carContext) {
    override fun onGetTemplate(): Template {
        val rows = listOf("İmsak" to "06:44", "Güneş" to "08:11", "Öğle" to "13:11", "İkindi" to "15:39", "Akşam" to "18:00", "Yatsı" to "19:22")
        val builder = ItemList.Builder()
        rows.forEach { (name, time) ->
            builder.addItem(Row.Builder().setTitle(name).addText(time).setBrowsable(false).build())
        }
        return ListTemplate.Builder()
            .setTitle("Namaz Vakitleri · Denizli")
            .setHeaderAction(Action.BACK)
            .setSingleList(builder.build())
            .build()
    }
}
