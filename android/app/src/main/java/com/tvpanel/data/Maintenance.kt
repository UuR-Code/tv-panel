package com.tvpanel.data

import com.tvpanel.adb.AdbClient
import java.io.File

/** Ekran görüntüsü, boş alan ve önbellek. Arka plan iş parçacığından çağrılmalı. */
class Maintenance(private val adb: AdbClient) {
    fun screenshot(target: File) {
        adb.shell("screencap -p $REMOTE_SHOT")
        try {
            adb.pull(target, REMOTE_SHOT)
        } finally {
            adb.shell("rm -f $REMOTE_SHOT")
        }
        check(target.length() > 0) { "Ekran görüntüsü alınamadı." }
    }

    fun freeSpace(): String {
        val fields = adb.shell("df -h /data").lines().last().trim().split(Regex("\\s+"))
        check(fields.size >= 4) { "Boş alan okunamadı." }
        return "Toplam ${fields[1]}, kullanılan ${fields[2]}, boş ${fields[3]}"
    }

    /** Uygulama önbelleklerini siler; hesap ve ayarlara dokunmaz. */
    fun clearCaches() {
        val output = adb.shell("pm trim-caches 999999999999")
        check(!output.contains("Exception") && !output.contains("Error")) { output.lineSequence().first() }
    }

    private companion object {
        const val REMOTE_SHOT = "/data/local/tmp/tvpanel-ekran.png"
    }
}
