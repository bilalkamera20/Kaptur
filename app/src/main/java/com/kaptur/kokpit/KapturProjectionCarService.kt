package com.kaptur.kokpit

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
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

/** Android Auto projection service (Google Auto SDK). */
class KapturProjectionCarService : CarActivityService() {
    override fun getCarActivity(): Class<out CarActivity> = KapturProjectionCarActivity::class.java
}

/** Native vehicle display with Radio Browser and Mola IPTV tabs. */
class KapturProjectionCarActivity : CarActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private var clockView: TextView? = null
    private var statusView: TextView? = null
    private var listColumn: LinearLayout? = null
    private var radioTab: Button? = null
    private var tvTab: Button? = null
    private var radioEntries: List<KapturPlaylistEntry> = emptyList()
    private var tvEntries: List<KapturPlaylistEntry> = emptyList()
    private var radioLoading = true
    private var tvLoading = true
    private var radioError = false
    private var tvError = false
    private var selectedTab = TAB_RADIO
    private var selectedTvGroup: String? = null
    private var radioPage = 0
    private var tvPage = 0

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
        try { carUiController?.statusBarController?.hideAppHeader() } catch (_: Exception) { }
        try { carUiController?.menuController?.hideMenuButton() } catch (_: Exception) { }
        try { startService(Intent(this, KapturMediaService::class.java)) } catch (_: Exception) { }
        buildCarUi()
        handler.post(clockTicker)
        loadPlaylists()
    }

    override fun onStop() {
        handler.removeCallbacksAndMessages(null)
        super.onStop()
    }

    private fun loadPlaylists() {
        KapturPlaylists.loadRadio(this) { result ->
            result.fold(
                onSuccess = { radioEntries = it; radioError = false },
                onFailure = { radioEntries = emptyList(); radioError = true }
            )
            radioLoading = false
            renderList()
        }
        KapturPlaylists.loadTv(this) { result ->
            result.fold(
                onSuccess = { tvEntries = it; tvError = false },
                onFailure = { tvEntries = emptyList(); tvError = true }
            )
            tvLoading = false
            renderList()
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun label(text: String, sizeSp: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text
            textSize = sizeSp
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }

    private fun buildCarUi() {
        val bg = Color.parseColor("#FF0D0205")
        val accent = Color.parseColor("#FFFF2E5F")
        val gold = Color.parseColor("#FFFFC4B8")
        val sub = Color.parseColor("#FFEBC9C2")
        val cardBg = Color.parseColor("#FF4A0518")

        val root = FrameLayout(this).apply { setBackgroundColor(bg) }
        val scroll = ScrollView(this)
        root.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dp(24)
            setPadding(pad, pad, pad, pad)
        }
        scroll.addView(column, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        fun spaced(view: android.view.View, topDp: Int) {
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.topMargin = dp(topDp)
            view.layoutParams = lp
            column.addView(view)
        }

        column.addView(label("KAPTUR KOKPIT", 34f, gold, true))
        spaced(label("Renault Captur 2024 · Esprit Alpine", 16f, sub), 4)
        clockView = label("", 22f, accent, true)
        spaced(clockView!!, 16)
        statusView = label("Radyo Browser ve Mola TV listeleri yükleniyor…", 16f, sub)
        spaced(statusView!!, 6)

        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        radioTab = tabButton("Radyo", selected = true) { selectedTab = TAB_RADIO; selectedTvGroup = null; renderList() }
        tvTab = tabButton("TV Kanalları", selected = false) { selectedTab = TAB_TV; selectedTvGroup = null; tvPage = 0; renderList() }
        tabs.addView(radioTab, LinearLayout.LayoutParams(0, dp(58), 1f).apply { marginEnd = dp(8) })
        tabs.addView(tvTab, LinearLayout.LayoutParams(0, dp(58), 1f).apply { marginStart = dp(8) })
        spaced(tabs, 18)

        listColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        spaced(listColumn!!, 8)

        val stopButton = styledButton("■  DURDUR", cardBg, gold)
        stopButton.setOnClickListener { KapturPlayer.stop(); statusView?.text = "Durduruldu" }
        spaced(stopButton, 24)
        spaced(label("Android Auto'da yayın ses olarak çalar; video görüntüsü araçta kapalıdır.", 14f, sub), 18)
        setContentView(root)
    }

    private fun tabButton(text: String, selected: Boolean, action: () -> Unit): Button =
        styledButton(text, if (selected) Color.parseColor("#FF657987") else Color.parseColor("#FF30262A"), Color.WHITE).apply {
            textSize = 18f
            setOnClickListener { action(); updateTabs() }
        }

    private fun updateTabs() {
        val active = Color.parseColor("#FF657987")
        val inactive = Color.parseColor("#FF30262A")
        radioTab?.background = rounded(if (selectedTab == TAB_RADIO) active else inactive, Color.parseColor("#FFFF2E5F"))
        tvTab?.background = rounded(if (selectedTab == TAB_TV) active else inactive, Color.parseColor("#FFFF2E5F"))
    }

    private fun rounded(color: Int, stroke: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(14).toFloat()
        setColor(color)
        setStroke(dp(1), stroke)
    }

    private fun styledButton(text: String, backgroundColor: Int, strokeColor: Int): Button = Button(this).apply {
        this.text = text
        textSize = 17f
        setTextColor(Color.WHITE)
        typeface = Typeface.create(typeface, Typeface.BOLD)
        background = rounded(backgroundColor, strokeColor)
        setPadding(dp(16), dp(12), dp(16), dp(12))
        minimumHeight = dp(54)
    }

    private fun renderList() {
        val container = listColumn ?: return
        container.removeAllViews()
        updateTabs()
        val accent = Color.parseColor("#FFFF2E5F")
        val sub = Color.parseColor("#FFEBC9C2")
        val cardBg = Color.parseColor("#FF4A0518")
        val spacing = { view: android.view.View ->
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.topMargin = dp(8)
            view.layoutParams = lp
            container.addView(view)
        }
        if (selectedTab == TAB_RADIO) {
            when {
                radioLoading -> spacing(label("Radyo listesi yükleniyor…", 16f, sub))
                radioError -> spacing(label("Radyo listesi açılamadı. İnternet bağlantısını kontrol edin.", 16f, accent))
                radioEntries.isEmpty() -> spacing(label("Radio Browser listesinde istasyon yok.", 16f, sub))
                else -> {
                    spacing(label("Türkiye · ${radioEntries.size} istasyon · sayfa ${radioPage + 1}/${pages(radioEntries.size)}", 14f, sub))
                    showEntries(radioEntries, radioPage, "Canlı radyo", container, cardBg, accent)
                    showPageButtons(container, radioEntries.size, true)
                }
            }
        } else {
            if (tvLoading) spacing(label("TV listesi yükleniyor…", 16f, sub))
            else if (tvError) spacing(label("TV listesi açılamadı. İnternet bağlantısını kontrol edin.", 16f, accent))
            else if (tvEntries.isEmpty()) spacing(label("M3U listesinde kanal yok.", 16f, sub))
            else if (selectedTvGroup == null) {
                val groups = tvEntries.map { it.group.ifBlank { "Diğer" } }.distinct().sortedBy { it.lowercase() }
                spacing(label("${tvEntries.size} kanal · ${groups.size} kategori", 14f, sub))
                groups.forEach { group ->
                    val count = tvEntries.count { (it.group.ifBlank { "Diğer" }) == group }
                    val button = styledButton("$group  ·  $count", cardBg, accent)
                    button.setOnClickListener { selectedTvGroup = group; tvPage = 0; renderList() }
                    spacing(button)
                }
            } else {
                val group = selectedTvGroup!!
                val filtered = tvEntries.filter { (it.group.ifBlank { "Diğer" }) == group }
                val back = styledButton("← Kategoriler", Color.parseColor("#FF30262A"), accent)
                back.setOnClickListener { selectedTvGroup = null; tvPage = 0; renderList() }
                spacing(back)
                spacing(label("$group · ${filtered.size} kanal · sayfa ${tvPage + 1}/${pages(filtered.size)}", 14f, sub))
                showEntries(filtered, tvPage, group, container, cardBg, accent)
                showPageButtons(container, filtered.size, false)
            }
        }
    }

    private fun showEntries(
        entries: List<KapturPlaylistEntry>,
        page: Int,
        fallbackInfo: String,
        container: LinearLayout,
        cardBg: Int,
        accent: Int
    ) {
        val start = page * PAGE_SIZE
        entries.drop(start).take(PAGE_SIZE).forEach { entry ->
            val info = entry.group.ifBlank { fallbackInfo }
            val button = styledButton("${entry.title.take(64)}  ·  $info", cardBg, accent)
            button.textSize = 16f
            button.setOnClickListener {
                KapturPlayer.playUrl(this, entry.url, entry.title)
                statusView?.text = "Şu an çalıyor: ${entry.title}"
            }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.topMargin = dp(8)
            button.layoutParams = lp
            container.addView(button)
        }
    }

    private fun showPageButtons(container: LinearLayout, total: Int, radio: Boolean) {
        val page = if (radio) radioPage else tvPage
        val prev = styledButton("← Önceki", Color.parseColor("#FF30262A"), Color.parseColor("#FFFFC4B8"))
        val next = styledButton("Sonraki →", Color.parseColor("#FF30262A"), Color.parseColor("#FFFFC4B8"))
        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        if (page > 0) {
            prev.setOnClickListener { if (radio) radioPage-- else tvPage--; renderList() }
            controls.addView(prev, LinearLayout.LayoutParams(0, dp(54), 1f).apply { marginEnd = dp(5) })
        }
        if ((page + 1) * PAGE_SIZE < total) {
            next.setOnClickListener { if (radio) radioPage++ else tvPage++; renderList() }
            controls.addView(next, LinearLayout.LayoutParams(0, dp(54), 1f).apply { marginStart = dp(5) })
        }
        if (controls.childCount > 0) {
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.topMargin = dp(12)
            controls.layoutParams = lp
            container.addView(controls)
        }
    }

    private fun pages(total: Int): Int = ((total + PAGE_SIZE - 1) / PAGE_SIZE).coerceAtLeast(1)

    companion object {
        private const val TAB_RADIO = 0
        private const val TAB_TV = 1
        private const val PAGE_SIZE = 40
    }
}
