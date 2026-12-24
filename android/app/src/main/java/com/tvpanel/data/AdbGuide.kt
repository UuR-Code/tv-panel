package com.tvpanel.data

/** Markaya göre ADB (ağ hata ayıklama) açma adımları. Menü adları sürüme göre değişebilir. */
object AdbGuide {
    private val BRANDS = listOf(
        listOf("sony", "bravia") to "Sony: Ayarlar > Hakkında (ya da Cihaz Tercihleri > Hakkında) > Yapı numarası.\n" +
            "Sonra Geliştirici seçenekleri > USB hata ayıklama.",
        listOf("xiaomi", "mi box", "mi tv", "redmi") to "Xiaomi: Ayarlar > Cihaz Tercihleri > Hakkında > Yapı numarası.\n" +
            "Sonra Cihaz Tercihleri > Geliştirici seçenekleri > USB hata ayıklama.",
        listOf("tcl") to "TCL: Ayarlar > Sistem (ya da Cihaz Tercihleri) > Hakkında > Yapı numarası.\n" +
            "Sonra Geliştirici seçenekleri > USB hata ayıklama.",
        listOf("philips", "tpv") to "Philips: Ayarlar > Android ayarları > Cihaz Tercihleri > Hakkında > Yapı numarası.\n" +
            "Sonra Geliştirici seçenekleri > USB hata ayıklama.",
        listOf("tivibu") to "Tivibu kutusu: operatör geliştirici seçeneklerini kapatmış olabilir.\n" +
            "Ayarlar > Cihaz Tercihleri > Hakkında > Yapı numarası adımı çalışmazsa kodla eşleştirmeyi kullanın.",
    )

    private const val GENERAL = "Ayarlar > Cihaz Tercihleri (ya da Sistem) > Hakkında > Yapı numarası.\n" +
        "Sonra Geliştirici seçenekleri > USB hata ayıklama (varsa Ağ hata ayıklama)."

    fun steps(tvName: String): String {
        val brand = BRANDS.firstOrNull { (keys, _) -> keys.any { tvName.contains(it, ignoreCase = true) } }?.second
        return "1. Yapı numarasına art arda 7 kez basın.\n2. ${brand ?: GENERAL}\n" +
            "3. Telefonda tekrar 'Bağlan'a basın, TV'deki izin penceresini onaylayın."
    }
}
