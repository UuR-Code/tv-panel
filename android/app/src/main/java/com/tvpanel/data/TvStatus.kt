package com.tvpanel.data

import com.tvpanel.adb.AdbClient

/** TV açık mı ve ses seviyesi kaç. Arka plan iş parçacığından çağrılmalı. */
class TvStatus(private val adb: AdbClient) {
    fun describe(): String {
        val output = adb.shell("dumpsys power | grep mWakefulness=; media volume --stream 3 --get")
        val power = when (WAKE.find(output)?.groupValues?.get(1)) {
            "Awake", "Dreaming" -> "Açık"
            "Asleep", "Dozing" -> "Uykuda"
            else -> "Durum okunamadı"
        }
        val volume = VOLUME.find(output) ?: return "$power  •  Ses okunamadı"
        val (level, max) = volume.destructured
        return "$power  •  Ses $level/$max"
    }

    private companion object {
        val WAKE = Regex("mWakefulness=(\\w+)")
        val VOLUME = Regex("volume is (\\d+) in range \\[\\d+\\.\\.(\\d+)]")
    }
}
