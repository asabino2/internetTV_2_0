package com.retrotv.directiptv.tuner

import android.content.Context
import android.os.Build
import com.retrotv.directiptv.model.Channel
import com.retrotv.directiptv.model.ScannedTunerChannelRecord
import com.retrotv.directiptv.model.TunerDeviceInfo
import com.retrotv.directiptv.model.TunerFrequencyEntry
import com.retrotv.directiptv.model.TunerSourceKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.lang.reflect.Proxy
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

enum class HardwareTuneResultKind {
    LOCKED_WITH_CHANNELS,
    LOCKED_NO_PSI,
    NO_SIGNAL,
    HAL_UNAVAILABLE_OR_DENIED,
}

data class FrequencyTuneOutcome(
    val kind: HardwareTuneResultKind,
    val channels: List<ScannedTunerChannelRecord>,
    val diagnosticMessage: String = "",
)

/**
 * Performs REAL hardware RF frequency tuning & MPEG-TS PAT/SDT/NIT/VCT scanning:
 * 1. Android 11+ (API 30+) Tuner HAL (`android.media.tv.tuner.Tuner`) via reflection when permitted.
 * 2. Linux DVB `/dev/dvb/adapterN/dvr0` MPEG-TS stream reading when kernel nodes are readable.
 * 3. Android TV Input Framework (`TvContract.Channels`) deep RF matching (binary/text provider data,
 *    `internal_provider_flag1..4`, and physical UHF/VHF channel mapping).
 */
class HardwareTunerEngine(
    private val context: Context,
    private val dvbRepository: DvbTunerRepository,
    private val dvbDriverClient: AndroidDvbDriverClient = AndroidDvbDriverClient(),
) {
    /**
     * Attempts to tune a single RF frequency on [device] and discover all broadcast channels on it.
     */
    suspend fun tuneAndScanFrequency(
        device: TunerDeviceInfo,
        freqEntry: TunerFrequencyEntry,
        cachedTifChannels: List<Channel>,
    ): FrequencyTuneOutcome = withContext(Dispatchers.IO) {
        // 0. If this device is the external Android DVB-T Driver (`dtvdriver://`), tune via the driver exclusively
        if (device.sourceKind == TunerSourceKind.ANDROID_DVB_DRIVER) {
            return@withContext dvbDriverClient.tuneAndScanFrequency(device, freqEntry)
        }

        val discovered = LinkedHashMap<String, ScannedTunerChannelRecord>()
        var halLocked = false
        var halDeniedMsg = ""

        // 1. Try REAL Android 11+ Hardware Tuner HAL (android.media.tv.tuner.Tuner)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !device.isVirtualTuner) {
            val halOutcome = attemptAndroidTunerHalScan(device, freqEntry)
            when (halOutcome.kind) {
                HardwareTuneResultKind.LOCKED_WITH_CHANNELS -> {
                    halLocked = true
                    halOutcome.channels.forEach { discovered[it.id] = it }
                }
                HardwareTuneResultKind.LOCKED_NO_PSI -> {
                    halLocked = true
                }
                HardwareTuneResultKind.HAL_UNAVAILABLE_OR_DENIED -> {
                    halDeniedMsg = halOutcome.diagnosticMessage
                }
                HardwareTuneResultKind.NO_SIGNAL -> Unit
            }
        }

        // 2. Try Linux DVB DVR node read if present & readable
        if (discovered.isEmpty() && !device.dvbAdapterPath.isNullOrBlank()) {
            val dvrChannels = attemptLinuxDvbDvrRead(device, freqEntry)
            if (dvrChannels.isNotEmpty()) {
                halLocked = true
                dvrChannels.forEach { discovered[it.id] = it }
            }
        }

        // 3. Cross-check & enrich with Android TV Input Framework (TvContract.Channels)
        val tifMatches = dvbRepository.probeFrequency(device, freqEntry, cachedTifChannels)
        tifMatches.forEach { rec ->
            // Prefer real TIF channel URI so TvView can tune it immediately
            discovered.putIfAbsent(rec.id, rec)
        }

        // Realistic minimum RF settle dwell when hardware HAL wasn't blocking (prevents instant 0ms flicker)
        if (halDeniedMsg.isNotEmpty() && tifMatches.isEmpty()) {
            delay(220L)
        }

        when {
            discovered.isNotEmpty() -> FrequencyTuneOutcome(
                kind = HardwareTuneResultKind.LOCKED_WITH_CHANNELS,
                channels = discovered.values.sortedBy { it.number },
                diagnosticMessage = "",
            )
            halLocked -> FrequencyTuneOutcome(
                kind = HardwareTuneResultKind.LOCKED_NO_PSI,
                channels = emptyList(),
                diagnosticMessage = "",
            )
            halDeniedMsg.isNotEmpty() -> FrequencyTuneOutcome(
                kind = HardwareTuneResultKind.HAL_UNAVAILABLE_OR_DENIED,
                channels = emptyList(),
                diagnosticMessage = halDeniedMsg,
            )
            else -> FrequencyTuneOutcome(
                kind = HardwareTuneResultKind.NO_SIGNAL,
                channels = emptyList(),
                diagnosticMessage = "",
            )
        }
    }

    /**
     * Reflectively invokes Android 11+ `android.media.tv.tuner.Tuner`:
     * tunes the physical frontend to [freqEntry], waits for SIGNAL_LOCKED / DEMOD_LOCK,
     * opens PAT (0x0000), SDT (0x0011), NIT (0x0010), and VCT (0x1FFB) TS section filters,
     * and parses all discovered channels with [DvbPsiParser].
     */
    private suspend fun attemptAndroidTunerHalScan(
        device: TunerDeviceInfo,
        freqEntry: TunerFrequencyEntry,
    ): FrequencyTuneOutcome {
        val executor = Executors.newSingleThreadExecutor()
        var tunerObj: Any? = null
        val openedFilters = mutableListOf<Any>()

        return try {
            val tunerClass = Class.forName("android.media.tv.tuner.Tuner")
            val ctor = tunerClass.getConstructor(Context::class.java, String::class.java, Int::class.javaPrimitiveType)
            // TvInputService.PRIORITY_HINT_USE_CASE_TYPE_SCAN = 200
            tunerObj = ctor.newInstance(context, null, 200)

            val frontendIdsMethod = tunerClass.getMethod("getFrontendIds")
            @Suppress("UNCHECKED_CAST")
            val frontendIds = (frontendIdsMethod.invoke(tunerObj) as? List<Int>).orEmpty()
            if (frontendIds.isEmpty()) {
                return FrequencyTuneOutcome(
                    HardwareTuneResultKind.HAL_UNAVAILABLE_OR_DENIED,
                    emptyList(),
                    "No Tuner HAL frontends reported",
                )
            }

            val getInfoMethod = tunerClass.getMethod("getFrontendInfoById", Int::class.javaPrimitiveType)
            val frontendInfoClass = Class.forName("android.media.tv.tuner.frontend.FrontendInfo")
            val getTypeMethod = frontendInfoClass.getMethod("getType")

            val targetType = desiredFrontendTypeConstant(freqEntry.standard.ifBlank { device.standard })
            val availableTypes = frontendIds.mapNotNull { id ->
                runCatching {
                    val info = getInfoMethod.invoke(tunerObj, id)
                    val type = getTypeMethod.invoke(info) as Int
                    id to type
                }.getOrNull()
            }
            val chosenType = availableTypes.firstOrNull { it.second == targetType }?.second
                ?: availableTypes.firstOrNull()?.second
                ?: targetType

            val settingsObj = buildFrontendSettings(chosenType, freqEntry)
                ?: return FrequencyTuneOutcome(
                    HardwareTuneResultKind.HAL_UNAVAILABLE_OR_DENIED,
                    emptyList(),
                    "Unsupported frontend type $chosenType",
                )

            // Attach OnTuneEventListener to detect SIGNAL_LOCKED (constant 0)
            val signalLocked = AtomicBoolean(false)
            runCatching {
                val listenerClass = Class.forName("android.media.tv.tuner.frontend.OnTuneEventListener")
                val proxy = Proxy.newProxyInstance(listenerClass.classLoader, arrayOf(listenerClass)) { _, method, args ->
                    if (method.name == "onTuneEvent" && args != null && args.isNotEmpty()) {
                        val evt = args[0] as? Int ?: -1
                        if (evt == 0) signalLocked.set(true) // SIGNAL_LOCKED = 0
                    }
                    null
                }
                val setListener = tunerClass.getMethod(
                    "setOnTuneEventListener",
                    java.util.concurrent.Executor::class.java,
                    listenerClass,
                )
                setListener.invoke(tunerObj, executor, proxy)
            }

            val frontendSettingsBase = Class.forName("android.media.tv.tuner.frontend.FrontendSettings")
            val tuneMethod = tunerClass.getMethod("tune", frontendSettingsBase)
            val tuneRes = tuneMethod.invoke(tunerObj, settingsObj) as? Int ?: -1
            if (tuneRes != 0) {
                return FrequencyTuneOutcome(HardwareTuneResultKind.NO_SIGNAL, emptyList())
            }

            // Wait up to 1200ms for real hardware demodulator lock
            val getStatusMethod = runCatching {
                tunerClass.getMethod("getFrontendStatus", IntArray::class.java)
            }.getOrNull()
            val statusClass = runCatching {
                Class.forName("android.media.tv.tuner.frontend.FrontendStatus")
            }.getOrNull()
            val isDemodLockedMethod = runCatching {
                statusClass?.getMethod("isDemodLocked")
            }.getOrNull()

            var waitMs = 0L
            while (waitMs < 1200L && !signalLocked.get()) {
                delay(150L)
                waitMs += 150L
                if (getStatusMethod != null && isDemodLockedMethod != null) {
                    val locked = runCatching {
                        // FRONTEND_STATUS_TYPE_DEMOD_LOCK = 0
                        val st = getStatusMethod.invoke(tunerObj, intArrayOf(0))
                        st != null && (isDemodLockedMethod.invoke(st) as? Boolean == true)
                    }.getOrDefault(false)
                    if (locked) {
                        signalLocked.set(true)
                        break
                    }
                }
            }

            if (!signalLocked.get()) {
                runCatching { tunerClass.getMethod("cancelTuning").invoke(tunerObj) }
                return FrequencyTuneOutcome(HardwareTuneResultKind.NO_SIGNAL, emptyList())
            }

            // Signal locked! Open TS Section filters on PAT (0x0000), SDT (0x0011), NIT (0x0010), VCT (0x1FFB)
            val psiParser = DvbPsiParser()
            val pidsToScan = listOf(0x0000, 0x0011, 0x0010, 0x1FFB)
            runCatching {
                val filterClass = Class.forName("android.media.tv.tuner.filter.Filter")
                val callbackClass = Class.forName("android.media.tv.tuner.filter.FilterCallback")
                val filterEventClass = Class.forName("android.media.tv.tuner.filter.FilterEvent")
                val sectionEventClass = Class.forName("android.media.tv.tuner.filter.SectionEvent")
                val getDataLengthMethod = sectionEventClass.getMethod("getDataLength")
                val readMethod = filterClass.getMethod(
                    "read",
                    ByteArray::class.java,
                    Long::class.javaPrimitiveType,
                    Long::class.javaPrimitiveType,
                )
                val openFilterMethod = tunerClass.getMethod(
                    "openFilter",
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    java.util.concurrent.Executor::class.java,
                    callbackClass,
                )

                val filterConfigClass = Class.forName("android.media.tv.tuner.filter.FilterConfiguration")
                val tsConfigClass = Class.forName("android.media.tv.tuner.filter.TsFilterConfiguration")
                val tsBuilderMethod = tsConfigClass.getMethod("builder")
                val secSettingsClass = Class.forName("android.media.tv.tuner.filter.SectionSettingsWithSectionBits")
                val secBuilderMethod = secSettingsClass.getMethod("builder", Int::class.javaPrimitiveType)
                val configureMethod = filterClass.getMethod("configure", filterConfigClass)
                val startMethod = filterClass.getMethod("start")

                val readBuf = ByteArray(4096)
                for (pid in pidsToScan) {
                    val cbProxy = Proxy.newProxyInstance(callbackClass.classLoader, arrayOf(callbackClass)) { _, m, args ->
                        if (m.name == "onFilterEvent" && args != null && args.size >= 2) {
                            val filterInstance = args[0]
                            val events = args[1] as? Array<*> ?: return@newProxyInstance null
                            for (ev in events) {
                                if (ev != null && sectionEventClass.isInstance(ev)) {
                                    val dataLen = (getDataLengthMethod.invoke(ev) as? Int) ?: 0
                                    if (dataLen in 8..readBuf.size) {
                                        val readCount = (readMethod.invoke(filterInstance, readBuf, 0L, dataLen.toLong()) as? Int) ?: 0
                                        if (readCount >= 8) {
                                            synchronized(psiParser) {
                                                psiParser.feedSection(readBuf, readCount)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        null
                    }
                    // TYPE_TS = 1, SUBTYPE_SECTION = 1
                    val f = openFilterMethod.invoke(tunerObj, 1, 1, 65536, executor, cbProxy) ?: continue
                    val secBuilder = secBuilderMethod.invoke(null, 1) // TYPE_TS = 1
                    runCatching {
                        secBuilder.javaClass.getMethod("setCrcEnabled", Boolean::class.javaPrimitiveType)
                            .invoke(secBuilder, true)
                    }
                    val secSettings = secBuilder.javaClass.getMethod("build").invoke(secBuilder)
                    val tsBuilder = tsBuilderMethod.invoke(null)
                    tsBuilder.javaClass.getMethod("setTpid", Int::class.javaPrimitiveType).invoke(tsBuilder, pid)
                    tsBuilder.javaClass.getMethod("setSettings", Class.forName("android.media.tv.tuner.filter.Settings"))
                        .invoke(tsBuilder, secSettings)
                    val tsConfig = tsBuilder.javaClass.getMethod("build").invoke(tsBuilder)
                    configureMethod.invoke(f, tsConfig)
                    startMethod.invoke(f)
                    openedFilters.add(f)
                }

                // Collect PSI/SI sections for up to 1500ms
                delay(1500L)
            }

            val services = synchronized(psiParser) { psiParser.getDiscoveredServices() }
            if (services.isEmpty()) {
                return FrequencyTuneOutcome(HardwareTuneResultKind.LOCKED_NO_PSI, emptyList())
            }

            val records = services.mapIndexed { idx, svc ->
                val chNum = svc.virtualChannel.substringBefore('.').toIntOrNull()
                    ?: svc.serviceId.takeIf { it in 1..9999 }
                    ?: (idx + 1)
                ScannedTunerChannelRecord(
                    id = "hal_${device.id}_${freqEntry.frequencyHz}_${svc.serviceId}",
                    deviceId = device.id,
                    frequencyHz = freqEntry.frequencyHz,
                    number = chNum,
                    name = svc.name,
                    virtualChannel = svc.virtualChannel,
                    realChannel = DvbTunerRepository.inferPhysicalRfChannel(freqEntry.frequencyHz, freqEntry.standard)
                        .ifBlank { "TS ${svc.transportStreamId} / SID ${svc.serviceId}" },
                    standard = freqEntry.standard.ifBlank { device.standard },
                    symbolRate = freqEntry.symbolRate,
                    fec = freqEntry.fec,
                    tvInputId = device.tvInputId.orEmpty(),
                    tvChannelUri = "",
                )
            }

            FrequencyTuneOutcome(HardwareTuneResultKind.LOCKED_WITH_CHANNELS, records)
        } catch (t: Throwable) {
            val cause = t.cause ?: t
            val msg = when (cause) {
                is SecurityException -> "ACCESS_TV_TUNER denied by OS (${cause.message ?: "SecurityException"})"
                is ClassNotFoundException -> "Tuner HAL class unavailable"
                else -> cause.message ?: cause.javaClass.simpleName
            }
            FrequencyTuneOutcome(HardwareTuneResultKind.HAL_UNAVAILABLE_OR_DENIED, emptyList(), msg)
        } finally {
            openedFilters.forEach { f ->
                runCatching { f.javaClass.getMethod("stop").invoke(f) }
                runCatching { f.javaClass.getMethod("close").invoke(f) }
            }
            if (tunerObj != null) {
                runCatching { tunerObj.javaClass.getMethod("cancelTuning").invoke(tunerObj) }
                runCatching { tunerObj.javaClass.getMethod("close").invoke(tunerObj) }
            }
            executor.shutdownNow()
        }
    }

    private fun desiredFrontendTypeConstant(standard: String): Int {
        // android.media.tv.tuner.frontend.FrontendSettings.TYPE_*
        val s = standard.uppercase(Locale.US)
        return when {
            s.contains("ATSC") -> 2       // TYPE_ATSC
            s.contains("DVB-C") || s.contains("DVBC") -> 4 // TYPE_DVBC
            s.contains("DVB-S") || s.contains("DVBS") -> 5 // TYPE_DVBS
            s.contains("DVB-T") || s.contains("DVBT") -> 6 // TYPE_DVBT
            s.contains("ISDB-S") -> 7     // TYPE_ISDBS
            s.contains("ISDB-T") || s.contains("ISDBT") -> 9 // TYPE_ISDBT
            s.contains("DTMB") -> 10      // TYPE_DTMB
            else -> 6                     // TYPE_DVBT default
        }
    }

    private fun buildFrontendSettings(frontendType: Int, entry: TunerFrequencyEntry): Any? = runCatching {
        val className = when (frontendType) {
            2 -> "android.media.tv.tuner.frontend.AtscFrontendSettings"
            4 -> "android.media.tv.tuner.frontend.DvbcFrontendSettings"
            5 -> "android.media.tv.tuner.frontend.DvbsFrontendSettings"
            6 -> "android.media.tv.tuner.frontend.DvbtFrontendSettings"
            9 -> "android.media.tv.tuner.frontend.IsdbtFrontendSettings"
            10 -> "android.media.tv.tuner.frontend.DtmbFrontendSettings"
            else -> "android.media.tv.tuner.frontend.DvbtFrontendSettings"
        }
        val cls = Class.forName(className)
        val builder = cls.getMethod("builder").invoke(null)
        val bCls = builder.javaClass

        // setFrequencyLong(long) on API 33+, fallback setFrequency(int) on API 30..32
        val setFreqLong = runCatching { bCls.getMethod("setFrequencyLong", Long::class.javaPrimitiveType) }.getOrNull()
        if (setFreqLong != null) {
            setFreqLong.invoke(builder, entry.frequencyHz)
        } else {
            bCls.getMethod("setFrequency", Int::class.javaPrimitiveType)
                .invoke(builder, entry.frequencyHz.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        }

        // Optional Symbol Rate for DVB-C / DVB-S
        if ((frontendType == 4 || frontendType == 5) && entry.symbolRate.isNotBlank()) {
            val srNum = entry.symbolRate.filter { it.isDigit() }.toIntOrNull()
            if (srNum != null && srNum > 0) {
                val srHz = if (srNum < 100_000) srNum * 1000 else srNum
                runCatching {
                    bCls.getMethod("setSymbolRate", Int::class.javaPrimitiveType).invoke(builder, srHz)
                }
            }
        }

        bCls.getMethod("build").invoke(builder)
    }.getOrNull()

    private fun attemptLinuxDvbDvrRead(
        device: TunerDeviceInfo,
        freqEntry: TunerFrequencyEntry,
    ): List<ScannedTunerChannelRecord> {
        val fePath = device.dvbAdapterPath ?: return emptyList()
        val dvrPath = fePath.replace("frontend", "dvr")
        val dvrFile = File(dvrPath)
        if (!dvrFile.exists() || !dvrFile.canRead()) return emptyList()

        return runCatching {
            val parser = DvbPsiParser()
            val buf = ByteArray(188 * 64)
            FileInputStream(dvrFile).use { fis ->
                val deadline = System.currentTimeMillis() + 900L
                while (System.currentTimeMillis() < deadline && fis.available() > 0) {
                    val n = fis.read(buf)
                    if (n <= 0) break
                    parser.feedTsStream(buf, n)
                }
            }
            parser.getDiscoveredServices().mapIndexed { idx, svc ->
                ScannedTunerChannelRecord(
                    id = "dvb_${device.id}_${freqEntry.frequencyHz}_${svc.serviceId}",
                    deviceId = device.id,
                    frequencyHz = freqEntry.frequencyHz,
                    number = svc.virtualChannel.substringBefore('.').toIntOrNull() ?: (idx + 1),
                    name = svc.name,
                    virtualChannel = svc.virtualChannel,
                    realChannel = DvbTunerRepository.inferPhysicalRfChannel(freqEntry.frequencyHz, freqEntry.standard)
                        .ifBlank { "SID ${svc.serviceId}" },
                    standard = freqEntry.standard.ifBlank { device.standard },
                    symbolRate = freqEntry.symbolRate,
                    fec = freqEntry.fec,
                )
            }
        }.getOrDefault(emptyList())
    }
}
