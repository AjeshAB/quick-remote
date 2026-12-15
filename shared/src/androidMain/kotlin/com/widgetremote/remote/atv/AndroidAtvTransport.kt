package com.widgetremote.remote.atv

import android.annotation.SuppressLint
import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import com.widgetremote.util.Sha256
import com.widgetremote.util.toHex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.EOFException
import java.math.BigInteger
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.util.Calendar
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509KeyManager
import javax.net.ssl.X509TrustManager
import javax.security.auth.x500.X500Principal
import kotlin.coroutines.resume

/**
 * Android TVs over TLS. The phone's certificate is an RSA key made once in the AndroidKeyStore, which also signs a
 * self-signed certificate for it; the private key never leaves the KeyStore. The TV's certificate is self-signed
 * too, so it is accepted on first contact (pairing) and pinned by its key's fingerprint after that.
 */
class AndroidAtvTransport(context: Context) : AtvTransport {
    private val app = context.applicationContext

    override val clientName: String = "WidgetRemote · ${Build.MODEL}"

    override val clientKey: RsaPublicKey get() = (certificate().publicKey as RSAPublicKey).toKey()

    override suspend fun discover(): List<TvAddress> = discover(app)

    override suspend fun open(host: String, port: Int, pin: String?, timeoutMs: Int): AtvLink? = withContext(Dispatchers.IO) {
        runCatching {
            certificate() // makes the key on first use, before the handshake asks for it
            val trust = CapturingTrust()
            val ssl = SSLContext.getInstance("TLS").apply { init(arrayOf(KeyStoreKeys()), arrayOf(trust), null) }
            val raw = Socket().apply { connect(InetSocketAddress(host, port), timeoutMs); tcpNoDelay = true }
            val socket = (ssl.socketFactory.createSocket(raw, host, port, true) as SSLSocket).apply {
                soTimeout = timeoutMs
                startHandshake()
                soTimeout = 0 // the TV pings every few seconds; reads wait for them
            }
            val server = trust.server ?: error("no server certificate")
            val link = TlsLink(socket, (server.publicKey as RSAPublicKey).toKey(), fingerprint(server))
            if (pin != null && !pin.equals(link.fingerprint, ignoreCase = true)) {
                link.close()
                Log.w(TAG, "$host:$port is a different device (${link.fingerprint.take(12)}…)")
                return@runCatching null
            }
            link
        }.onFailure { Log.w(TAG, "open $host:$port failed", it) }.getOrNull()
    }

    // ---- the phone's key and certificate, in the AndroidKeyStore ----

    private fun keyStore() = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    @Synchronized private fun certificate(): X509Certificate {
        val ks = keyStore()
        (ks.getCertificate(ALIAS) as? X509Certificate)?.let { return it }
        val start = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }.time
        val end = Calendar.getInstance().apply { add(Calendar.YEAR, 30) }.time
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, KEYSTORE).apply {
            initialize(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_DECRYPT)
                    .setKeySize(2048)
                    .setCertificateSubject(X500Principal("CN=WidgetRemote"))
                    .setCertificateSerialNumber(BigInteger.valueOf(System.currentTimeMillis()))
                    .setCertificateNotBefore(start).setCertificateNotAfter(end)
                    // TLS 1.2 signs a raw digest (NONE) with PKCS#1; TLS 1.3 uses PSS.
                    .setDigests(KeyProperties.DIGEST_NONE, KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA384, KeyProperties.DIGEST_SHA512)
                    .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1, KeyProperties.SIGNATURE_PADDING_RSA_PSS)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE, KeyProperties.ENCRYPTION_PADDING_RSA_PKCS1)
                    .build(),
            )
            generateKeyPair()
        }
        return ks.getCertificate(ALIAS) as X509Certificate
    }

    /** Offers the KeyStore key when the TV asks for a client certificate. */
    private inner class KeyStoreKeys : X509KeyManager {
        override fun chooseClientAlias(keyType: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?) = ALIAS
        override fun getCertificateChain(alias: String?): Array<X509Certificate> = arrayOf(certificate())
        override fun getPrivateKey(alias: String?): PrivateKey {
            certificate()
            return keyStore().getKey(ALIAS, null) as PrivateKey
        }
        override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?) = arrayOf(ALIAS)
        override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?): Array<String>? = null
        override fun chooseServerAlias(keyType: String?, issuers: Array<out Principal>?, socket: Socket?): String? = null
    }

    /** Keeps the TV's self-signed certificate; the fingerprint is checked against the pin after the handshake. */
    @SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
    private class CapturingTrust : X509TrustManager {
        @Volatile var server: X509Certificate? = null
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            server = chain?.firstOrNull() ?: throw java.security.cert.CertificateException("empty chain")
        }
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = throw UnsupportedOperationException()
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    /** Whole messages over the TLS socket, framed by a varint length. */
    private class TlsLink(private val socket: SSLSocket, override val serverKey: RsaPublicKey, override val fingerprint: String) : AtvLink {
        private val input = socket.inputStream
        private val output = socket.outputStream
        private val reader = FrameReader()
        private val buffer = ByteArray(4096)

        override suspend fun send(message: ByteArray) = withContext(Dispatchers.IO) {
            synchronized(output) { output.write(frame(message)); output.flush() }
        }

        override suspend fun receive(): ByteArray = withContext(Dispatchers.IO) {
            while (true) {
                reader.next()?.let { return@withContext it }
                val n = input.read(buffer)
                if (n < 0) throw EOFException("TV closed the connection")
                reader.feed(buffer.copyOf(n))
            }
            @Suppress("UNREACHABLE_CODE") error("unreachable")
        }

        override fun close() { runCatching { socket.close() } }
    }

    companion object {
        private const val TAG = "AtvTransport"
        private const val KEYSTORE = "AndroidKeyStore"
        private const val ALIAS = "widgetremote-atv-client"
        private const val DISCOVERY_MS = 2500L

        fun fingerprint(cert: X509Certificate) = Sha256.digest(cert.publicKey.encoded).toHex()

        private fun RSAPublicKey.toKey() = RsaPublicKey(modulus.toByteArray(), publicExponent.toByteArray())

        /** Browses `_androidtvremote2._tcp` for [DISCOVERY_MS] and resolves each TV, one at a time (older Androids allow one). */
        suspend fun discover(context: Context): List<TvAddress> {
            val nsd = context.getSystemService(NsdManager::class.java) ?: return emptyList()
            val seen = LinkedHashMap<String, NsdServiceInfo>()
            val listener = object : NsdManager.DiscoveryListener {
                override fun onServiceFound(info: NsdServiceInfo) { synchronized(seen) { seen[info.serviceName] = info } }
                override fun onServiceLost(info: NsdServiceInfo) {}
                override fun onDiscoveryStarted(type: String) {}
                override fun onDiscoveryStopped(type: String) {}
                override fun onStartDiscoveryFailed(type: String, code: Int) { Log.w(TAG, "discovery failed $code") }
                override fun onStopDiscoveryFailed(type: String, code: Int) {}
            }
            runCatching { nsd.discoverServices(AtvMessages.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }.onFailure { return emptyList() }
            try { delay(DISCOVERY_MS) } finally { runCatching { nsd.stopServiceDiscovery(listener) } }
            val services = synchronized(seen) { seen.values.toList() }
            return services.mapNotNull { info -> withTimeoutOrNull(2000) { resolve(nsd, info) } }
        }

        @Suppress("DEPRECATION")
        private suspend fun resolve(nsd: NsdManager, info: NsdServiceInfo): TvAddress? = suspendCancellableCoroutine { cont ->
            nsd.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, code: Int) { if (cont.isActive) cont.resume(null) }
                override fun onServiceResolved(info: NsdServiceInfo) {
                    val host = if (Build.VERSION.SDK_INT >= 34) info.hostAddresses.firstOrNull { it is Inet4Address } ?: info.hostAddresses.firstOrNull()
                    else info.host
                    if (cont.isActive) cont.resume(host?.hostAddress?.let { TvAddress(info.serviceName, it, info.port) })
                }
            })
        }
    }
}
