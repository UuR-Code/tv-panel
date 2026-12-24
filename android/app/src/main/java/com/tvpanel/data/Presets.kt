package com.tvpanel.data

/** Hazır kapatma listesi ve asla kapatılmayacak sistem paketleri. */
object Presets {
    const val SONY_TITLE = "Sony BRAVIA 2015 temizliği"

    val SONY: List<String> = listOf(
        "tv.samba.ssm", "com.qterics.da.product", "com.sony.dtv.sonyselect", "com.sony.dtv.recommendationservice",
        "com.sony.dtv.watchtvrecommendation", "com.sony.dtv.woprecommendation", "com.sony.dtv.irbrecommendation",
        "com.sony.dtv.networkrecommendation", "com.sony.dtv.sonyshelf", "com.sony.dtv.shopsettings", "com.sony.dtv.demomode",
        "com.google.android.feedback", "com.google.android.tv.bugreportsender", "com.google.android.partnersetup",
        "com.google.android.music", "com.google.android.videos", "com.google.android.play.games",
        "com.google.android.inputmethod.japanese", "com.opera.sdk.example", "com.sony.dtv.da.service",
        "com.sony.dtv.b2b.hotelmode", "com.sony.dtv.b2b.importexport", "com.sony.dtv.b2b.noderuntime",
        "com.sony.dtv.b2b.noderuntime.normal", "com.sony.dtv.b2b.noderuntime.privilege", "com.sony.dtv.b2b.prosettings",
        "com.sony.dtv.b2b.rs232csupport", "com.sony.dtv.b2b.vendorprotocol", "com.sony.dtv.youview", "com.youview.tv.servicehost",
        "com.sony.dtv.hbbtvlauncher", "com.sony.dtv.osat.album", "com.sony.dtv.osat.music", "com.sony.dtv.osat.video",
        "com.sony.dtv.customersupport", "com.sony.dtv.smarthelp", "com.sony.dtv.imanual", "com.amazon.aiv.eu",
        "com.amazon.amazonvideo.livingroom", "com.google.android.backdrop",
    )

    private val PROTECTED = Regex(
        "android|com\\.android\\.systemui|com\\.android\\.tv\\.settings|com\\.android\\.shell|com\\.android\\.providers\\..+|" +
            "com\\.android\\.inputdevices|com\\.android\\.keychain|com\\.google\\.android\\.packageinstaller|" +
            "com\\.google\\.android\\.gms|com\\.google\\.android\\.gsf|com\\.sony\\.dtv\\.tvplayer|com\\.sony\\.dtv\\.systemapp",
    )

    fun isProtected(pkg: String): Boolean = PROTECTED.matches(pkg)
}
