package com.meloberry.android.data.source.remote

import okhttp3.OkHttpClient
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

object PinnedTlsCertificateVerifier {
    @Throws(CertificateException::class)
    fun verify(chain: Array<out X509Certificate>?, expectedFingerprintSha256: String) {
        if (chain.isNullOrEmpty()) {
            throw CertificateException("Server presented an empty TLS certificate chain.")
        }
        val normalizedExpected = expectedFingerprintSha256.trim().lowercase()
        if (normalizedExpected.length != 64) {
            throw CertificateException("Pinned certificate SHA-256 fingerprint must be 64 hex characters.")
        }
        val leafDer = chain[0].encoded
        val actualFp = MessageDigest.getInstance("SHA-256")
            .digest(leafDer)
            .joinToString("") { "%02x".format(it) }

        val match = MessageDigest.isEqual(
            actualFp.toByteArray(Charsets.UTF_8),
            normalizedExpected.toByteArray(Charsets.UTF_8)
        )
        if (!match) {
            throw CertificateException(
                "Desktop TLS certificate fingerprint mismatch! Expected $normalizedExpected but got $actualFp."
            )
        }
    }
}

object PinnedTlsOkHttpFactory {
    private const val MAX_CACHED_CLIENTS = 4

    private data class ClientCacheKey(
        val normalizedFingerprint: String,
        val bearerToken: String?
    )

    private val sharedBaseClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()

    private val clientCache = object : LinkedHashMap<ClientCacheKey, OkHttpClient>(MAX_CACHED_CLIENTS, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<ClientCacheKey, OkHttpClient>?): Boolean =
            size > MAX_CACHED_CLIENTS
    }

    internal fun clearCacheForTesting() {
        synchronized(clientCache) {
            clientCache.clear()
        }
    }

    fun createPinnedClient(
        expectedFingerprintSha256: String,
        bearerToken: String? = null
    ): OkHttpClient {
        val normalizedFp = expectedFingerprintSha256.trim().lowercase()
        val normalizedToken = bearerToken?.trim()?.takeIf { it.isNotEmpty() }
        val key = ClientCacheKey(normalizedFp, normalizedToken)

        synchronized(clientCache) {
            clientCache[key]?.let { return it }
        }

        val trustManager = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit

            @Throws(CertificateException::class)
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                PinnedTlsCertificateVerifier.verify(chain, normalizedFp)
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }

        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf<TrustManager>(trustManager), SecureRandom())
        }

        val builder = sharedBaseClient.newBuilder()
            .sslSocketFactory(sslContext.socketFactory, trustManager)
            // Security is strictly enforced via the QR-pinned leaf cert SHA-256 fingerprint, allowing dynamic LAN IPs.
            .hostnameVerifier(HostnameVerifier { _, _ -> true })

        if (normalizedToken != null) {
            builder.addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("Authorization", "Bearer $normalizedToken")
                    .build()
                chain.proceed(req)
            }
        }

        val built = builder.build()
        return synchronized(clientCache) {
            clientCache.getOrPut(key) { built }
        }
    }
}
