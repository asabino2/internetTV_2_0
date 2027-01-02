package com.retrotv.directiptv.tuner

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.retrotv.directiptv.model.Channel
import com.retrotv.directiptv.model.ScannedTunerChannelRecord
import com.retrotv.directiptv.model.TunerDeviceInfo
import com.retrotv.directiptv.model.TunerFrequencyEntry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Exact binary command ordinals for Martin Marinov / Signalware `AndroidDvbDriver`
 * (`info.martinmarinov.dvbdriver` / `dtvdriver://` protocol used by DVB Televizor & Aerial TV).
 * Order MUST match `info.martinmarinov.dvbservice.Request` enum declaration order.
 */
enum class DvbDriverRequest {
    REQ_PROTOCOL_VERSION,   // 0
    REQ_EXIT,               // 1
    REQ_TUNE,               // 2
    REQ_GET_STATUS,         // 3
    REQ_SET_PIDS,           // 4
    REQ_GET_CAPABILITIES,   // 5
    REQ_DISABLE_PID_FILTER, // 6
}

/**
 * Exact `DeliverySystem` ordinals matching `info.martinmarinov.drivers.DeliverySystem`.
 */
enum class DvbDriverDeliverySystem(val displayName: String) {
    DVBT("DVB-T"),   // 0
    DVBT2("DVB-T2"), // 1
    DVBC("DVB-C"),   // 2
}

data class DvbDriverResponse(
    val requestOrdinal: Int,
    val success: Boolean,
    val payload: LongArray,
)

data class DvbDriverCapabilities(
    val supportedSystems: Set<DvbDriverDeliverySystem>,
    val frequencyMinHz: Long,
    val frequencyMaxHz: Long,
    val frequencyStepHz: Long,
    val vendorId: Int,
    val productId: Int,
)

data class DvbDriverStatus(
    val snr: Long,
    val ber: Long,
    val droppedUsbFps: Long,
    val rfStrengthPercent: Long,
    val hasSignal: Boolean,
    val hasCarrier: Boolean,
    val hasSync: Boolean,
    val hasLock: Boolean,
)

data class InstalledDvbDriverInfo(
    val packageName: String,
    val appLabel: String,
)

sealed class DvbDriverOpenResult {
    data class Success(
        val controlPort: Int,
        val transferPort: Int,
        val deviceName: String,
        val vendorId: Int?,
        val productId: Int?,
    ) : DvbDriverOpenResult()

    data class Error(
        val errorCode: String,
        val message: String,
    ) : DvbDriverOpenResult()

    object Canceled : DvbDriverOpenResult()
}

sealed class DvbDriverConnectOutcome {
    data class Connected(
        val hardwareDeviceName: String,
        val capabilities: DvbDriverCapabilities?,
    ) : DvbDriverConnectOutcome()

    data class Failed(
        val errorCode: String,
        val message: String,
    ) : DvbDriverConnectOutcome()
}

/**
 * Full client for the Android **DVB-T Driver** (`info.martinmarinov.dvbdriver` / `dtvdriver://`),
 * implementing the exact TCP ControlPort + TransferPort binary protocol and providing:
 * - Real RF frequency tuning & MPEG-TS PAT/SDT/NIT/VCT scanning via the external driver.
 * - A local loopback HTTP MPEG-TS bridge (`http://127.0.0.1:<port>/live/<id>.ts`) with
 *   single-program PAT rewriting so Media3 ExoPlayer plays the exact selected DVB service.
 */
class AndroidDvbDriverClient : Closeable {

    private val controlMutex = Mutex()
    private val connectMutex = Mutex()

    @Volatile
    private var controlSocket: Socket? = null
    @Volatile
    private var controlIn: InputStream? = null
    @Volatile
    private var controlOut: OutputStream? = null
    @Volatile
    private var transferSocket: Socket? = null
    @Volatile
    private var transferThread: Thread? = null
    @Volatile
    private var connected: Boolean = false
    @Volatile
    private var protocolCommandCount: Int = 6
    @Volatile
    var connectedHardwareName: String = ""
        private set
    @Volatile
    var capabilities: DvbDriverCapabilities? = null
        private set

    // Active TS chunk subscribers (PSI scanner or HTTP playback client)
    private val tsListeners = CopyOnWriteArrayList<(ByteArray, Int) -> Unit>()

    // Pending ActivityResult handshake deferred
    private val pendingOpenLock = Any()
    private var pendingOpenDeferred: CompletableDeferred<DvbDriverOpenResult>? = null

    // Local loopback HTTP MPEG-TS bridge for live ExoPlayer playback
    private var httpBridge: LocalDvbHttpBridge? = null
    private val streamTokenCounter = AtomicLong(1L)

    fun isConnected(): Boolean = connected && controlSocket?.isClosed == false && transferSocket?.isClosed == false

    fun isAwaitingHandshake(): Boolean = synchronized(pendingOpenLock) {
        pendingOpenDeferred != null
    }

    /**
     * Delivers the result returned by `DeviceChooserActivity` (`dtvdriver://` intent).
     */
    fun deliverActivityResult(resultCode: Int, data: Intent?) {
        val parsed = parseActivityResult(resultCode, data)
        val deferred = synchronized(pendingOpenLock) {
            val d = pendingOpenDeferred
            pendingOpenDeferred = null
            d
        }
        deferred?.complete(parsed)
    }

    /**
     * Ensures an active TCP connection to the installed DVB-T Driver app.
     * If not already connected, invokes [launchDriverIntent] to run `dtvdriver://` and awaits its ports.
     */
    suspend fun ensureConnected(
        launchDriverIntent: () -> Unit,
        timeoutMs: Long = 35_000L,
    ): DvbDriverConnectOutcome = connectMutex.withLock {
        if (isConnected()) {
            return@withLock DvbDriverConnectOutcome.Connected(
                hardwareDeviceName = connectedHardwareName,
                capabilities = capabilities,
            )
        }

        val deferred = CompletableDeferred<DvbDriverOpenResult>()
        synchronized(pendingOpenLock) {
            pendingOpenDeferred?.cancel()
            pendingOpenDeferred = deferred
        }

        withContext(Dispatchers.Main) {
            launchDriverIntent()
        }

        val openResult = withTimeoutOrNull(timeoutMs) { deferred.await() }
            ?: run {
                synchronized(pendingOpenLock) {
                    if (pendingOpenDeferred === deferred) pendingOpenDeferred = null
                }
                return@withLock DvbDriverConnectOutcome.Failed("TIMEOUT", "DVB-T Driver handshake timed out")
            }

        when (openResult) {
            is DvbDriverOpenResult.Canceled -> {
                DvbDriverConnectOutcome.Failed("CANCELED", "DVB-T Driver selection canceled")
            }
            is DvbDriverOpenResult.Error -> {
                DvbDriverConnectOutcome.Failed(openResult.errorCode, openResult.message)
            }
            is DvbDriverOpenResult.Success -> {
                connectToPorts(
                    controlPort = openResult.controlPort,
                    transferPort = openResult.transferPort,
                    deviceName = openResult.deviceName,
                )
            }
        }
    }

    /**
     * Connects to the local IPv4 loopback (`127.0.0.1`) ControlPort and TransferPort provided by AndroidDvbDriver.
     * Matches `info.martinmarinov.dvbservice.tools.InetAddressTools` (`127.0.0.1`) and `DVBTTelevizor` exactly:
     * connects ControlPort first (which triggers `DvbServer` to launch `TransferThread`), then connects TransferPort,
     * and always sends `REQ_EXIT` if initialization fails so `DvbService` releases the USB dongle cleanly.
     */
    internal suspend fun connectToPorts(
        controlPort: Int,
        transferPort: Int,
        deviceName: String,
    ): DvbDriverConnectOutcome = withContext(Dispatchers.IO) {
        disconnectInternal(sendExit = true)
        var ctrl: Socket? = null
        var xfer: Socket? = null
        try {
            val ipv4Loopback = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))

            // 1. Connect ControlPort first (with short retries for service thread handoff)
            ctrl = connectSocketWithRetry(ipv4Loopback, controlPort, attempts = 5, retryDelayMs = 120L)
            ctrl.tcpNoDelay = true
            ctrl.soTimeout = 10_000
            controlSocket = ctrl
            controlIn = ctrl.getInputStream()
            controlOut = ctrl.getOutputStream()

            // 2. Connect TransferPort (DvbServer starts TransferThread right after accepting ControlPort)
            xfer = connectSocketWithRetry(ipv4Loopback, transferPort, attempts = 6, retryDelayMs = 120L)
            xfer.tcpNoDelay = true
            xfer.soTimeout = 3_000
            transferSocket = xfer
            connectedHardwareName = deviceName
            connected = true

            startTransferReaderThread(xfer)

            // 3. Query protocol version & command count
            val protoResp = sendCommandInternal(DvbDriverRequest.REQ_PROTOCOL_VERSION)
            if (protoResp != null && protoResp.success && protoResp.payload.size >= 2) {
                protocolCommandCount = protoResp.payload[1].toInt().coerceAtLeast(6)
            }

            // 4. Query tuner frontend capabilities
            val capResp = sendCommandInternal(DvbDriverRequest.REQ_GET_CAPABILITIES)
            capabilities = if (capResp != null && capResp.success && capResp.payload.size >= 6) {
                val mask = capResp.payload[0]
                val systems = DvbDriverDeliverySystem.entries.filter { sys ->
                    (mask and (1L shl sys.ordinal)) != 0L
                }.toSet()
                DvbDriverCapabilities(
                    supportedSystems = systems.ifEmpty { setOf(DvbDriverDeliverySystem.DVBT) },
                    frequencyMinHz = capResp.payload[1],
                    frequencyMaxHz = capResp.payload[2],
                    frequencyStepHz = capResp.payload[3],
                    vendorId = capResp.payload[4].toInt(),
                    productId = capResp.payload[5].toInt(),
                )
            } else {
                null
            }

            DvbDriverConnectOutcome.Connected(
                hardwareDeviceName = connectedHardwareName,
                capabilities = capabilities,
            )
        } catch (e: Exception) {
            // If ControlPort already connected, send REQ_EXIT so DvbService immediately releases USB
            if (ctrl != null && ctrl.isConnected && !ctrl.isClosed) {
                runCatching {
                    val out = controlOut ?: ctrl.getOutputStream()
                    out.write(encodeRequestFrame(DvbDriverRequest.REQ_EXIT))
                    out.flush()
                }
            }
            runCatching { xfer?.close() }
            runCatching { ctrl?.close() }
            disconnectInternal(sendExit = false)
            val detail = e.javaClass.simpleName + (e.message?.let { ": $it" } ?: "")
            DvbDriverConnectOutcome.Failed("CONNECT_FAILED ($detail)", detail)
        }
    }

    private suspend fun connectSocketWithRetry(
        address: InetAddress,
        port: Int,
        attempts: Int,
        retryDelayMs: Long,
    ): Socket {
        var lastError: IOException? = null
        for (attempt in 1..attempts) {
            val socket = Socket()
            try {
                socket.connect(InetSocketAddress(address, port), 5_000)
                return socket
            } catch (e: IOException) {
                runCatching { socket.close() }
                lastError = e
                if (attempt < attempts) {
                    delay(retryDelayMs)
                }
            }
        }
        throw lastError ?: IOException("Failed to connect to 127.0.0.1:$port")
    }

    /**
     * Tunes a single RF frequency through the external DVB-T Driver, waits for demodulator lock,
     * reads MPEG-TS PAT/SDT/NIT/VCT packets from TransferPort, and returns all discovered channels.
     */
    suspend fun tuneAndScanFrequency(
        device: TunerDeviceInfo,
        freqEntry: TunerFrequencyEntry,
    ): FrequencyTuneOutcome = withContext(Dispatchers.IO) {
        if (!isConnected()) {
            return@withContext FrequencyTuneOutcome(
                kind = HardwareTuneResultKind.HAL_UNAVAILABLE_OR_DENIED,
                channels = emptyList(),
                diagnosticMessage = "DVB-T Driver not connected",
            )
        }

        val caps = capabilities
        if (caps != null && caps.frequencyMinHz > 0L && caps.frequencyMaxHz > caps.frequencyMinHz) {
            if (freqEntry.frequencyHz < caps.frequencyMinHz || freqEntry.frequencyHz > caps.frequencyMaxHz) {
                return@withContext FrequencyTuneOutcome(
                    kind = HardwareTuneResultKind.NO_SIGNAL,
                    channels = emptyList(),
                    diagnosticMessage = "Frequency outside tuner range",
                )
            }
        }

        val candidateSystems = resolveCandidateDeliverySystems(
            freqEntry = freqEntry,
            supportedSystems = caps?.supportedSystems,
        )
        val bandwidthHz = inferBandwidthHz(freqEntry)
        val dvbcSymbolRate = parseSymbolRateSps(freqEntry.symbolRate)

        for (deliverySys in candidateSystems) {
            val tuneResp = controlMutex.withLock {
                if (!isConnected()) return@withLock null
                if (deliverySys == DvbDriverDeliverySystem.DVBC && dvbcSymbolRate > 0L) {
                    sendCommandInternal(
                        DvbDriverRequest.REQ_TUNE,
                        freqEntry.frequencyHz,
                        bandwidthHz,
                        deliverySys.ordinal.toLong(),
                        dvbcSymbolRate,
                    )
                } else {
                    sendCommandInternal(
                        DvbDriverRequest.REQ_TUNE,
                        freqEntry.frequencyHz,
                        bandwidthHz,
                        deliverySys.ordinal.toLong(),
                    )
                }
            }

            if (tuneResp == null) {
                return@withContext FrequencyTuneOutcome(
                    kind = HardwareTuneResultKind.HAL_UNAVAILABLE_OR_DENIED,
                    channels = emptyList(),
                    diagnosticMessage = "DVB-T Driver connection lost",
                )
            }
            if (!tuneResp.success) continue

            // Poll demodulator status up to 1800ms (fast-fail if no signal & no carrier after 750ms)
            var locked = false
            var elapsedMs = 0L
            while (elapsedMs < 1800L && isConnected()) {
                delay(180L)
                elapsedMs += 180L
                val status = queryStatus() ?: break
                if (status.hasLock || (status.hasSync && status.hasCarrier)) {
                    locked = true
                    break
                }
                if (elapsedMs >= 750L && !status.hasSignal && !status.hasCarrier) {
                    break
                }
            }

            if (!locked) continue

            // Signal locked! Collect PAT (0x0000), NIT (0x0010), SDT (0x0011), VCT (0x1FFB) from TransferPort
            val psiParser = DvbPsiParser()
            val parserLock = Any()
            val listener: (ByteArray, Int) -> Unit = { buf, len ->
                synchronized(parserLock) {
                    psiParser.feedTsStream(buf, len)
                }
            }

            // Enable PAT (0x0000), NIT (0x0010), SDT (0x0011) PIDs on the driver (exact DVBTTelevizor sequence)
            controlMutex.withLock {
                if (isConnected()) {
                    val setPidsResp = sendCommandInternal(
                        DvbDriverRequest.REQ_SET_PIDS,
                        0x0000L, 0x0010L, 0x0011L,
                    )
                    if (setPidsResp?.success != true && protocolCommandCount >= 7) {
                        sendCommandInternal(DvbDriverRequest.REQ_DISABLE_PID_FILTER)
                    }
                }
            }

            tsListeners.add(listener)
            try {
                var psiElapsed = 0L
                while (psiElapsed < 2400L && isConnected()) {
                    delay(150L)
                    psiElapsed += 150L
                    val complete = synchronized(parserLock) { psiParser.hasCompletePatAndSdt() }
                    if (complete && psiElapsed >= 750L) break
                }
            } finally {
                tsListeners.remove(listener)
            }

            val services = synchronized(parserLock) { psiParser.getDiscoveredServices() }
            val resolvedStandard = deliverySys.displayName
            val records = services.mapIndexed { idx, svc ->
                val num = svc.virtualChannel.substringBefore('.').toIntOrNull()?.takeIf { it > 0 }
                    ?: (idx + 1)
                val realCh = DvbTunerRepository.inferPhysicalRfChannel(freqEntry.frequencyHz, resolvedStandard)
                    .ifBlank { "SID ${svc.serviceId}" }
                ScannedTunerChannelRecord(
                    id = "dvbdrv_${device.id}_${freqEntry.frequencyHz}_${svc.serviceId}",
                    deviceId = device.id,
                    frequencyHz = freqEntry.frequencyHz,
                    number = num,
                    name = svc.name,
                    virtualChannel = svc.virtualChannel,
                    realChannel = realCh,
                    standard = resolvedStandard,
                    symbolRate = freqEntry.symbolRate,
                    fec = freqEntry.fec,
                    serviceId = svc.serviceId,
                    pmtPid = svc.pmtPid,
                    bandwidthHz = bandwidthHz,
                )
            }

            return@withContext if (records.isNotEmpty()) {
                FrequencyTuneOutcome(
                    kind = HardwareTuneResultKind.LOCKED_WITH_CHANNELS,
                    channels = records.sortedBy { it.number },
                )
            } else {
                FrequencyTuneOutcome(
                    kind = HardwareTuneResultKind.LOCKED_NO_PSI,
                    channels = emptyList(),
                )
            }
        }

        FrequencyTuneOutcome(
            kind = HardwareTuneResultKind.NO_SIGNAL,
            channels = emptyList(),
        )
    }

    /**
     * Tunes the active DVB-T Driver to [channel]'s RF frequency and exposes a local loopback
     * HTTP MPEG-TS stream URL (`http://127.0.0.1:<port>/live/<token>.ts`) for Media3 ExoPlayer.
     */
    suspend fun prepareLiveStreamUrl(channel: Channel): String? = withContext(Dispatchers.IO) {
        if (!isConnected()) return@withContext null
        val tp = channel.tunerParams ?: return@withContext null
        val freqHz = tp.frequencyHz ?: return@withContext null
        if (freqHz <= 0L) return@withContext null

        val freqEntry = TunerFrequencyEntry(
            deviceId = tp.tunerDeviceId,
            frequencyHz = freqHz,
            symbolRate = tp.symbolRate,
            fec = tp.fec,
            standard = tp.standard,
        )
        val bandwidthHz = inferBandwidthHz(freqEntry)
        val dvbcSymbolRate = parseSymbolRateSps(tp.symbolRate)
        val candidates = resolveCandidateDeliverySystems(freqEntry, capabilities?.supportedSystems)

        var tunedOk = false
        for (deliverySys in candidates) {
            val resp = controlMutex.withLock {
                if (!isConnected()) return@withLock null
                if (deliverySys == DvbDriverDeliverySystem.DVBC && dvbcSymbolRate > 0L) {
                    sendCommandInternal(
                        DvbDriverRequest.REQ_TUNE,
                        freqHz,
                        bandwidthHz,
                        deliverySys.ordinal.toLong(),
                        dvbcSymbolRate,
                    )
                } else {
                    sendCommandInternal(
                        DvbDriverRequest.REQ_TUNE,
                        freqHz,
                        bandwidthHz,
                        deliverySys.ordinal.toLong(),
                    )
                }
            }
            if (resp?.success == true) {
                // Wait briefly for lock if there are multiple candidate delivery systems
                if (candidates.size == 1) {
                    tunedOk = true
                    break
                }
                var waitMs = 0L
                while (waitMs < 1500L && isConnected()) {
                    delay(150L)
                    waitMs += 150L
                    val st = queryStatus() ?: break
                    if (st.hasLock || (st.hasSync && st.hasCarrier)) {
                        tunedOk = true
                        break
                    }
                    if (waitMs >= 700L && !st.hasSignal && !st.hasCarrier) break
                }
                if (tunedOk) break
            }
        }
        if (!tunedOk) {
            // Even if status lock wasn't reported yet, proceed with first candidate so stream can settle
            tunedOk = candidates.isNotEmpty()
        }

        // Configure hardware PID filter for playback:
        // Prefer exact per-service PIDs (PAT + PMT + elementary video/audio/subtitle/teletext/PCR PIDs)
        // which works on ALL Play Store versions of DVB-T Driver and minimizes USB bandwidth drops;
        // fall back to REQ_DISABLE_PID_FILTER when service PMT PID is unknown.
        var targetPmtPid = tp.pmtPid
        val targetServiceId = tp.serviceId
        var configuredPids = false
        if (targetServiceId > 0 && targetPmtPid <= 0) {
            // Briefly read PAT to resolve PMT PID for this serviceId
            targetPmtPid = discoverPmtPidForService(targetServiceId)
        }
        if (targetPmtPid in 1..0x1FFE) {
            val esPids = discoverElementaryPidsFromPmt(targetPmtPid)
            if (esPids.isNotEmpty()) {
                val allPids = LinkedHashSet<Long>().apply {
                    add(0x0000L) // PAT
                    add(0x0011L) // SDT
                    add(targetPmtPid.toLong())
                    esPids.forEach { add(it.toLong()) }
                }.toLongArray()
                val resp = controlMutex.withLock {
                    if (isConnected()) sendCommandInternal(DvbDriverRequest.REQ_SET_PIDS, *allPids) else null
                }
                configuredPids = resp?.success == true
            }
        }
        if (!configuredPids) {
            controlMutex.withLock {
                if (isConnected()) {
                    val disableResp = if (protocolCommandCount >= 7) {
                        sendCommandInternal(DvbDriverRequest.REQ_DISABLE_PID_FILTER)
                    } else null
                    if (disableResp?.success != true) {
                        sendCommandInternal(DvbDriverRequest.REQ_SET_PIDS, 0x2000L)
                    }
                }
            }
        }

        val bridge = ensureHttpBridge()
        val token = streamTokenCounter.incrementAndGet()
        bridge.configureTargetProgram(
            serviceId = targetServiceId,
            pmtPid = targetPmtPid,
        )
        "http://127.0.0.1:${bridge.port}/live/$token.ts"
    }

    private suspend fun discoverPmtPidForService(serviceId: Int): Int {
        controlMutex.withLock {
            if (isConnected()) sendCommandInternal(DvbDriverRequest.REQ_SET_PIDS, 0x0000L)
        }
        val parser = DvbPsiParser()
        val lock = Any()
        val listener: (ByteArray, Int) -> Unit = { buf, len ->
            synchronized(lock) { parser.feedTsStream(buf, len) }
        }
        tsListeners.add(listener)
        try {
            var waited = 0L
            while (waited < 1500L && isConnected()) {
                delay(120L)
                waited += 120L
                val found = synchronized(lock) {
                    parser.getDiscoveredServices().firstOrNull { it.serviceId == serviceId }?.pmtPid ?: 0
                }
                if (found in 1..0x1FFE) return found
            }
        } finally {
            tsListeners.remove(listener)
        }
        return 0
    }

    private suspend fun discoverElementaryPidsFromPmt(pmtPid: Int): List<Int> {
        controlMutex.withLock {
            if (isConnected()) sendCommandInternal(DvbDriverRequest.REQ_SET_PIDS, 0x0000L, pmtPid.toLong())
        }
        val discovered = CopyOnWriteArrayList<Int>()
        val listener: (ByteArray, Int) -> Unit = { buf, len ->
            if (discovered.isEmpty()) {
                val pids = DvbPsiParser.extractPmtPidsFromTsPackets(buf, len, pmtPid)
                if (pids.isNotEmpty()) discovered.addAll(pids)
            }
        }
        tsListeners.add(listener)
        try {
            var waited = 0L
            while (waited < 1800L && isConnected() && discovered.isEmpty()) {
                delay(120L)
                waited += 120L
            }
        } finally {
            tsListeners.remove(listener)
        }
        return discovered.toList()
    }

    fun stopLiveStreamBridge() {
        httpBridge?.closeActiveClient()
    }

    suspend fun queryStatus(): DvbDriverStatus? = controlMutex.withLock {
        if (!isConnected()) return@withLock null
        val resp = sendCommandInternal(DvbDriverRequest.REQ_GET_STATUS) ?: return@withLock null
        if (!resp.success || resp.payload.size < 8) return@withLock null
        DvbDriverStatus(
            snr = resp.payload[0],
            ber = resp.payload[1],
            droppedUsbFps = resp.payload[2],
            rfStrengthPercent = resp.payload[3],
            hasSignal = resp.payload[4] != 0L,
            hasCarrier = resp.payload[5] != 0L,
            hasSync = resp.payload[6] != 0L,
            hasLock = resp.payload[7] != 0L,
        )
    }

    override fun close() {
        disconnectInternal(sendExit = true)
        httpBridge?.close()
        httpBridge = null
    }

    fun disconnect() {
        disconnectInternal(sendExit = true)
    }

    suspend fun disconnectAsync() = withContext(Dispatchers.IO) {
        disconnectInternal(sendExit = true)
    }

    private fun disconnectInternal(sendExit: Boolean) {
        if (sendExit && connected) {
            runCatching { sendCommandInternal(DvbDriverRequest.REQ_EXIT) }
        }
        connected = false
        transferThread?.interrupt()
        transferThread = null
        runCatching { controlIn?.close() }
        runCatching { controlOut?.close() }
        runCatching { controlSocket?.close() }
        runCatching { transferSocket?.close() }
        controlIn = null
        controlOut = null
        controlSocket = null
        transferSocket = null
    }

    private fun sendCommandInternal(request: DvbDriverRequest, vararg payload: Long): DvbDriverResponse? {
        val out = controlOut ?: return null
        val input = controlIn ?: return null
        return try {
            val frame = encodeRequestFrame(request, *payload)
            out.write(frame)
            out.flush()
            readResponseFrame(input)
        } catch (_: IOException) {
            connected = false
            null
        }
    }

    private fun startTransferReaderThread(socket: Socket) {
        val thread = Thread({
            val buf = ByteArray(188 * 32)
            try {
                val input = socket.getInputStream()
                while (connected && !Thread.currentThread().isInterrupted) {
                    val read = try {
                        input.read(buf)
                    } catch (_: java.net.SocketTimeoutException) {
                        continue
                    }
                    if (read < 0) break
                    if (read > 0) {
                        for (listener in tsListeners) {
                            runCatching { listener(buf, read) }
                        }
                    }
                }
            } catch (_: Exception) {
                // Socket closed or disconnected
            } finally {
                connected = false
            }
        }, "DvbDriverTransferReader")
        thread.isDaemon = true
        transferThread = thread
        thread.start()
    }

    private fun ensureHttpBridge(): LocalDvbHttpBridge {
        val existing = httpBridge
        if (existing != null && existing.isRunning) return existing
        val created = LocalDvbHttpBridge(tsListeners)
        httpBridge = created
        return created
    }

    /**
     * Local loopback HTTP server that bridges live MPEG-TS packets from TransferPort into ExoPlayer.
     * When [targetServiceId] and [targetPmtPid] are known, incoming PAT packets (PID 0x0000) are
     * cleanly rewritten to list ONLY that service so ExoPlayer's `TsExtractor(MODE_SINGLE_PMT)`
     * deterministically plays the selected program on multi-channel DVB-T/T2/C multiplexes.
     */
    private class LocalDvbHttpBridge(
        private val tsListeners: CopyOnWriteArrayList<(ByteArray, Int) -> Unit>,
    ) : Closeable {
        private val serverSocket = ServerSocket(0, 4, InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)))
        val port: Int = serverSocket.localPort
        private val running = AtomicBoolean(true)
        val isRunning: Boolean get() = running.get()

        @Volatile
        private var targetServiceId: Int = 0
        @Volatile
        private var targetPmtPid: Int = 0
        @Volatile
        private var activeClientSocket: Socket? = null
        @Volatile
        private var activeListener: ((ByteArray, Int) -> Unit)? = null

        private val acceptThread = Thread({
            while (running.get() && !Thread.currentThread().isInterrupted) {
                val client = try {
                    serverSocket.accept()
                } catch (_: IOException) {
                    break
                }
                handleClient(client)
            }
        }, "DvbDriverHttpBridge").apply {
            isDaemon = true
            start()
        }

        fun configureTargetProgram(serviceId: Int, pmtPid: Int) {
            targetServiceId = serviceId
            targetPmtPid = pmtPid
        }

        fun closeActiveClient() {
            activeListener?.let { tsListeners.remove(it) }
            activeListener = null
            runCatching { activeClientSocket?.close() }
            activeClientSocket = null
        }

        private fun handleClient(client: Socket) {
            closeActiveClient()
            activeClientSocket = client
            try {
                client.tcpNoDelay = true
                client.soTimeout = 5_000
                // Consume HTTP request headers
                val reader = client.getInputStream().bufferedReader()
                var line = reader.readLine()
                while (!line.isNullOrEmpty()) {
                    line = reader.readLine()
                }

                val out = client.getOutputStream()
                val headers = buildString {
                    append("HTTP/1.1 200 OK\r\n")
                    append("Content-Type: video/mp2t\r\n")
                    append("Cache-Control: no-cache, no-store\r\n")
                    append("Connection: close\r\n")
                    append("\r\n")
                }
                out.write(headers.toByteArray(Charsets.US_ASCII))
                out.flush()

                val patContinuity = AtomicInteger(0)
                val carry = ByteArray(188)
                var carryLen = 0
                val clientClosed = AtomicBoolean(false)

                val listener: (ByteArray, Int) -> Unit = { data, len ->
                    if (!clientClosed.get()) {
                        try {
                            val sid = targetServiceId
                            val pmt = targetPmtPid
                            if (sid <= 0 || pmt <= 0) {
                                out.write(data, 0, len)
                            } else {
                                // Re-align to 188-byte TS packets and rewrite PAT packets for single-service selection
                                val combined = ByteArray(carryLen + len)
                                if (carryLen > 0) System.arraycopy(carry, 0, combined, 0, carryLen)
                                System.arraycopy(data, 0, combined, carryLen, len)
                                var pos = 0
                                while (pos < combined.size && combined[pos] != 0x47.toByte()) pos++
                                val outBuf = ByteArray(combined.size)
                                var outLen = 0
                                while (pos + 188 <= combined.size) {
                                    if (combined[pos] != 0x47.toByte()) {
                                        pos++
                                        continue
                                    }
                                    val pid = (((combined[pos + 1].toInt() and 0x1F) shl 8) or (combined[pos + 2].toInt() and 0xFF))
                                    if (pid == 0x0000) {
                                        val rewritten = buildSingleProgramPatPacket(
                                            serviceId = sid,
                                            pmtPid = pmt,
                                            continuityCounter = patContinuity.getAndIncrement() and 0x0F,
                                        )
                                        System.arraycopy(rewritten, 0, outBuf, outLen, 188)
                                    } else {
                                        System.arraycopy(combined, pos, outBuf, outLen, 188)
                                    }
                                    outLen += 188
                                    pos += 188
                                }
                                carryLen = (combined.size - pos).coerceIn(0, 187)
                                if (carryLen > 0) {
                                    System.arraycopy(combined, pos, carry, 0, carryLen)
                                }
                                if (outLen > 0) {
                                    out.write(outBuf, 0, outLen)
                                }
                            }
                        } catch (_: IOException) {
                            clientClosed.set(true)
                        }
                    }
                }
                activeListener = listener
                tsListeners.add(listener)

                // Keep handler alive until socket closes or new client replaces it
                while (running.get() && !clientClosed.get() && !client.isClosed && activeClientSocket === client) {
                    Thread.sleep(100L)
                }
            } catch (_: Exception) {
                // Client disconnected
            } finally {
                if (activeClientSocket === client) {
                    closeActiveClient()
                } else {
                    runCatching { client.close() }
                }
            }
        }

        override fun close() {
            running.set(false)
            closeActiveClient()
            runCatching { serverSocket.close() }
            acceptThread.interrupt()
        }
    }

    companion object {
        const val OFFICIAL_DRIVER_PACKAGE = "info.martinmarinov.dvbdriver"
        const val ACTION_DVB_DEVICE_ATTACHED = "info.martinmarinov.dvbdriver.DVB_DEVICE_ATTACHED"
        const val DRIVER_SCHEME = "dtvdriver"

        private const val RESULT_ERROR = Activity.RESULT_FIRST_USER
        private const val EXTRA_ERROR_CODE = "ErrorCode"
        private const val EXTRA_CONTROL_PORT = "ControlPort"
        private const val EXTRA_TRANSFER_PORT = "TransferPort"
        private const val EXTRA_DEVICE_NAME = "DeviceName"
        private const val EXTRA_USB_PRODUCT_IDS = "ProductIds"
        private const val EXTRA_USB_VENDOR_IDS = "VendorIds"

        fun createConnectIntent(): Intent {
            return Intent(Intent.ACTION_VIEW)
                .setData(Uri.Builder().scheme(DRIVER_SCHEME).build())
                .putExtra(Intent.EXTRA_RETURN_RESULT, true)
        }

        /**
         * Detects if Martin Marinov's **DVB-T Driver** (`info.martinmarinov.dvbdriver`)
         * or any compatible app handling the `dtvdriver://` URI scheme is installed on Android.
         */
        fun resolveInstalledDriver(context: Context): InstalledDvbDriverInfo? {
            val pm = context.packageManager
            // 1. Check any installed Activity matching `dtvdriver://` (canonical AndroidDvbDriver contract)
            runCatching {
                val intent = createConnectIntent()
                val matches = pm.queryIntentActivities(intent, 0)
                val first = matches.firstOrNull { it.activityInfo != null }
                if (first != null) {
                    val pkg = first.activityInfo.packageName
                    val label = runCatching { first.loadLabel(pm)?.toString()?.trim() }
                        .getOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?: pkg
                    return InstalledDvbDriverInfo(packageName = pkg, appLabel = label)
                }
            }
            // 2. Fallback direct package lookup for `info.martinmarinov.dvbdriver`
            runCatching {
                val appInfo = pm.getApplicationInfo(OFFICIAL_DRIVER_PACKAGE, 0)
                val label = runCatching { pm.getApplicationLabel(appInfo)?.toString()?.trim() }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: OFFICIAL_DRIVER_PACKAGE
                return InstalledDvbDriverInfo(packageName = OFFICIAL_DRIVER_PACKAGE, appLabel = label)
            }
            return null
        }

        fun parseActivityResult(resultCode: Int, data: Intent?): DvbDriverOpenResult {
            return when (resultCode) {
                Activity.RESULT_OK -> {
                    val controlPort = data?.getIntExtra(EXTRA_CONTROL_PORT, -1) ?: -1
                    val transferPort = data?.getIntExtra(EXTRA_TRANSFER_PORT, -1) ?: -1
                    val devName = data?.getStringExtra(EXTRA_DEVICE_NAME)?.trim().orEmpty()
                    val vid = data?.getIntArrayExtra(EXTRA_USB_VENDOR_IDS)?.firstOrNull()
                    val pid = data?.getIntArrayExtra(EXTRA_USB_PRODUCT_IDS)?.firstOrNull()
                    if (controlPort > 0 && transferPort > 0) {
                        DvbDriverOpenResult.Success(
                            controlPort = controlPort,
                            transferPort = transferPort,
                            deviceName = devName,
                            vendorId = vid,
                            productId = pid,
                        )
                    } else {
                        DvbDriverOpenResult.Error("INVALID_PORTS", "Driver returned invalid TCP ports")
                    }
                }
                Activity.RESULT_CANCELED -> DvbDriverOpenResult.Canceled
                RESULT_ERROR -> {
                    val errCode = data?.getStringExtra(EXTRA_ERROR_CODE)?.trim().orEmpty().ifBlank { "DRIVER_ERROR" }
                    DvbDriverOpenResult.Error(errCode, errCode)
                }
                else -> DvbDriverOpenResult.Error("RESULT_$resultCode", "Unexpected driver result: $resultCode")
            }
        }

        /**
         * Encodes a client request frame matching `info.martinmarinov.dvbservice.Request`:
         * - byte 0: Request.ordinal
         * - byte 1: N (number of 64-bit big-endian payload longs)
         * - bytes 2..(2 + 8*N - 1): N big-endian signed 64-bit longs
         */
        fun encodeRequestFrame(request: DvbDriverRequest, vararg payload: Long): ByteArray {
            val buf = ByteArray(2 + payload.size * 8)
            buf[0] = request.ordinal.toByte()
            buf[1] = payload.size.toByte()
            for (i in payload.indices) {
                writeBigEndianLong(buf, 2 + i * 8, payload[i])
            }
            return buf
        }

        /**
         * Decodes a server response frame matching `info.martinmarinov.dvbservice.Response`:
         * - byte 0: Request.ordinal
         * - byte 1: N (total payload longs, always >= 1 because payload[0] is success flag 0/1)
         * - bytes 2..9: success flag (1 = success, 0 = error)
         * - bytes 10..(2 + 8*N - 1): response values
         */
        fun readResponseFrame(input: InputStream): DvbDriverResponse {
            val head = ByteArray(2)
            readFully(input, head)
            val ordinal = head[0].toInt() and 0xFF
            val count = head[1].toInt() and 0xFF
            val body = ByteArray(count * 8)
            if (body.isNotEmpty()) readFully(input, body)
            if (count == 0) {
                return DvbDriverResponse(ordinal, false, LongArray(0))
            }
            val success = readBigEndianLong(body, 0) != 0L
            val values = LongArray((count - 1).coerceAtLeast(0)) { idx ->
                readBigEndianLong(body, (idx + 1) * 8)
            }
            return DvbDriverResponse(ordinal, success, values)
        }

        fun resolveCandidateDeliverySystems(
            freqEntry: TunerFrequencyEntry,
            supportedSystems: Set<DvbDriverDeliverySystem>?,
        ): List<DvbDriverDeliverySystem> {
            val std = freqEntry.standard.uppercase(Locale.US)
            val hasCableSr = parseSymbolRateSps(freqEntry.symbolRate) > 0L
            val preferred = when {
                std.contains("DVB-C") || std.contains("DVBC") || hasCableSr -> {
                    listOf(DvbDriverDeliverySystem.DVBC)
                }
                std.contains("DVB-T2") && !std.contains("DVB-T/") -> {
                    listOf(DvbDriverDeliverySystem.DVBT2, DvbDriverDeliverySystem.DVBT)
                }
                else -> {
                    listOf(DvbDriverDeliverySystem.DVBT, DvbDriverDeliverySystem.DVBT2)
                }
            }
            if (supportedSystems.isNullOrEmpty()) return preferred
            val filtered = preferred.filter { it in supportedSystems }
            return filtered.ifEmpty { supportedSystems.toList() }
        }

        fun inferBandwidthHz(freqEntry: TunerFrequencyEntry): Long {
            val std = freqEntry.standard.uppercase(Locale.US)
            return when {
                std.contains("ISDB") || std.contains("ATSC") -> 6_000_000L
                freqEntry.frequencyHz in 174_000_000L..230_000_000L && !std.contains("DVB-C") -> 7_000_000L
                else -> 8_000_000L
            }
        }

        fun parseSymbolRateSps(raw: String): Long {
            val digits = raw.filter { it.isDigit() }
            val num = digits.toLongOrNull() ?: return 0L
            if (num <= 0L) return 0L
            return if (num < 100_000L) num * 1_000L else num
        }

        /**
         * Builds a standards-compliant 188-byte MPEG-2 TS PAT packet containing ONLY
         * the single program `(serviceId -> pmtPid)` with a valid ISO 13818-1 CRC-32.
         */
        fun buildSingleProgramPatPacket(
            serviceId: Int,
            pmtPid: Int,
            continuityCounter: Int = 0,
            transportStreamId: Int = 1,
        ): ByteArray {
            val pkt = ByteArray(188) { 0xFF.toByte() }
            // TS Header: sync=0x47, PUSI=1, PID=0x0000, payload only
            pkt[0] = 0x47
            pkt[1] = 0x40
            pkt[2] = 0x00
            pkt[3] = (0x10 or (continuityCounter and 0x0F)).toByte()
            pkt[4] = 0x00 // pointer_field

            // PAT Section (starts at byte 5): section_length = 13 (5 header + 4 program entry + 4 CRC32)
            val secStart = 5
            pkt[secStart + 0] = 0x00 // table_id = PAT
            pkt[secStart + 1] = 0xB0.toByte() // section_syntax_indicator=1, section_length high=0
            pkt[secStart + 2] = 13.toByte()   // section_length low = 13
            pkt[secStart + 3] = ((transportStreamId ushr 8) and 0xFF).toByte()
            pkt[secStart + 4] = (transportStreamId and 0xFF).toByte()
            pkt[secStart + 5] = 0xC1.toByte() // version=0, current_next=1
            pkt[secStart + 6] = 0x00 // section_number
            pkt[secStart + 7] = 0x00 // last_section_number
            // Program entry: program_number (16) + reserved(3) + program_map_PID (13)
            pkt[secStart + 8] = ((serviceId ushr 8) and 0xFF).toByte()
            pkt[secStart + 9] = (serviceId and 0xFF).toByte()
            pkt[secStart + 10] = (0xE0 or ((pmtPid ushr 8) and 0x1F)).toByte()
            pkt[secStart + 11] = (pmtPid and 0xFF).toByte()

            val crc = mpeg2Crc32(pkt, secStart, 12)
            pkt[secStart + 12] = ((crc ushr 24) and 0xFF).toByte()
            pkt[secStart + 13] = ((crc ushr 16) and 0xFF).toByte()
            pkt[secStart + 14] = ((crc ushr 8) and 0xFF).toByte()
            pkt[secStart + 15] = (crc and 0xFF).toByte()
            return pkt
        }

        fun mpeg2Crc32(data: ByteArray, offset: Int, length: Int): Int {
            var crc = 0xFFFFFFFF.toInt()
            for (i in offset until (offset + length)) {
                crc = crc xor ((data[i].toInt() and 0xFF) shl 24)
                for (bit in 0 until 8) {
                    crc = if ((crc and 0x80000000.toInt()) != 0) {
                        (crc shl 1) xor 0x04C11DB7
                    } else {
                        crc shl 1
                    }
                }
            }
            return crc
        }

        private fun readFully(input: InputStream, buf: ByteArray) {
            var pos = 0
            while (pos < buf.size) {
                val n = input.read(buf, pos, buf.size - pos)
                if (n < 0) throw IOException("EOF while reading DVB driver response")
                pos += n
            }
        }

        private fun writeBigEndianLong(buf: ByteArray, off: Int, v: Long) {
            buf[off] = (v ushr 56).toByte()
            buf[off + 1] = (v ushr 48).toByte()
            buf[off + 2] = (v ushr 40).toByte()
            buf[off + 3] = (v ushr 32).toByte()
            buf[off + 4] = (v ushr 24).toByte()
            buf[off + 5] = (v ushr 16).toByte()
            buf[off + 6] = (v ushr 8).toByte()
            buf[off + 7] = v.toByte()
        }

        private fun readBigEndianLong(buf: ByteArray, off: Int): Long {
            return ((buf[off].toLong() and 0xFFL) shl 56) or
                ((buf[off + 1].toLong() and 0xFFL) shl 48) or
                ((buf[off + 2].toLong() and 0xFFL) shl 40) or
                ((buf[off + 3].toLong() and 0xFFL) shl 32) or
                ((buf[off + 4].toLong() and 0xFFL) shl 24) or
                ((buf[off + 5].toLong() and 0xFFL) shl 16) or
                ((buf[off + 6].toLong() and 0xFFL) shl 8) or
                (buf[off + 7].toLong() and 0xFFL)
        }
    }
}
