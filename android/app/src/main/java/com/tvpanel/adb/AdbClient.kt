package com.tvpanel.adb

import com.tvpanel.str
import com.tvpanel.R
import dadb.AdbKeyPair
import dadb.Dadb
import java.io.File
import java.io.IOException

/** Tek TV'ye ADB bağlantısı. Tüm çağrılar aynı arka plan iş parçacığından yapılmalı. */
class AdbClient(private val keyDir: File) {
    @Volatile
    private var dadb: Dadb? = null

    val isConnected: Boolean get() = dadb != null

    /** Bağlı TV'nin adresi. */
    var ip = ""
        private set

    /** Bağlanır ve TV model adını döner. TV ilk seferde izin penceresi gösterir. */
    fun connect(ip: String): String {
        disconnect()
        // Bağlantı başarısız olsa da sonraki komutlar eski TV'ye gitmesin.
        this.ip = ip
        val candidate = Dadb.create(ip, PORT, keyPair(), CONNECT_TIMEOUT_MS, SOCKET_TIMEOUT_MS)
        try {
            val model = candidate.shell("getprop ro.product.model").output.trim()
            dadb = candidate
            return model
        } catch (e: Exception) {
            candidate.close()
            throw e
        }
    }

    /** Bağlantı kopmuşsa bir kez yeniden bağlanıp komutu tekrarlar. */
    fun shell(command: String): String {
        if (dadb == null) reconnect()
        return try {
            run(command)
        } catch (e: IOException) {
            reconnect()
            run(command)
        }
    }

    /** Son bağlanılan TV'ye yeniden bağlanır. */
    fun reconnect() {
        check(ip.isNotEmpty()) { str(R.string.adb_required) }
        connect(ip)
    }

    private fun run(command: String): String {
        val current = dadb ?: throw IllegalStateException(str(R.string.connect_first))
        return current.shell(command).allOutput.trim()
    }

    fun install(apk: File) {
        val current = dadb ?: throw IllegalStateException(str(R.string.connect_first))
        current.install(apk)
    }

    fun pull(target: File, remotePath: String) {
        val current = dadb ?: throw IllegalStateException(str(R.string.connect_first))
        current.pull(target, remotePath)
    }

    fun disconnect() {
        dadb?.close()
        dadb = null
    }

    /** Bağlantıyı kapatır ve son TV'yi unutur. */
    fun forget() {
        disconnect()
        ip = ""
    }

    private fun keyPair(): AdbKeyPair {
        val privateKey = File(keyDir, "adbkey")
        val publicKey = File(keyDir, "adbkey.pub")
        if (!privateKey.exists() || !publicKey.exists()) AdbKeyPair.generate(privateKey, publicKey)
        return AdbKeyPair.read(privateKey, publicKey)
    }

    private companion object {
        const val PORT = 5555
        const val CONNECT_TIMEOUT_MS = 4000
        const val SOCKET_TIMEOUT_MS = 60000
    }
}
