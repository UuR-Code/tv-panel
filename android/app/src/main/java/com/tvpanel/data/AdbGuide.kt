package com.tvpanel.data

import com.tvpanel.str
import com.tvpanel.R

/** Markaya göre ADB (ağ hata ayıklama) açma adımları. Menü adları sürüme göre değişebilir. */
object AdbGuide {
    private val BRANDS = listOf(
        listOf("sony", "bravia") to R.string.guide_sony,
        listOf("xiaomi", "mi box", "mi tv", "redmi") to R.string.guide_xiaomi,
        listOf("tcl") to R.string.guide_tcl,
        listOf("philips", "tpv") to R.string.guide_philips,
        listOf("tivibu") to R.string.guide_tivibu,
    )

    fun steps(tvName: String): String {
        val brand = BRANDS.firstOrNull { (keys, _) -> keys.any { tvName.contains(it, ignoreCase = true) } }?.second
        return str(R.string.guide_steps, str(brand ?: R.string.guide_general))
    }
}
