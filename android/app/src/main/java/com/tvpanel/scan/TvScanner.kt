package com.tvpanel.scan

import com.tvpanel.str
import com.tvpanel.R
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URL
import java.util.concurrent.Callable
import java.util.concurrent.Executors

data class TvDevice(val ip: String, val name: String)

/** Telefonun bulunduğu /24 ağda ADB (5555) veya TV kumanda servisi (6466) açık cihazları bulur. */
object TvScanner {
    private const val ADB_PORT = 5555
    private const val REMOTE_PORT = 6466
    private const val CAST_PORT = 8008
    private const val TIMEOUT_MS = 700

    fun scan(): List<TvDevice> {
        val own = localAddresses()
        val hosts = own.map { it.substringBeforeLast('.') }.distinct()
            .flatMap { prefix -> (1..254).map { "$prefix.$it" } }
            .filterNot { it in own }
        val pool = Executors.newFixedThreadPool(64)
        try {
            val jobs = hosts.map { ip ->
                Callable {
                    if (isOpen(ip, ADB_PORT) || isOpen(ip, REMOTE_PORT)) TvDevice(ip, castName(ip) ?: str(R.string.android_device)) else null
                }
            }
            return pool.invokeAll(jobs).mapNotNull { it.get() }
        } finally {
            pool.shutdown()
        }
    }

    private fun localAddresses(): List<String> =
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .filter { it is Inet4Address && it.isSiteLocalAddress }
            .mapNotNull { it.hostAddress }

    private fun isOpen(ip: String, port: Int): Boolean = try {
        Socket().use { it.connect(InetSocketAddress(ip, port), TIMEOUT_MS) }
        true
    } catch (e: java.io.IOException) {
        false
    }

    private fun castName(ip: String): String? = try {
        val connection = URL("http://$ip:$CAST_PORT/setup/eureka_info?params=name").openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        val body = connection.inputStream.bufferedReader().use { it.readText() }
        JSONObject(body).optString("name").ifBlank { null }
    } catch (e: Exception) {
        null // Cast servisi olmayan cihazlarda ad okunamaz; genel ad gösterilir.
    }
}
