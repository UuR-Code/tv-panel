package com.tvpanel.data

import com.tvpanel.str
import com.tvpanel.R
import com.tvpanel.adb.AdbClient

/** TV açık mı ve ses seviyesi kaç. Arka plan iş parçacığından çağrılmalı. */
class TvStatus(private val adb: AdbClient) {
    fun describe(): String {
        val output = adb.shell("dumpsys power | grep mWakefulness=; media volume --stream 3 --get")
        val power = when (WAKE.find(output)?.groupValues?.get(1)) {
            "Awake", "Dreaming" -> str(R.string.tv_on)
            "Asleep", "Dozing" -> str(R.string.tv_asleep)
            else -> str(R.string.status_unreadable)
        }
        val volume = VOLUME.find(output) ?: return power
        val (level, max) = volume.destructured
        return "$power  •  " + str(R.string.volume_level, level, max)
    }

    private companion object {
        val WAKE = Regex("mWakefulness=(\\w+)")
        val VOLUME = Regex("volume is (\\d+) in range \\[\\d+\\.\\.(\\d+)]")
    }
}
