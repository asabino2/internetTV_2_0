package com.retrotv.directiptv.player

import android.net.Uri
import com.retrotv.directiptv.i18n.AppStrings
import com.retrotv.directiptv.model.MetadataEntryStats
import com.retrotv.directiptv.model.ServerStatsInfo
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.net.InetAddress
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Passively captures HTTP server response banners, remote socket IP, protocol/status line,
 * TLS details, and inferred OS directly from ExoPlayer's OkHttp network traffic, and
 * asynchronously enriches public IPs with GeoIP location (City, State, Country) & ISP info.
 */
class ServerInspector(
    baseHttpClient: OkHttpClient,
    private val onInfoUpdated: () -> Unit,
) {
    private data class GeoLookupResult(
        val location: String,
        val isp: String,
        val org: String,
        val asn: String,
    )

    private val lock = Any()
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "ServerInspector").apply { isDaemon = true }
    }
    private val geoCache = ConcurrentHashMap<String, GeoLookupResult>()
    private val geoInFlight = ConcurrentHashMap.newKeySet<String>()

    private val geoHttpClient: OkHttpClient = baseHttpClient.newBuilder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var sessionId: Long = 0L

    private var serverName: String = ""
    private var operatingSystem: String = ""
    private var ipAddress: String = ""
    private var hostAndPort: String = ""
    private var isLocalNetwork: Boolean = false
    private var location: String = ""
    private var isp: String = ""
    private var org: String = ""
    private var asn: String = ""
    private var httpStatusLine: String = ""
    private var tlsInfo: String = ""
    private val bannerHeaders = LinkedHashMap<String, String>()

    /**
     * OkHttp NetworkInterceptor attached to ExoPlayer's playback OkHttpClient.
     * Captures the real connected server IP and full HTTP response banner without adding extra requests.
     */
    val networkInterceptor = Interceptor { chain ->
        val capturedSession = sessionId
        val request = chain.request()
        val response = chain.proceed(request)
        runCatching {
            captureFromNetworkResponse(capturedSession, chain.connection(), response)
        }
        response
    }

    fun resetForChannel(streamUrl: String) {
        val newSession: Long
        val parsedHost: String?
        val parsedPort: Int
        synchronized(lock) {
            sessionId++
            newSession = sessionId
            serverName = ""
            operatingSystem = ""
            ipAddress = ""
            hostAndPort = ""
            isLocalNetwork = false
            location = ""
            isp = ""
            org = ""
            asn = ""
            httpStatusLine = ""
            tlsInfo = ""
            bannerHeaders.clear()

            val uri = runCatching { Uri.parse(streamUrl) }.getOrNull()
            parsedHost = uri?.host?.trim()?.takeIf { it.isNotEmpty() }
            parsedPort = uri?.port ?: -1
            if (parsedHost != null) {
                hostAndPort = if (parsedPort > 0) "$parsedHost:$parsedPort" else parsedHost
                if (isLiteralIp(parsedHost)) {
                    ipAddress = parsedHost
                    isLocalNetwork = isPrivateOrLocalIp(parsedHost)
                }
            }
        }

        if (parsedHost != null) {
            scheduleDnsAndGeoEnrichment(newSession, parsedHost)
        }
    }

    fun clear() {
        synchronized(lock) {
            sessionId++
            serverName = ""
            operatingSystem = ""
            ipAddress = ""
            hostAndPort = ""
            isLocalNetwork = false
            location = ""
            isp = ""
            org = ""
            asn = ""
            httpStatusLine = ""
            tlsInfo = ""
            bannerHeaders.clear()
        }
    }

    fun release() {
        clear()
        runCatching { executor.shutdownNow() }
    }

    fun buildSnapshot(strings: AppStrings): ServerStatsInfo {
        synchronized(lock) {
            val resolvedLocation = when {
                isLocalNetwork -> strings.statsServerLocalNetwork
                location.isNotBlank() -> location
                else -> ""
            }
            val headersList = mutableListOf<MetadataEntryStats>()
            if (httpStatusLine.isNotBlank()) {
                headersList.add(MetadataEntryStats("HTTP", httpStatusLine))
            }
            if (hostAndPort.isNotBlank()) {
                headersList.add(MetadataEntryStats("Host", hostAndPort))
            }
            if (tlsInfo.isNotBlank()) {
                headersList.add(MetadataEntryStats("TLS", tlsInfo))
            }
            if (isp.isNotBlank()) {
                headersList.add(MetadataEntryStats("ISP", isp))
            }
            if (org.isNotBlank() && !org.equals(isp, ignoreCase = true)) {
                headersList.add(MetadataEntryStats("Org", org))
            }
            if (asn.isNotBlank()) {
                headersList.add(MetadataEntryStats("ASN", asn))
            }
            bannerHeaders.forEach { (k, v) ->
                headersList.add(MetadataEntryStats(k, v))
            }

            return ServerStatsInfo(
                serverName = serverName,
                operatingSystem = operatingSystem,
                ipAddress = ipAddress,
                hostAndPort = hostAndPort,
                location = resolvedLocation,
                isp = isp,
                httpStatusLine = httpStatusLine,
                tlsInfo = tlsInfo,
                bannerHeaders = headersList,
            )
        }
    }

    private fun captureFromNetworkResponse(
        capturedSession: Long,
        connection: okhttp3.Connection?,
        response: Response,
    ) {
        val remoteAddr = connection?.socket()?.inetAddress?.hostAddress?.trim().orEmpty()
        val reqUrl = response.request.url
        val urlHostPort = if (reqUrl.port != 80 && reqUrl.port != 443) {
            "${reqUrl.host}:${reqUrl.port}"
        } else {
            reqUrl.host
        }

        val protoStr = when (response.protocol) {
            Protocol.HTTP_1_0 -> "HTTP/1.0"
            Protocol.HTTP_1_1 -> "HTTP/1.1"
            Protocol.HTTP_2 -> "HTTP/2"
            Protocol.QUIC -> "HTTP/3"
            else -> response.protocol.toString().uppercase(Locale.US)
        }
        val statusMsg = response.message.trim()
        val statusLine = if (statusMsg.isNotEmpty()) {
            "$protoStr ${response.code} $statusMsg"
        } else {
            "$protoStr ${response.code}"
        }

        val tls = response.handshake?.let { hs ->
            "${hs.tlsVersion.javaName} (${hs.cipherSuite.javaName})"
        }.orEmpty()

        val rawHeaders = LinkedHashMap<String, String>()
        val headers = response.headers
        for (i in 0 until headers.size) {
            val name = headers.name(i)
            val lower = name.lowercase(Locale.US)
            if (lower == "set-cookie" || lower == "authorization" || lower == "proxy-authorization") continue
            val value = headers.value(i).trim()
            if (value.isNotEmpty() && rawHeaders.size < 32) {
                rawHeaders[name] = value
            }
        }

        val headerServer = headers["Server"]?.trim()?.takeIf { it.isNotEmpty() }
            ?: headers["icy-server"]?.trim()?.takeIf { it.isNotEmpty() }
            ?: headers["X-Powered-By"]?.trim()?.takeIf { it.isNotEmpty() }
            ?: headers["Via"]?.trim()?.takeIf { it.isNotEmpty() }
            ?: headers["X-Served-By"]?.trim()?.takeIf { it.isNotEmpty() }
            ?: ""

        val detectedOs = inferOperatingSystem(headerServer, rawHeaders)

        var ipToLookup: String? = null
        var changed = false

        synchronized(lock) {
            if (capturedSession != sessionId) return

            if (statusLine.isNotBlank() && httpStatusLine != statusLine) {
                httpStatusLine = statusLine
                changed = true
            }
            if (urlHostPort.isNotBlank() && hostAndPort != urlHostPort) {
                hostAndPort = urlHostPort
                changed = true
            }
            if (tls.isNotBlank() && tlsInfo != tls) {
                tlsInfo = tls
                changed = true
            }
            if (headerServer.isNotBlank() && (serverName.isBlank() || headers["Server"] != null)) {
                if (serverName != headerServer) {
                    serverName = headerServer
                    changed = true
                }
            }
            if (detectedOs.isNotBlank() && operatingSystem != detectedOs) {
                operatingSystem = detectedOs
                changed = true
            }
            if (remoteAddr.isNotBlank() && ipAddress != remoteAddr) {
                ipAddress = remoteAddr
                isLocalNetwork = isPrivateOrLocalIp(remoteAddr)
                changed = true
                if (!isLocalNetwork) {
                    ipToLookup = remoteAddr
                }
            } else if (remoteAddr.isNotBlank() && !isLocalNetwork && location.isBlank()) {
                ipToLookup = remoteAddr
            }

            // Merge response banner headers (keep most informative latest stream response)
            if (rawHeaders.isNotEmpty()) {
                for ((k, v) in rawHeaders) {
                    if (bannerHeaders[k] != v && bannerHeaders.size < 32) {
                        bannerHeaders[k] = v
                        changed = true
                    }
                }
            }
        }

        if (ipToLookup != null) {
            scheduleGeoLookup(capturedSession, ipToLookup!!)
        }
        if (changed) {
            onInfoUpdated()
        }
    }

    private fun scheduleDnsAndGeoEnrichment(capturedSession: Long, host: String) {
        if (executor.isShutdown) return
        runCatching {
            executor.execute {
                if (capturedSession != sessionId) return@execute
                val resolvedIp = runCatching {
                    InetAddress.getByName(host).hostAddress?.trim().orEmpty()
                }.getOrDefault("")

                if (resolvedIp.isEmpty()) return@execute

                val isLocal = isPrivateOrLocalIp(resolvedIp)
                var changed = false
                synchronized(lock) {
                    if (capturedSession != sessionId) return@execute
                    if (ipAddress.isBlank()) {
                        ipAddress = resolvedIp
                        isLocalNetwork = isLocal
                        changed = true
                    }
                }
                if (changed) {
                    onInfoUpdated()
                }
                if (!isLocal) {
                    performGeoLookupSync(capturedSession, resolvedIp)
                }
            }
        }
    }

    private fun scheduleGeoLookup(capturedSession: Long, ip: String) {
        if (executor.isShutdown) return
        val cached = geoCache[ip]
        if (cached != null) {
            applyGeoResult(capturedSession, ip, cached)
            return
        }
        if (!geoInFlight.add(ip)) return
        runCatching {
            executor.execute {
                try {
                    performGeoLookupSync(capturedSession, ip)
                } finally {
                    geoInFlight.remove(ip)
                }
            }
        }.onFailure {
            geoInFlight.remove(ip)
        }
    }

    private fun performGeoLookupSync(capturedSession: Long, ip: String) {
        if (capturedSession != sessionId) return
        geoCache[ip]?.let { cached ->
            applyGeoResult(capturedSession, ip, cached)
            return
        }

        val result = fetchFromIpApi(ip) ?: fetchFromIpWhoIs(ip) ?: return
        geoCache[ip] = result
        applyGeoResult(capturedSession, ip, result)
    }

    private fun applyGeoResult(capturedSession: Long, ip: String, result: GeoLookupResult) {
        var changed = false
        synchronized(lock) {
            if (capturedSession != sessionId) return
            if (ipAddress.isNotBlank() && ipAddress != ip) return
            if (result.location.isNotBlank() && location != result.location) {
                location = result.location
                changed = true
            }
            if (result.isp.isNotBlank() && isp != result.isp) {
                isp = result.isp
                changed = true
            }
            if (result.org.isNotBlank() && org != result.org) {
                org = result.org
                changed = true
            }
            if (result.asn.isNotBlank() && asn != result.asn) {
                asn = result.asn
                changed = true
            }
        }
        if (changed) {
            onInfoUpdated()
        }
    }

    private fun fetchFromIpApi(ip: String): GeoLookupResult? = runCatching {
        val req = Request.Builder()
            .url("http://ip-api.com/json/$ip?fields=status,country,regionName,city,isp,org,as")
            .header("User-Agent", "InternetTVNeo/0.1.1")
            .build()
        geoHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            val body = resp.body?.string() ?: return@runCatching null
            val json = JSONObject(body)
            if (json.optString("status") != "success") return@runCatching null
            val city = json.optString("city").trim()
            val region = json.optString("regionName").trim()
            val country = json.optString("country").trim()
            val loc = listOf(city, region, country).filter { it.isNotEmpty() }.distinct().joinToString(", ")
            GeoLookupResult(
                location = loc,
                isp = json.optString("isp").trim(),
                org = json.optString("org").trim(),
                asn = json.optString("as").trim(),
            )
        }
    }.getOrNull()

    private fun fetchFromIpWhoIs(ip: String): GeoLookupResult? = runCatching {
        val req = Request.Builder()
            .url("https://ipwho.is/$ip")
            .header("User-Agent", "InternetTVNeo/0.1.1")
            .build()
        geoHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            val body = resp.body?.string() ?: return@runCatching null
            val json = JSONObject(body)
            if (!json.optBoolean("success", false)) return@runCatching null
            val city = json.optString("city").trim()
            val region = json.optString("region").trim()
            val country = json.optString("country").trim()
            val loc = listOf(city, region, country).filter { it.isNotEmpty() }.distinct().joinToString(", ")
            val conn = json.optJSONObject("connection")
            GeoLookupResult(
                location = loc,
                isp = conn?.optString("isp")?.trim().orEmpty(),
                org = conn?.optString("org")?.trim().orEmpty(),
                asn = conn?.optInt("asn", 0)?.takeIf { it > 0 }?.let { "AS$it" }.orEmpty(),
            )
        }
    }.getOrNull()

    companion object {
        fun inferOperatingSystem(serverHeader: String, headers: Map<String, String>): String {
            val combined = buildString {
                append(serverHeader)
                headers["X-Powered-By"]?.let { append(" ").append(it) }
                headers["Via"]?.let { append(" ").append(it) }
                headers["X-Server"]?.let { append(" ").append(it) }
                headers["X-OS"]?.let { append(" ").append(it) }
            }
            val lower = combined.lowercase(Locale.US)
            return when {
                lower.contains("ubuntu") -> "Linux (Ubuntu)"
                lower.contains("debian") -> "Linux (Debian)"
                lower.contains("centos") -> "Linux (CentOS)"
                lower.contains("red hat") || lower.contains("rhel") -> "Linux (Red Hat)"
                lower.contains("fedora") -> "Linux (Fedora)"
                lower.contains("alpine") -> "Linux (Alpine)"
                lower.contains("suse") -> "Linux (SUSE)"
                lower.contains("arch") -> "Linux (Arch Linux)"
                lower.contains("raspbian") -> "Linux (Raspberry Pi OS)"
                lower.contains("freebsd") -> "FreeBSD"
                lower.contains("openbsd") -> "OpenBSD"
                lower.contains("netbsd") -> "NetBSD"
                lower.contains("win64") || lower.contains("win32") || lower.contains("windows") ||
                    lower.contains("microsoft-iis") || lower.contains("asp.net") -> "Windows Server"
                lower.contains("darwin") || lower.contains("macos") -> "macOS / Darwin"
                lower.contains("sunos") || lower.contains("solaris") -> "Solaris / SunOS"
                lower.contains("tvheadend") -> "Linux (TVHeadend)"
                lower.contains("linux") -> "Linux"
                lower.contains("unix") -> "Unix"
                lower.contains("flussonic") -> "Linux (Flussonic)"
                lower.contains("nimble") -> "Linux (Nimble Streamer)"
                lower.contains("xtream") -> "Linux (Xtream)"
                lower.contains("cloudflare") || lower.contains("akamai") ||
                    lower.contains("cloudfront") || lower.contains("fastly") -> "Linux / Edge CDN"
                else -> ""
            }
        }

        fun isPrivateOrLocalIp(ip: String): Boolean {
            val clean = ip.trim().removeSurrounding("[", "]")
            if (clean.isEmpty()) return false
            // Fast string check for RFC1918 & IPv6 ULA/loopback
            if (clean.startsWith("10.") ||
                clean.startsWith("127.") ||
                clean.startsWith("192.168.") ||
                clean.startsWith("169.254.") ||
                clean == "::1" ||
                clean.startsWith("fc", ignoreCase = true) ||
                clean.startsWith("fd", ignoreCase = true) ||
                clean.startsWith("fe80:", ignoreCase = true)
            ) {
                return true
            }
            if (clean.startsWith("172.")) {
                val second = clean.split('.').getOrNull(1)?.toIntOrNull()
                if (second != null && second in 16..31) return true
            }
            return runCatching {
                val addr = InetAddress.getByName(clean)
                addr.isSiteLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress
            }.getOrDefault(false)
        }

        private fun isLiteralIp(host: String): Boolean {
            val h = host.removeSurrounding("[", "]")
            if (h.contains(':')) return true // IPv6 literal
            val parts = h.split('.')
            return parts.size == 4 && parts.all { p -> p.toIntOrNull()?.let { it in 0..255 } == true }
        }
    }
}
