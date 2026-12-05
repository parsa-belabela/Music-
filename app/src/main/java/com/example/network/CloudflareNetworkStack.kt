package com.example.network

import android.net.Uri
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Resilient Cloudflare & Non-VPN Networking Stack:
 * - Filters out poisoned/bogon ISP DNS answers (e.g. 10.10.34.x, 10.x, 0.0.0.0, loopback)
 * - Prioritizes IPv4 over IPv6 to eliminate IPv6 blackhole hangs on mobile/ADSL networks
 * - Falls back seamlessly to DNS-over-HTTPS (1.1.1.1 / 1.0.0.1 / dns.google / dns.quad9.net)
 * - Provides shared HTTP/2 OkHttp clients for ExoPlayer streaming, catalog API, downloads, and Coil covers
 */
object CloudflareNetworkStack {
    private const val TAG = "CloudflareNetStack"
    const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private data class CachedDnsEntry(
        val addresses: List<InetAddress>,
        val expiresAtMs: Long
    )

    private val dnsCache = ConcurrentHashMap<String, CachedDnsEntry>()
    private const val DNS_CACHE_TTL_MS = 5 * 60 * 1000L

    // Dedicated lightweight client for DoH resolution using direct IP endpoints (no recursion)
    private val dohClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(3500, TimeUnit.MILLISECONDS)
            .readTimeout(3500, TimeUnit.MILLISECONDS)
            .writeTimeout(3500, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    private fun isPoisonedOrInvalidIp(addr: InetAddress): Boolean {
        val bytes = addr.address
        val host = addr.hostAddress ?: return true
        if (addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress || addr.isMulticastAddress) {
            return true
        }
        // Check IPv4 private / Iranian ISP DPI sinkhole ranges (10.10.34.34-36, 10.x.x.x, 192.168.x.x, 172.16-31.x.x)
        if (bytes.size == 4) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 10) return true
            if (b0 == 0 || b0 == 127) return true
            if (b0 == 192 && b1 == 168) return true
            if (b0 == 172 && b1 in 16..31) return true
            if (b0 == 169 && b1 == 254) return true
            if (b0 == 100 && b1 in 64..127) return true
        }
        if (host.startsWith("10.10.34.") || host == "::1" || host == "::") {
            return true
        }
        return false
    }

    private fun isCloudflareWorkerHost(hostname: String): Boolean {
        val lower = hostname.lowercase()
        return lower.endsWith(".workers.dev") ||
            lower.endsWith(".pages.dev") ||
            lower.contains("cloudflare")
    }

    private fun resolveViaDoh(hostname: String): List<InetAddress> {
        val encoded = try {
            URLEncoder.encode(hostname, "UTF-8")
        } catch (_: Exception) {
            hostname
        }
        val dohEndpoints = listOf(
            "https://1.1.1.1/dns-query?name=$encoded&type=A",
            "https://1.0.0.1/dns-query?name=$encoded&type=A",
            "https://dns.quad9.net:5053/dns-query?name=$encoded&type=A",
            "https://dns.google/resolve?name=$encoded&type=A"
        )
        for (url in dohEndpoints) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/dns-json")
                    .header("User-Agent", BROWSER_USER_AGENT)
                    .get()
                    .build()
                dohClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val body = resp.body?.string().orEmpty()
                    if (body.isBlank()) return@use
                    val json = JSONObject(body)
                    val answers = json.optJSONArray("Answer") ?: return@use
                    val resolved = mutableListOf<InetAddress>()
                    for (i in 0 until answers.length()) {
                        val item = answers.optJSONObject(i) ?: continue
                        if (item.optInt("type", -1) != 1) continue // Type A (IPv4)
                        val ip = item.optString("data", "").trim()
                        if (ip.isBlank()) continue
                        try {
                            val addr = InetAddress.getByName(ip)
                            if (!isPoisonedOrInvalidIp(addr)) {
                                resolved.add(addr)
                            }
                        } catch (_: Exception) {}
                    }
                    if (resolved.isNotEmpty()) {
                        return resolved
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "DoH endpoint failed ($url): ${e.message}")
            }
        }
        return emptyList()
    }

    val resilientDns: Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val now = System.currentTimeMillis()
            val cached = dnsCache[hostname]
            if (cached != null && cached.expiresAtMs > now && cached.addresses.isNotEmpty()) {
                return cached.addresses
            }

            // 1. Try System DNS first, filter out poisoned/bogon IPs, and put IPv4 ahead of IPv6
            val systemClean = try {
                val raw = Dns.SYSTEM.lookup(hostname)
                val clean = raw.filter { !isPoisonedOrInvalidIp(it) }
                val ipv4 = clean.filterIsInstance<Inet4Address>()
                val others = clean.filter { it !is Inet4Address }
                // Prefer IPv4 strictly when available to prevent IPv6 timeouts on Iranian ISPs
                if (ipv4.isNotEmpty()) ipv4 + others else clean
            } catch (_: Exception) {
                emptyList()
            }

            if (systemClean.isNotEmpty()) {
                dnsCache[hostname] = CachedDnsEntry(systemClean, now + DNS_CACHE_TTL_MS)
                return systemClean
            }

            // 2. System DNS returned poisoned IPs or failed -> resolve clean IPv4 via DoH
            val dohResolved = resolveViaDoh(hostname)
            if (dohResolved.isNotEmpty()) {
                dnsCache[hostname] = CachedDnsEntry(dohResolved, now + DNS_CACHE_TTL_MS)
                return dohResolved
            }

            // 3. Last-resort fallback for Cloudflare Worker hosts if both system DNS & DoH are temporarily unreachable
            if (isCloudflareWorkerHost(hostname)) {
                val fallbackAnycast = listOf("104.21.32.1", "172.67.160.1", "104.18.32.7").mapNotNull { ip ->
                    try {
                        InetAddress.getByName(ip)
                    } catch (_: Exception) {
                        null
                    }
                }
                if (fallbackAnycast.isNotEmpty()) {
                    return fallbackAnycast
                }
            }

            throw UnknownHostException("Unable to resolve host $hostname")
        }
    }

    /**
     * Shared OkHttpClient tuned for ExoPlayer audio streaming & large audio downloads.
     * Supports HTTP/2 + HTTP/1.1, clean browser headers, connection pooling, and resilient DNS.
     */
    val streamingClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(resilientDns)
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .connectionPool(ConnectionPool(6, 5, TimeUnit.MINUTES))
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    /**
     * Shared OkHttpClient for Cloudflare Worker catalog / search / metadata JSON APIs.
     */
    val apiClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(resilientDns)
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .connectionPool(ConnectionPool(6, 3, TimeUnit.MINUTES))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    /**
     * Shared OkHttpClient for Coil cover & artist image loading.
     * Negotiates WebP over the wire for minimal bandwidth with crisp visual quality.
     */
    val imageClient: OkHttpClient by lazy {
        val dispatcher = Dispatcher().apply {
            maxRequests = 12
            maxRequestsPerHost = 6
        }
        OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .dns(resilientDns)
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .connectionPool(ConnectionPool(8, 3, TimeUnit.MINUTES))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                val original = chain.request()
                val reqBuilder = original.newBuilder()
                if (original.header("Accept").isNullOrBlank()) {
                    reqBuilder.header("Accept", "image/webp,image/avif,image/*;q=0.8")
                }
                if (original.header("User-Agent").isNullOrBlank()) {
                    reqBuilder.header("User-Agent", BROWSER_USER_AGENT)
                }
                chain.proceed(reqBuilder.build())
            }
            .build()
    }

    /**
     * Short-timeout client for optional external services (e.g., lrclib.net) so they NEVER stall playback.
     */
    val auxiliaryClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(resilientDns)
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .followRedirects(true)
            .retryOnConnectionFailure(false)
            .build()
    }

    @UnstableApi
    fun createExoPlayerDataSourceFactory(): DataSource.Factory {
        return DataSource.Factory {
            OkHttpAudioDataSource(streamingClient)
        }
    }
}

/**
 * Custom Media3 OkHttp-backed DataSource using [CloudflareNetworkStack.streamingClient].
 * Avoids Android's legacy HttpURLConnection (DefaultHttpDataSource) limitations and
 * brings HTTP/2 multiplexing, IPv4-first / anti-DNS-poisoning DoH resolution, and exact byte-range streaming.
 */
@UnstableApi
class OkHttpAudioDataSource(
    private val client: OkHttpClient
) : BaseDataSource(/* isNetwork = */ true) {

    private var currentDataSpec: DataSpec? = null
    private var currentResponse: Response? = null
    private var responseByteStream: InputStream? = null
    private var opened = false
    private var bytesToRead: Long = C.LENGTH_UNSET.toLong()
    private var bytesRead: Long = 0L

    override fun open(dataSpec: DataSpec): Long {
        currentDataSpec = dataSpec
        bytesRead = 0L
        bytesToRead = C.LENGTH_UNSET.toLong()
        transferInitializing(dataSpec)

        val requestBuilder = Request.Builder()
            .url(dataSpec.uri.toString())
            .header("User-Agent", CloudflareNetworkStack.BROWSER_USER_AGENT)
            .header("Accept", "audio/mpeg, audio/*;q=0.9, */*;q=0.8")
            .header("Accept-Encoding", "identity")
            .header("Connection", "keep-alive")

        // Apply any custom request headers from DataSpec
        for ((k, v) in dataSpec.httpRequestHeaders) {
            requestBuilder.header(k, v)
        }

        // Byte-range header for seeking / progressive streaming
        val position = dataSpec.position
        val length = dataSpec.length
        if (position != 0L || length != C.LENGTH_UNSET.toLong()) {
            val rangeHeader = buildString {
                append("bytes=")
                append(position)
                append("-")
                if (length != C.LENGTH_UNSET.toLong()) {
                    append(position + length - 1L)
                }
            }
            requestBuilder.header("Range", rangeHeader)
        }

        val response = try {
            client.newCall(requestBuilder.build()).execute()
        } catch (e: IOException) {
            throw HttpDataSource.HttpDataSourceException.createForIOException(
                e,
                dataSpec,
                HttpDataSource.HttpDataSourceException.TYPE_OPEN
            )
        }

        currentResponse = response
        val code = response.code
        if (!response.isSuccessful) {
            val headers = response.headers.toMultimap()
            closeConnectionQuietly()
            throw HttpDataSource.InvalidResponseCodeException(
                code,
                response.message,
                null,
                headers,
                dataSpec,
                ByteArray(0)
            )
        }

        val body = response.body ?: run {
            closeConnectionQuietly()
            throw HttpDataSource.HttpDataSourceException(
                "Empty response body",
                dataSpec,
                PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                HttpDataSource.HttpDataSourceException.TYPE_OPEN
            )
        }

        val contentLength = body.contentLength()
        bytesToRead = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            contentLength != -1L -> contentLength
            else -> C.LENGTH_UNSET.toLong()
        }

        responseByteStream = body.byteStream()
        opened = true
        transferStarted(dataSpec)
        return bytesToRead
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesToRead != C.LENGTH_UNSET.toLong()) {
            val bytesRemaining = bytesToRead - bytesRead
            if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
            val toRead = minOf(length.toLong(), bytesRemaining).toInt()
            return readInternal(buffer, offset, toRead)
        }
        return readInternal(buffer, offset, length)
    }

    private fun readInternal(buffer: ByteArray, offset: Int, readLength: Int): Int {
        val stream = responseByteStream ?: return C.RESULT_END_OF_INPUT
        return try {
            val read = stream.read(buffer, offset, readLength)
            if (read == -1) {
                C.RESULT_END_OF_INPUT
            } else {
                bytesRead += read
                bytesTransferred(read)
                read
            }
        } catch (e: IOException) {
            val spec = currentDataSpec
            if (spec != null) {
                throw HttpDataSource.HttpDataSourceException.createForIOException(
                    e,
                    spec,
                    HttpDataSource.HttpDataSourceException.TYPE_READ
                )
            } else {
                throw e
            }
        }
    }

    override fun getUri(): Uri? {
        return currentResponse?.request?.url?.toString()?.let { Uri.parse(it) } ?: currentDataSpec?.uri
    }

    override fun getResponseHeaders(): Map<String, List<String>> {
        return currentResponse?.headers?.toMultimap() ?: emptyMap()
    }

    override fun close() {
        if (opened) {
            opened = false
            transferEnded()
        }
        closeConnectionQuietly()
        currentDataSpec = null
    }

    private fun closeConnectionQuietly() {
        try {
            responseByteStream?.close()
        } catch (_: Exception) {}
        responseByteStream = null
        try {
            currentResponse?.close()
        } catch (_: Exception) {}
        currentResponse = null
    }
}
