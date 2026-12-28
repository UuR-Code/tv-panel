package com.tvpanel.remote

import com.tvpanel.str
import com.tvpanel.R
import android.content.SharedPreferences
import java.io.DataInputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread

/** Eşleştirilmiş TV'ye kumanda bağlantısı. Komutlar tek arka plan iş parçacığından gönderilmeli. */
class RemoteClient(private val prefs: SharedPreferences) {
    @Volatile private var socket: SSLSocket? = null
    @Volatile private var imeCounter = 0
    @Volatile private var fieldCounter = 0
    @Volatile private var power: Boolean? = null
    @Volatile private var volume = ""

    var ip = ""
        private set

    /** TV durum ya da ses bildirdiğinde çağrılır (okuma iş parçacığından). */
    var onStatus: () -> Unit = {}

    /** Bağlanır ve TV adını döner. */
    fun connect(ip: String): String {
        close()
        this.ip = ip
        val expected = Paired.get(prefs, ip) ?: error(str(R.string.not_paired))
        val open = ClientCert.connect(ip, PORT)
        try {
            val actual = Paired.fingerprint(open.session.peerCertificates[0].encoded)
            check(actual == expected) { str(R.string.identity_changed) }
            open.soTimeout = IDLE_TIMEOUT_MS
            socket = open
            val ready = CountDownLatch(1)
            var name = ""
            thread(isDaemon = true) { read(open, ready) { name = it } }
            check(ready.await(8, TimeUnit.SECONDS) && socket === open) { str(R.string.tv_no_reply) }
            return name.ifBlank { "Android TV" }
        } catch (e: Exception) {
            close()
            throw e
        }
    }

    fun key(code: Int) = send(Proto().message(10, Proto().int(1, code).int(2, SHORT_PRESS)))

    /** TV'de yazı alanı açıkken çalışır; Türkçe harf gönderebilir. */
    fun text(value: String) {
        val length = value.codePointCount(0, value.length)
        val state = Proto().int(1, length).int(2, length).string(3, value)
        val edit = Proto().int(1, 1).message(2, state)
        send(Proto().message(21, Proto().int(1, imeCounter).int(2, fieldCounter).message(3, edit)))
    }

    fun openLink(url: String) = send(Proto().message(90, Proto().string(1, url)))

    fun status(): String {
        ensure()
        val state = when (power) {
            true -> str(R.string.tv_on)
            false -> str(R.string.tv_asleep)
            null -> str(R.string.status_unknown)
        }
        return if (volume.isEmpty()) state else "$state  •  $volume"
    }

    fun close() {
        socket?.close()
        socket = null
    }

    fun forget() {
        close()
        ip = ""
    }

    private fun ensure() {
        if (socket == null) connect(ip)
    }

    private fun send(message: Proto) {
        ensure()
        try {
            write(socket ?: error(str(R.string.connection_lost)), message)
        } catch (e: java.io.IOException) {
            connect(ip)
            write(socket ?: error(str(R.string.connection_lost)), message)
        }
    }

    @Synchronized
    private fun write(target: SSLSocket, message: Proto) = message.writeTo(target.outputStream)

    /** TV'nin mesajlarını okur ve beklediği yanıtları verir. */
    private fun read(open: SSLSocket, ready: CountDownLatch, onName: (String) -> Unit) {
        try {
            val input = DataInputStream(open.inputStream)
            var active = FEATURES
            while (true) {
                val message = input.readFrame()
                message.message(1)?.let { configure ->
                    active = active and configure.int(1)
                    onName(deviceName(configure))
                    val info = Proto().int(3, 1).string(4, "1").string(5, "atvremote").string(6, "1.0.0")
                    write(open, Proto().message(1, Proto().int(1, active).message(2, info)))
                }
                if (message.has(2)) write(open, Proto().message(2, Proto().int(1, active)))
                message.message(8)?.let { write(open, Proto().message(9, Proto().int(1, it.int(1)))) }
                message.message(20)?.let { inject ->
                    inject.message(1)?.let { imeCounter = it.int(1) }
                    inject.message(2)?.let { fieldCounter = it.int(1) }
                }
                message.message(22)?.message(2)?.let { fieldCounter = it.int(1) }
                message.message(21)?.let {
                    if (imeCounter == 0) imeCounter = it.int(1)
                    if (fieldCounter == 0) fieldCounter = it.int(2)
                }
                message.message(40)?.let {
                    power = it.int(1) != 0
                    ready.countDown()
                    onStatus()
                }
                message.message(50)?.let {
                    volume = if (it.int(8) != 0) str(R.string.muted) else str(R.string.volume_level, it.int(7), it.int(6))
                    onStatus()
                }
            }
        } catch (e: Exception) {
            // Bağlantı kapandı; sonraki komut yeniden bağlanır.
        } finally {
            if (socket === open) socket = null
            open.close()
            ready.countDown()
        }
    }

    /** device_info: model (1) ve üretici (2). */
    private fun deviceName(configure: Fields): String {
        val info = configure.message(2) ?: return ""
        return listOfNotNull(info.text(2), info.text(1)).joinToString(" ")
    }

    private companion object {
        const val PORT = 6466
        const val SHORT_PRESS = 3
        const val IDLE_TIMEOUT_MS = 16000

        // ping, tuş, yazı, güç, ses, bağlantı açma
        const val FEATURES = 1 or 2 or 4 or 32 or 64 or 512
    }
}
