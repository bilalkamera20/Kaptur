package com.kaptur.kokpit

import android.os.Bundle
import com.google.android.apps.auto.sdk.CarActivity
import com.google.android.apps.auto.sdk.CarActivityService
import com.google.android.apps.auto.sdk.CarUiController

/**
 * Android Auto projection servisi (Google Auto SDK).
 *
 * Çalışan sürümle birebir aynı yapı: CATEGORY_PROJECTION intent-filter'lı
 * servis, [KapturProjectionCarActivity] sınıfını döndürür.
 * Uygulamanın araç ekranında görünmesini sağlayan kritik bileşendir.
 */
class KapturProjectionCarService : CarActivityService() {
    override fun getCarActivity(): Class<out CarActivity> = KapturProjectionCarActivity::class.java
}

/**
 * Projection aktivitesi: araç ekranında gösterilecek kokpit görünümü.
 * Kokpit WebView içeriğini araç ekranına yansıtır.
 */
class KapturProjectionCarActivity : CarActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            carUiController
        } catch (e: Exception) {
            // Araç UI controller'ı yoksa bile aktivite açılır
        }
    }
}
