package com.example.security

import okhttp3.ConnectionSpec
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.TlsVersion
import java.util.concurrent.TimeUnit

/**
 * Hardened HTTP client enforcing HTTPS + TLS 1.3 (with TLS 1.2 fallback for GAS CDN)
 * and HMAC-SHA256 request signing (X-Signature) to prevent MITM or proxy tampering.
 */
object SecurityNetworkClient {

    private const val DEFAULT_HMAC_KEY_SEED = "HSSE.Tech-AntiTamper-HMAC-v1-2025"
    val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    private val tlsSpec: ConnectionSpec = ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS)
        .tlsVersions(TlsVersion.TLS_1_3, TlsVersion.TLS_1_2)
        .build()

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionSpecs(listOf(tlsSpec))
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(35, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val req = chain.request()
                if (!req.url.isHttps) {
                    throw SecurityException("Cleartext HTTP blocked: TLS 1.3 HTTPS wajib digunakan (${req.url}).")
                }
                chain.proceed(req)
            }
            .build()
    }

    fun isValidHttpsUrl(url: String): Boolean {
        return url.trim().startsWith("https://", ignoreCase = true)
    }

    fun requireHttpsUrl(url: String): String {
        val clean = url.trim()
        if (!isValidHttpsUrl(clean)) {
            throw IllegalArgumentException("Hanya endpoint HTTPS (TLS 1.3) yang diizinkan. HTTP cleartext ditolak.")
        }
        return clean
    }

    fun computeRequestSignature(
        payload: String,
        timestampMs: Long,
        hmacSecret: String = DEFAULT_HMAC_KEY_SEED
    ): String {
        val effectiveSecret = hmacSecret.ifBlank { DEFAULT_HMAC_KEY_SEED }
        return AntiTamperCrypto.hmacSha256Hex(effectiveSecret, "$timestampMs.$payload")
    }

    fun buildSignedPostRequest(
        url: String,
        jsonBody: String,
        deviceId: String = "",
        hmacSecret: String = DEFAULT_HMAC_KEY_SEED,
        extraHeaders: Map<String, String> = emptyMap()
    ): Request {
        val safeUrl = requireHttpsUrl(url)
        val ts = System.currentTimeMillis()
        val sig = computeRequestSignature(jsonBody, ts, hmacSecret)
        val builder = Request.Builder()
            .url(safeUrl)
            .post(jsonBody.toRequestBody(JSON_MEDIA))
            .header("X-Signature", sig)
            .header("X-Request-Timestamp", ts.toString())
            .header("X-Integrity-Version", "anti-tamper-v1")
        if (deviceId.isNotBlank()) {
            builder.header("X-Device-Id", deviceId)
        }
        extraHeaders.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) builder.header(k, v)
        }
        return builder.build()
    }

    fun buildSignedPutRequest(
        url: String,
        jsonBody: String,
        hmacSecret: String = DEFAULT_HMAC_KEY_SEED
    ): Request {
        val safeUrl = requireHttpsUrl(url)
        val ts = System.currentTimeMillis()
        val sig = computeRequestSignature(jsonBody, ts, hmacSecret)
        return Request.Builder()
            .url(safeUrl)
            .put(jsonBody.toRequestBody(JSON_MEDIA))
            .header("X-Signature", sig)
            .header("X-Request-Timestamp", ts.toString())
            .build()
    }
}
