package com.tvpanel.remote

import android.annotation.SuppressLint
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509KeyManager
import javax.net.ssl.X509TrustManager
import javax.security.auth.x500.X500Principal

/** Telefonun eşleştirme kimliği (Android anahtar deposunda, dışarı çıkmaz) ve TLS bağlantısı. */
object ClientCert {
    private const val STORE = "AndroidKeyStore"
    private const val ALIAS = "tvpanel-remote"

    private fun store(): KeyStore {
        val store = KeyStore.getInstance(STORE).apply { load(null) }
        if (!store.containsAlias(ALIAS)) {
            val purposes = KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_DECRYPT
            val spec = KeyGenParameterSpec.Builder(ALIAS, purposes)
                .setKeySize(2048)
                .setCertificateSubject(X500Principal("CN=TvPanel"))
                .setDigests(
                    KeyProperties.DIGEST_NONE, KeyProperties.DIGEST_SHA256,
                    KeyProperties.DIGEST_SHA384, KeyProperties.DIGEST_SHA512,
                )
                .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1, KeyProperties.SIGNATURE_PADDING_RSA_PSS)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE, KeyProperties.ENCRYPTION_PADDING_RSA_PKCS1)
                .setRandomizedEncryptionRequired(false)
                .build()
            KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, STORE).apply { initialize(spec) }.generateKeyPair()
        }
        return store
    }

    fun certificate() = store().getCertificate(ALIAS) as X509Certificate

    /** TV sertifikası kendinden imzalıdır; güven, eşleştirme kodu ve sonrasında parmak izi ile sağlanır. */
    @SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
    fun connect(ip: String, port: Int): SSLSocket {
        val store = store()
        val keys = object : X509KeyManager {
            override fun chooseClientAlias(types: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?) = ALIAS
            override fun getCertificateChain(alias: String?) = arrayOf(store.getCertificate(ALIAS) as X509Certificate)
            override fun getPrivateKey(alias: String?) = store.getKey(ALIAS, null) as PrivateKey
            override fun getClientAliases(type: String?, issuers: Array<out Principal>?) = arrayOf(ALIAS)
            override fun getServerAliases(type: String?, issuers: Array<out Principal>?) = null
            override fun chooseServerAlias(type: String?, issuers: Array<out Principal>?, socket: Socket?) = null
        }
        val trust = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, type: String?) {}
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, type: String?) {}
            override fun getAcceptedIssuers() = emptyArray<X509Certificate>()
        }
        val context = SSLContext.getInstance("TLS").apply { init(arrayOf(keys), arrayOf(trust), null) }
        val plain = Socket()
        try {
            plain.connect(InetSocketAddress(ip, port), 4000)
            plain.soTimeout = 10000
            return (context.socketFactory.createSocket(plain, ip, port, true) as SSLSocket).apply { startHandshake() }
        } catch (e: Exception) {
            plain.close()
            throw e
        }
    }
}
