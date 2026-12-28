package com.tvpanel.remote

import com.tvpanel.str
import com.tvpanel.R
import android.content.SharedPreferences
import java.io.DataInputStream
import java.math.BigInteger
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import javax.net.ssl.SSLSocket

/** Kayıtlı eşleştirmeler: TV sertifikasının parmak izi. */
object Paired {
    fun fingerprint(cert: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(cert).joinToString("") { "%02x".format(it) }

    fun get(prefs: SharedPreferences, ip: String): String? = prefs.getString("pair_$ip", null)

    fun save(prefs: SharedPreferences, ip: String, value: String) = prefs.edit().putString("pair_$ip", value).apply()
}

/** Ekrandaki kodla eşleştirme: start() kodu TV'ye çıkarır, finish() kodu doğrular. */
class Pairing(private val ip: String, private val prefs: SharedPreferences) {
    private var socket: SSLSocket? = null
    private lateinit var input: DataInputStream

    fun start() {
        val open = ClientCert.connect(ip, PORT)
        socket = open
        input = DataInputStream(open.inputStream)
        exchange(10, Proto().string(1, "atvremote").string(2, "TvPanel"), expect = 11)
        val hex = Proto().int(1, HEXADECIMAL).int(2, CODE_LENGTH)
        exchange(20, Proto().message(1, hex).int(3, ROLE_INPUT), expect = 20)
        exchange(30, Proto().message(1, hex).int(2, ROLE_INPUT), expect = 31)
    }

    fun finish(code: String) {
        val open = socket ?: error(str(R.string.pairing_not_started))
        try {
            require(code.matches(Regex("[0-9A-Fa-f]{$CODE_LENGTH}"))) { str(R.string.code_format) }
            val server = open.session.peerCertificates[0] as X509Certificate
            val digest = MessageDigest.getInstance("SHA-256")
            listOf(ClientCert.certificate(), server).forEach {
                val key = it.publicKey as RSAPublicKey
                digest.update(unsigned(key.modulus))
                digest.update(unsigned(key.publicExponent))
            }
            digest.update(code.substring(2).chunked(2).map { it.toInt(16).toByte() }.toByteArray())
            val secret = digest.digest()
            check(secret[0] == code.substring(0, 2).toInt(16).toByte()) { str(R.string.code_wrong) }
            exchange(40, Proto().bytes(1, secret), expect = 41)
            Paired.save(prefs, ip, Paired.fingerprint(server.encoded))
        } finally {
            close()
        }
    }

    fun close() {
        socket?.close()
        socket = null
    }

    private fun exchange(field: Int, body: Proto, expect: Int) {
        val open = socket ?: error(str(R.string.pairing_not_started))
        Proto().int(1, VERSION).int(2, STATUS_OK).message(field, body).writeTo(open.outputStream)
        val reply = input.readFrame()
        check(reply.int(2) == STATUS_OK && reply.has(expect)) { str(R.string.pairing_refused, reply.int(2)) }
    }

    private fun unsigned(value: BigInteger): ByteArray {
        val bytes = value.toByteArray()
        return if (bytes.size > 1 && bytes[0] == 0.toByte()) bytes.copyOfRange(1, bytes.size) else bytes
    }

    private companion object {
        const val PORT = 6467
        const val VERSION = 2
        const val STATUS_OK = 200
        const val HEXADECIMAL = 3
        const val CODE_LENGTH = 6
        const val ROLE_INPUT = 1
    }
}
