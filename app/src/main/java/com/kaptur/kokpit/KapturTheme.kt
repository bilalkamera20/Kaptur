package com.kaptur.kokpit

import android.app.Activity
import android.content.Context

enum class KapturTheme(val styleRes: Int, val jsName: String, val label: String) {
    ALPINE(R.style.Theme_Kaptur_Alpine, "alpine", "Alpine Kırmızı (Captur)"),
    BAKIR(R.style.Theme_Kaptur_Bakir, "bakir", "Bakır Altın"),
    TURKUAZ(R.style.Theme_Kaptur_Turkuaz, "turkuaz", "Turkuaz Nitro"),
    KIZIL(R.style.Theme_Kaptur_Kizil, "kizil", "Kızıl Sport"),
    MAVI(R.style.Theme_Kaptur_Mavi, "mavi", "Elektrik Mavisi"),
    MOR(R.style.Theme_Kaptur_Mor, "mor", "Neon Mor"),
    ZUMRUT(R.style.Theme_Kaptur_Zumrut, "zumrut", "Zümrüt");

    companion object {
        private const val PREFS = "kaptur_prefs"
        private const val KEY_THEME = "theme"

        fun saved(context: Context): KapturTheme {
            val name = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_THEME, ALPINE.name) ?: ALPINE.name
            return entries.firstOrNull { it.name == name } ?: ALPINE
        }

        fun save(context: Context, theme: KapturTheme) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_THEME, theme.name).apply()
        }
    }
}

object KapturThemeApplier {
    fun apply(activity: Activity) {
        activity.setTheme(KapturTheme.saved(activity).styleRes)
    }
}
