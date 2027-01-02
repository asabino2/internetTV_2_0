package com.retrotv.directiptv.tuner

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.os.Build
import com.retrotv.directiptv.data.DummyXmltvGenerator
import com.retrotv.directiptv.i18n.AppStrings
import com.retrotv.directiptv.model.Channel
import com.retrotv.directiptv.model.EpgData
import com.retrotv.directiptv.model.MissingEpgBehavior
import com.retrotv.directiptv.model.Program
import com.retrotv.directiptv.model.ScannedTunerChannelRecord
import com.retrotv.directiptv.model.ServerStatsInfo
import com.retrotv.directiptv.model.TunerChannelParams
import com.retrotv.directiptv.model.TunerDeviceInfo
import com.retrotv.directiptv.model.TunerFrequencyEntry
import com.retrotv.directiptv.model.TunerSourceKind
import com.retrotv.directiptv.model.TunerStatsInfo
import java.io.File
import java.util.Locale

data class TunerLoadResult(
    val channels: List<Channel>,
    val epgData: EpgData,
    val device: TunerDeviceInfo,
)

/**
 * Discovers built-in and USB-connected DVB-T / DVB-T2 / DVB-S / DVB-S2 / DVB-C / ISDB-T / ATSC
 * tuner hardware on Android TV and loads broadcast channels & EIT/EPG schedules via
 * Android TV Input Framework (TvInputManager / TvContract).
 */
class DvbTunerRepository(private val context: Context) {

    fun detectConnectedTuners(): List<TunerDeviceInfo> {
        val detected = LinkedHashMap<String, TunerDeviceInfo>()

        // 1. Android TV Input Framework (built-in TV tuners & TIF-backed USB DVB/ISDB-T/ATSC tuners)
        runCatching {
            val tvInputManager = context.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
            val inputs = tvInputManager?.tvInputList.orEmpty()
            for (input in inputs) {
                if (input.type == TvInputInfo.TYPE_TUNER) {
                    val label = runCatching { input.loadLabel(context)?.toString()?.trim() }
                        .getOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?: "Android TV Tuner"
                    val pkg = input.serviceInfo?.packageName.orEmpty()
                    val isVirtual = isVirtualTvInput(input.id, label, pkg)
                    val standard = if (isVirtual) "LiveTV (Virtual)" else inferStandardFromTvInput(input.id, label, pkg)
                    val model = buildTvInputModelLabel(input, pkg)
                    val id = "tif:${input.id}"
                    detected[id] = TunerDeviceInfo(
                        id = id,
                        name = label,
                        model = model,
                        standard = standard,
                        sourceKind = TunerSourceKind.ANDROID_TV_INPUT,
                        isVirtualTuner = isVirtual,
                        tvInputId = input.id,
                    )
                }
            }
        }

        // 2. USB DVB-T / DVB-T2 / DVB-S / DVB-S2 / DVB-C / ISDB-T / ATSC dongles via UsbManager
        runCatching {
            val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
            val usbDevices = usbManager?.deviceList?.values.orEmpty()
            for (usb in usbDevices) {
                val match = matchUsbDvbDevice(usb)
                if (match != null) {
                    val id = "usb:${usb.vendorId}:${usb.productId}:${usb.deviceId}"
                    val linkedTifId = detected.values.firstOrNull {
                        it.sourceKind == TunerSourceKind.ANDROID_TV_INPUT &&
                            (it.name.contains("usb", ignoreCase = true) ||
                                it.name.contains("dvb", ignoreCase = true) ||
                                it.name.contains("isdb", ignoreCase = true))
                    }?.tvInputId
                    detected[id] = TunerDeviceInfo(
                        id = id,
                        name = match.displayName,
                        model = match.modelLabel,
                        standard = match.standard,
                        sourceKind = TunerSourceKind.USB_DVB,
                        tvInputId = linkedTifId,
                        usbVendorId = usb.vendorId,
                        usbProductId = usb.productId,
                    )
                }
            }
        }

        // 3. Linux kernel DVB frontends (/dev/dvb/adapter*/frontend* or /dev/dvb*.frontend*)
        runCatching {
            scanLinuxDvbFrontends().forEach { info ->
                detected.putIfAbsent(info.id, info)
            }
        }

        // 4. External Android DVB-T Driver app (Martin Marinov `info.martinmarinov.dvbdriver` / `dtvdriver://`, used by DVB Televizor)
        runCatching {
            val driverInfo = AndroidDvbDriverClient.resolveInstalledDriver(context)
            if (driverInfo != null) {
                val id = ANDROID_DVB_DRIVER_DEVICE_ID
                val modelLabel = driverInfo.appLabel.takeIf {
                    it.isNotBlank() && !it.equals("Driver DVB-T", ignoreCase = true)
                } ?: driverInfo.packageName
                detected[id] = TunerDeviceInfo(
                    id = id,
                    name = "Driver DVB-T",
                    model = modelLabel,
                    standard = "DVB-T / DVB-T2 / DVB-C",
                    sourceKind = TunerSourceKind.ANDROID_DVB_DRIVER,
                    isVirtualTuner = false,
                )
            }
        }

        // 5. Android TV Tuner HAL hardware feature (Android 11+ built-in DVB/ISDB-T/ATSC HAL)
        if (detected.isEmpty()) {
            val hasHalTuner = runCatching {
                context.packageManager.hasSystemFeature("android.hardware.tv.tuner")
            }.getOrDefault(false)
            if (hasHalTuner) {
                val tvModel = buildLocalTvModelName()
                val id = "hal:internal-tuner"
                detected[id] = TunerDeviceInfo(
                    id = id,
                    name = "$tvModel Internal Tuner",
                    model = "Android TV Tuner HAL",
                    standard = "DVB / ISDB-T / ATSC",
                    sourceKind = TunerSourceKind.ANDROID_TUNER_HAL,
                )
            }
        }

        return detected.values.toList()
    }

    /**
     * Loads channels and broadcast EPG programs for the selected tuner device,
     * merging live Android TV Input Framework channels with any persisted scanned channels
     * and applying saved manual/scanned RF frequency parameters.
     */
    fun loadChannelsAndEpg(
        device: TunerDeviceInfo,
        nowMs: Long,
        missingEpgBehavior: MissingEpgBehavior,
        savedFrequencies: List<TunerFrequencyEntry> = emptyList(),
        scannedChannels: List<ScannedTunerChannelRecord> = emptyList(),
    ): TunerLoadResult {
        val tifInputId = if (device.sourceKind == TunerSourceKind.ANDROID_DVB_DRIVER) {
            null
        } else {
            device.tvInputId ?: if (!device.isVirtualTuner) findBestMatchingTvInputId() else null
        }
        val channels = mutableListOf<Channel>()
        val programsByChannelKey = LinkedHashMap<String, MutableList<Program>>()
        val channelNameToKey = LinkedHashMap<String, String>()

        if (!tifInputId.isNullOrBlank()) {
            val queried = queryTifChannelsAndPrograms(tifInputId, device, nowMs)
            channels.addAll(queried.first)
            queried.second.forEach { (k, progs) ->
                programsByChannelKey[k] = progs.toMutableList()
            }
            queried.third.forEach { (k, v) ->
                channelNameToKey[k] = v
            }
        }

        // Apply saved manual/edited frequency overrides (symbolRate, FEC, frequencyLabel) to matching channels
        val deviceFreqs = savedFrequencies.filter { it.deviceId == device.id }
        if (deviceFreqs.isNotEmpty() && channels.isNotEmpty()) {
            for (i in channels.indices) {
                val ch = channels[i]
                val tp = ch.tunerParams ?: continue
                val matchedFreq = deviceFreqs.firstOrNull { f ->
                    (tp.frequencyHz != null && kotlin.math.abs(tp.frequencyHz - f.frequencyHz) <= 500_000L)
                }
                if (matchedFreq != null) {
                    channels[i] = ch.copy(
                        tunerParams = tp.copy(
                            frequencyHz = matchedFreq.frequencyHz,
                            frequencyLabel = matchedFreq.frequencyMhzLabel,
                            symbolRate = matchedFreq.symbolRate.ifBlank { tp.symbolRate },
                            fec = matchedFreq.fec.ifBlank { tp.fec },
                            standard = matchedFreq.standard.ifBlank { tp.standard },
                        )
                    )
                }
            }
        }

        // Merge any persisted scanned channels not already present from TIF
        val existingIds = channels.map { it.id }.toHashSet()
        val existingUris = channels.mapNotNull { it.tunerParams?.tvChannelUri?.takeIf { u -> u.isNotBlank() } }.toHashSet()
        scannedChannels.filter { it.deviceId == device.id }.forEach { rec ->
            if (rec.id !in existingIds && (rec.tvChannelUri.isBlank() || rec.tvChannelUri !in existingUris)) {
                val freqEntry = deviceFreqs.firstOrNull { kotlin.math.abs(it.frequencyHz - rec.frequencyHz) <= 500_000L }
                val effectiveHz = freqEntry?.frequencyHz ?: rec.frequencyHz
                val effectiveSr = freqEntry?.symbolRate?.ifBlank { rec.symbolRate } ?: rec.symbolRate
                val effectiveFec = freqEntry?.fec?.ifBlank { rec.fec } ?: rec.fec
                val effectiveStd = freqEntry?.standard?.ifBlank { rec.standard } ?: rec.standard.ifBlank { device.standard }
                val fallbackStreamUrl = if (device.sourceKind == TunerSourceKind.ANDROID_DVB_DRIVER) {
                    "dvbdriver://${device.id}/${effectiveHz}/${rec.serviceId}"
                } else {
                    "dvb://${device.id}/${effectiveHz}/${rec.number}"
                }
                channels.add(
                    Channel(
                        id = rec.id,
                        number = rec.number,
                        name = rec.name,
                        callsign = buildCallsign(rec.name),
                        streamUrl = rec.tvChannelUri.ifBlank { fallbackStreamUrl },
                        groupTitle = effectiveStd.ifBlank { "DTV" },
                        tvgId = rec.id,
                        tvgName = rec.name,
                        tunerParams = TunerChannelParams(
                            tunerInputId = rec.tvInputId.ifBlank { device.tvInputId },
                            tvChannelUri = rec.tvChannelUri.ifBlank { null },
                            tunerDeviceId = device.id,
                            tunerDeviceName = device.name,
                            tunerDeviceModel = device.model,
                            standard = effectiveStd,
                            frequencyHz = effectiveHz.takeIf { it > 0L },
                            frequencyLabel = formatFrequencyHz(effectiveHz.takeIf { it > 0L }),
                            symbolRate = effectiveSr,
                            fec = effectiveFec,
                            virtualChannel = rec.virtualChannel,
                            realChannel = rec.realChannel.ifBlank { rec.number.toString() },
                            serviceId = rec.serviceId,
                            pmtPid = rec.pmtPid,
                        ),
                    )
                )
            }
        }
        channels.sortBy { it.number }

        val rawEpg = EpgData(
            programsByChannelKey = programsByChannelKey,
            channelNameToKey = channelNameToKey,
            isDummy = programsByChannelKey.isEmpty(),
        )
        val finalEpg = if (channels.isEmpty()) {
            rawEpg
        } else if (rawEpg.programsByChannelKey.isEmpty()) {
            DummyXmltvGenerator.generateEpgData(channels, nowMs, missingEpgBehavior)
        } else {
            DummyXmltvGenerator.fillMissingChannelsWithDummy(channels, rawEpg, nowMs, missingEpgBehavior)
        }

        return TunerLoadResult(
            channels = channels,
            epgData = finalEpg,
            device = device,
        )
    }

    /**
     * Reads the read-only list of channel names for a virtual LiveTV tuner.
     */
    fun loadVirtualTunerChannelNames(device: TunerDeviceInfo): List<String> {
        val inputId = device.tvInputId ?: return emptyList()
        val queried = queryTifChannelsAndPrograms(inputId, device, System.currentTimeMillis())
        return queried.first.map { ch ->
            val vNum = ch.tunerParams?.virtualChannel?.takeIf { it.isNotBlank() } ?: ch.number.toString()
            "$vNum  —  ${ch.name}"
        }
    }

    /**
     * Queries all TIF channels currently exposed by this tuner device (used during RF frequency scanning).
     */
    fun queryRawDeviceChannels(device: TunerDeviceInfo): List<Channel> {
        if (device.sourceKind == TunerSourceKind.ANDROID_DVB_DRIVER) return emptyList()
        val inputId = device.tvInputId ?: if (!device.isVirtualTuner) findBestMatchingTvInputId() else null
        if (inputId.isNullOrBlank()) return emptyList()
        return queryTifChannelsAndPrograms(inputId, device, System.currentTimeMillis()).first
    }

    /**
     * Probes a single RF frequency against the tuner's available Android TIF channels.
     * Matches by explicit frequency (±750 kHz), inferred physical RF channel (e.g. UHF 24),
     * or major channel number when OEM TIF hides raw RF frequency metadata.
     */
    fun probeFrequency(
        device: TunerDeviceInfo,
        freqEntry: TunerFrequencyEntry,
        availableDeviceChannels: List<Channel>,
    ): List<ScannedTunerChannelRecord> {
        if (availableDeviceChannels.isEmpty()) return emptyList()
        val expectedPhysical = inferPhysicalRfChannel(freqEntry.frequencyHz, freqEntry.standard)
        val expectedRfNum = expectedPhysical.filter { it.isDigit() }.toIntOrNull()

        val matched = availableDeviceChannels.filter { ch ->
            val tp = ch.tunerParams ?: return@filter false
            val freqMatch = tp.frequencyHz != null &&
                kotlin.math.abs(tp.frequencyHz - freqEntry.frequencyHz) <= 750_000L
            val rfNumOfChannel = tp.realChannel.filter { it.isDigit() }.toIntOrNull()
            val rfMatch = (expectedPhysical.isNotBlank() && tp.realChannel.equals(expectedPhysical, ignoreCase = true)) ||
                (expectedRfNum != null && rfNumOfChannel != null && rfNumOfChannel == expectedRfNum && tp.frequencyHz == null)
            freqMatch || rfMatch
        }
        return matched.map { ch ->
            val tp = ch.tunerParams
            ScannedTunerChannelRecord(
                id = "scan_${device.id}_${ch.id}",
                deviceId = device.id,
                frequencyHz = freqEntry.frequencyHz,
                number = ch.number,
                name = ch.name,
                virtualChannel = tp?.virtualChannel.orEmpty(),
                realChannel = tp?.realChannel?.ifBlank { expectedPhysical }.orEmpty(),
                standard = freqEntry.standard.ifBlank { tp?.standard.orEmpty() },
                symbolRate = freqEntry.symbolRate.ifBlank { tp?.symbolRate.orEmpty() },
                fec = freqEntry.fec.ifBlank { tp?.fec.orEmpty() },
                tvInputId = tp?.tunerInputId.orEmpty(),
                tvChannelUri = tp?.tvChannelUri.orEmpty(),
            )
        }
    }

    /**
     * Returns the TV's native Tuner Setup / Scan Intent if exposed by the Android TV Input service.
     */
    fun getNativeTunerSetupIntent(device: TunerDeviceInfo): Intent? = runCatching {
        if (device.sourceKind == TunerSourceKind.ANDROID_DVB_DRIVER) return null
        val tvInputManager = context.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager ?: return null
        val targetId = device.tvInputId ?: findBestMatchingTvInputId() ?: return null
        val info = tvInputManager.tvInputList.firstOrNull { it.id == targetId } ?: return null
        info.createSetupIntent()
    }.getOrNull()

    /**
     * Collects all channels associated with a specific RF [freqEntry] on [device],
     * combining persisted scanned channels with any live TIF channels matching that frequency.
     */
    fun getChannelsForFrequency(
        device: TunerDeviceInfo,
        freqEntry: TunerFrequencyEntry,
        scannedChannels: List<ScannedTunerChannelRecord>,
    ): List<ScannedTunerChannelRecord> {
        val result = LinkedHashMap<String, ScannedTunerChannelRecord>()
        scannedChannels
            .filter { it.deviceId == device.id && kotlin.math.abs(it.frequencyHz - freqEntry.frequencyHz) <= 750_000L }
            .forEach { result[it.id] = it }

        val tifChannels = queryRawDeviceChannels(device)
        probeFrequency(device, freqEntry, tifChannels).forEach { rec ->
            result.putIfAbsent(rec.id, rec)
        }
        return result.values.sortedBy { it.number }
    }

    private fun findBestMatchingTvInputId(): String? = runCatching {
        val tvInputManager = context.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
        tvInputManager?.tvInputList
            ?.firstOrNull { it.type == TvInputInfo.TYPE_TUNER }
            ?.id
    }.getOrNull()

    private fun queryTifChannelsAndPrograms(
        inputId: String,
        device: TunerDeviceInfo,
        nowMs: Long,
    ): Triple<List<Channel>, Map<String, List<Program>>, Map<String, String>> {
        val channels = mutableListOf<Channel>()
        val programsByKey = LinkedHashMap<String, List<Program>>()
        val nameToKey = LinkedHashMap<String, String>()

        val projection = arrayOf(
            TvContract.Channels._ID,
            TvContract.Channels.COLUMN_DISPLAY_NUMBER,
            TvContract.Channels.COLUMN_DISPLAY_NAME,
            TvContract.Channels.COLUMN_TYPE,
            TvContract.Channels.COLUMN_ORIGINAL_NETWORK_ID,
            TvContract.Channels.COLUMN_TRANSPORT_STREAM_ID,
            TvContract.Channels.COLUMN_SERVICE_ID,
            TvContract.Channels.COLUMN_INTERNAL_PROVIDER_DATA,
            TvContract.Channels.COLUMN_INTERNAL_PROVIDER_ID,
            TvContract.Channels.COLUMN_INTERNAL_PROVIDER_FLAG1,
            TvContract.Channels.COLUMN_INTERNAL_PROVIDER_FLAG2,
            TvContract.Channels.COLUMN_INTERNAL_PROVIDER_FLAG3,
            TvContract.Channels.COLUMN_INTERNAL_PROVIDER_FLAG4,
            TvContract.Channels.COLUMN_SERVICE_TYPE,
        )

        val selection = "${TvContract.Channels.COLUMN_INPUT_ID} = ?"
        val selectionArgs = arrayOf(inputId)

        runCatching {
            context.contentResolver.query(
                TvContract.Channels.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                null,
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(TvContract.Channels._ID)
                val numIdx = cursor.getColumnIndex(TvContract.Channels.COLUMN_DISPLAY_NUMBER)
                val nameIdx = cursor.getColumnIndex(TvContract.Channels.COLUMN_DISPLAY_NAME)
                val typeIdx = cursor.getColumnIndex(TvContract.Channels.COLUMN_TYPE)
                val onidIdx = cursor.getColumnIndex(TvContract.Channels.COLUMN_ORIGINAL_NETWORK_ID)
                val tsidIdx = cursor.getColumnIndex(TvContract.Channels.COLUMN_TRANSPORT_STREAM_ID)
                val sidIdx = cursor.getColumnIndex(TvContract.Channels.COLUMN_SERVICE_ID)
                val dataIdx = cursor.getColumnIndex(TvContract.Channels.COLUMN_INTERNAL_PROVIDER_DATA)
                val provIdIdx = cursor.getColumnIndex(TvContract.Channels.COLUMN_INTERNAL_PROVIDER_ID)
                val f1Idx = cursor.getColumnIndex(TvContract.Channels.COLUMN_INTERNAL_PROVIDER_FLAG1)
                val f2Idx = cursor.getColumnIndex(TvContract.Channels.COLUMN_INTERNAL_PROVIDER_FLAG2)
                val f3Idx = cursor.getColumnIndex(TvContract.Channels.COLUMN_INTERNAL_PROVIDER_FLAG3)
                val f4Idx = cursor.getColumnIndex(TvContract.Channels.COLUMN_INTERNAL_PROVIDER_FLAG4)
                val svcTypeIdx = cursor.getColumnIndex(TvContract.Channels.COLUMN_SERVICE_TYPE)

                var seq = 1
                while (cursor.moveToNext()) {
                    val rowId = if (idIdx >= 0) cursor.getLong(idIdx) else continue
                    val displayNumberRaw = if (numIdx >= 0) cursor.getString(numIdx).orEmpty().trim() else ""
                    val displayName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
                    val rawType = if (typeIdx >= 0) cursor.getString(typeIdx).orEmpty() else ""
                    val onid = if (onidIdx >= 0) cursor.getInt(onidIdx) else 0
                    val tsid = if (tsidIdx >= 0) cursor.getInt(tsidIdx) else 0
                    val sid = if (sidIdx >= 0) cursor.getInt(sidIdx) else 0
                    val providerBytes = if (dataIdx >= 0) cursor.getBlob(dataIdx) else null
                    val providerId = if (provIdIdx >= 0) cursor.getString(provIdIdx).orEmpty().trim() else ""
                    val providerFlags = listOf(f1Idx, f2Idx, f3Idx, f4Idx).mapNotNull { idx ->
                        if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else null
                    }
                    val serviceType = if (svcTypeIdx >= 0) cursor.getString(svcTypeIdx).orEmpty() else ""

                    val chUri = TvContract.buildChannelUri(rowId).toString()
                    val parsedNum = parsePrimaryChannelNumber(displayNumberRaw, seq)
                    val safeName = displayName.ifBlank { "Channel ${displayNumberRaw.ifBlank { parsedNum.toString() }}" }
                    val standard = mapTvContractChannelType(rawType).ifBlank { device.standard }
                    val parsedRf = parseTunerRfMetadata(
                        providerBytes = providerBytes,
                        displayNumber = displayNumberRaw,
                        standard = standard,
                        tsid = tsid,
                        serviceId = sid,
                        providerId = providerId,
                        providerFlags = providerFlags,
                    )
                    val channelKey = "tuner_${rowId}"

                    val tunerParams = TunerChannelParams(
                        tunerInputId = inputId,
                        tvChannelUri = chUri,
                        tunerDeviceId = device.id,
                        tunerDeviceName = device.name,
                        tunerDeviceModel = device.model,
                        standard = standard,
                        frequencyHz = parsedRf.frequencyHz,
                        frequencyLabel = parsedRf.frequencyLabel,
                        symbolRate = parsedRf.symbolRate,
                        fec = parsedRf.fec,
                        virtualChannel = parsedRf.virtualChannel,
                        realChannel = parsedRf.realChannel,
                        originalNetworkId = onid,
                        transportStreamId = tsid,
                        serviceId = sid,
                    )

                    val groupLabel = when {
                        serviceType == TvContract.Channels.SERVICE_TYPE_AUDIO -> "Radio ($standard)"
                        standard.isNotBlank() -> standard
                        else -> "DTV"
                    }

                    val channel = Channel(
                        id = channelKey,
                        number = parsedNum,
                        name = safeName,
                        callsign = buildCallsign(safeName),
                        streamUrl = chUri,
                        groupTitle = groupLabel,
                        tvgId = channelKey,
                        tvgName = safeName,
                        tunerParams = tunerParams,
                    )
                    channels.add(channel)
                    nameToKey[EpgData.normalizeKey(safeName)] = channelKey

                    val progs = queryTifProgramsForChannel(rowId, channelKey, nowMs)
                    if (progs.isNotEmpty()) {
                        programsByKey[channelKey] = progs
                    }
                    seq++
                }
            }
        }

        channels.sortBy { it.number }
        return Triple(channels, programsByKey, nameToKey)
    }

    private fun queryTifProgramsForChannel(
        channelRowId: Long,
        channelKey: String,
        nowMs: Long,
    ): List<Program> {
        val result = mutableListOf<Program>()
        val startMs = nowMs - 2 * 60 * 60 * 1000L
        val endMs = nowMs + 48 * 60 * 60 * 1000L
        val uri = TvContract.buildProgramsUriForChannel(channelRowId, startMs, endMs)
        val projection = arrayOf(
            TvContract.Programs.COLUMN_TITLE,
            TvContract.Programs.COLUMN_EPISODE_TITLE,
            TvContract.Programs.COLUMN_SHORT_DESCRIPTION,
            TvContract.Programs.COLUMN_LONG_DESCRIPTION,
            TvContract.Programs.COLUMN_START_TIME_UTC_MILLIS,
            TvContract.Programs.COLUMN_END_TIME_UTC_MILLIS,
            TvContract.Programs.COLUMN_CANONICAL_GENRE,
            TvContract.Programs.COLUMN_CONTENT_RATING,
        )

        runCatching {
            context.contentResolver.query(
                uri,
                projection,
                null,
                null,
                "${TvContract.Programs.COLUMN_START_TIME_UTC_MILLIS} ASC",
            )?.use { cursor ->
                val titleIdx = cursor.getColumnIndex(TvContract.Programs.COLUMN_TITLE)
                val epIdx = cursor.getColumnIndex(TvContract.Programs.COLUMN_EPISODE_TITLE)
                val shortIdx = cursor.getColumnIndex(TvContract.Programs.COLUMN_SHORT_DESCRIPTION)
                val longIdx = cursor.getColumnIndex(TvContract.Programs.COLUMN_LONG_DESCRIPTION)
                val startIdx = cursor.getColumnIndex(TvContract.Programs.COLUMN_START_TIME_UTC_MILLIS)
                val endIdx = cursor.getColumnIndex(TvContract.Programs.COLUMN_END_TIME_UTC_MILLIS)
                val genreIdx = cursor.getColumnIndex(TvContract.Programs.COLUMN_CANONICAL_GENRE)
                val ratingIdx = cursor.getColumnIndex(TvContract.Programs.COLUMN_CONTENT_RATING)

                while (cursor.moveToNext()) {
                    val title = if (titleIdx >= 0) cursor.getString(titleIdx).orEmpty().trim() else ""
                    if (title.isBlank()) continue
                    val startTime = if (startIdx >= 0) cursor.getLong(startIdx) else 0L
                    val endTime = if (endIdx >= 0) cursor.getLong(endIdx) else 0L
                    if (endTime <= startTime) continue
                    val subtitle = if (epIdx >= 0) cursor.getString(epIdx)?.trim()?.takeIf { it.isNotBlank() } else null
                    val longDesc = if (longIdx >= 0) cursor.getString(longIdx).orEmpty().trim() else ""
                    val shortDesc = if (shortIdx >= 0) cursor.getString(shortIdx).orEmpty().trim() else ""
                    val genre = if (genreIdx >= 0) {
                        cursor.getString(genreIdx).orEmpty().split(",").firstOrNull()?.trim().orEmpty()
                    } else ""
                    val ratingRaw = if (ratingIdx >= 0) cursor.getString(ratingIdx).orEmpty().trim() else ""
                    val cleanRating = ratingRaw.substringAfterLast("/").trim()

                    result.add(
                        Program(
                            channelId = channelKey,
                            title = title,
                            subtitle = subtitle,
                            description = longDesc.ifBlank { shortDesc },
                            startTimeMs = startTime,
                            endTimeMs = endTime,
                            category = genre.ifBlank { "DTV" },
                            rating = cleanRating,
                        )
                    )
                }
            }
        }
        return result
    }

    private fun scanLinuxDvbFrontends(): List<TunerDeviceInfo> {
        val found = mutableListOf<TunerDeviceInfo>()
        val dvbDir = File("/dev/dvb")
        if (dvbDir.exists() && dvbDir.isDirectory) {
            dvbDir.listFiles()?.sortedBy { it.name }?.forEach { adapter ->
                if (adapter.isDirectory && adapter.name.startsWith("adapter")) {
                    val frontends = adapter.listFiles { f -> f.name.startsWith("frontend") }.orEmpty()
                    frontends.sortedBy { it.name }.forEach { fe ->
                        val adapterNum = adapter.name.removePrefix("adapter")
                        val feNum = fe.name.removePrefix("frontend")
                        val sysModel = readSysDvbModel(adapterNum, feNum)
                        val name = sysModel.ifBlank { "Linux DVB Adapter $adapterNum" }
                        val id = "dvb:${fe.absolutePath}"
                        found.add(
                            TunerDeviceInfo(
                                id = id,
                                name = name,
                                model = "dvb${adapterNum}.frontend${feNum}",
                                standard = "DVB-T/T2 / DVB-S/S2 / DVB-C",
                                sourceKind = TunerSourceKind.LINUX_DVB,
                                dvbAdapterPath = fe.absolutePath,
                            )
                        )
                    }
                }
            }
        }

        // Also check flat Android kernel naming: /dev/dvb0.frontend0
        val devDir = File("/dev")
        if (devDir.exists() && devDir.isDirectory) {
            devDir.listFiles { f -> f.name.startsWith("dvb") && f.name.contains("frontend") }
                ?.sortedBy { it.name }
                ?.forEach { fe ->
                    val id = "dvb:${fe.absolutePath}"
                    if (found.none { it.id == id }) {
                        found.add(
                            TunerDeviceInfo(
                                id = id,
                                name = "Internal DVB Tuner (${fe.name})",
                                model = fe.name,
                                standard = "DVB-T/T2 / DVB-S/S2 / DVB-C / ISDB-T",
                                sourceKind = TunerSourceKind.LINUX_DVB,
                                dvbAdapterPath = fe.absolutePath,
                            )
                        )
                    }
                }
        }
        return found
    }

    private fun readSysDvbModel(adapterNum: String, feNum: String): String {
        val candidates = listOf(
            File("/sys/class/dvb/dvb${adapterNum}.frontend${feNum}/device/product"),
            File("/sys/class/dvb/dvb${adapterNum}.frontend${feNum}/device/name"),
            File("/sys/class/dvb/dvb${adapterNum}.frontend${feNum}/device/modalias"),
        )
        for (file in candidates) {
            val text = runCatching { if (file.canRead()) file.readText().trim() else "" }.getOrDefault("")
            if (text.isNotBlank()) return text
        }
        return ""
    }

    private fun buildTvInputModelLabel(input: TvInputInfo, pkg: String): String {
        val tvModel = buildLocalTvModelName()
        return when {
            pkg.isNotBlank() -> "$tvModel ($pkg)"
            else -> tvModel
        }
    }

    private fun inferStandardFromTvInput(inputId: String, label: String, pkg: String): String {
        val combined = "$inputId $label $pkg".lowercase(Locale.US)
        return when {
            combined.contains("isdb") -> "ISDB-T"
            combined.contains("dvb-s") || combined.contains("dvbs") || combined.contains("satellite") -> "DVB-S/S2"
            combined.contains("dvb-c") || combined.contains("dvbc") || combined.contains("cable") -> "DVB-C"
            combined.contains("dvb-t") || combined.contains("dvbt") -> "DVB-T/T2"
            combined.contains("atsc") -> "ATSC"
            combined.contains("dtmb") -> "DTMB"
            combined.contains("dvb") -> "DVB-T/C/S"
            else -> inferRegionBroadcastStandard(Locale.getDefault())
        }
    }

    companion object {
        const val ANDROID_DVB_DRIVER_DEVICE_ID = "dvbdriver:info.martinmarinov.dvbdriver"

        data class UsbDvbMatch(
            val displayName: String,
            val modelLabel: String,
            val standard: String,
        )

        data class ParsedRfMetadata(
            val frequencyHz: Long?,
            val frequencyLabel: String,
            val symbolRate: String,
            val fec: String,
            val virtualChannel: String,
            val realChannel: String,
        )

        // Known USB DVB / ISDB-T / ATSC tuner vendors & common devices
        private val KNOWN_DVB_VENDORS: Map<Int, Pair<String, String>> = mapOf(
            0x0BDA to ("Realtek RTL2832U / DVB" to "DVB-T/T2 / DVB-C"),
            0x187F to ("Siano Mobile DTV Tuner" to "ISDB-T / DVB-T"),
            0x10B8 to ("DiBcom DTV Tuner" to "ISDB-T / DVB-T"),
            0x15A4 to ("Afatech / ITE DTV Tuner" to "DVB-T/T2 / ISDB-T"),
            0x048D to ("ITE Tech IT9135/IT930x" to "DVB-T / ISDB-T"),
            0x2040 to ("Hauppauge WinTV Tuner" to "ATSC / DVB-T2 / DVB-C"),
            0x0572 to ("Geniatech / MyGica PadTV" to "DVB-T2 / ISDB-T / ATSC"),
            0x1F4D to ("Geniatech / MyGica USB DTV" to "DVB-T2 / ISDB-T / DVB-S2"),
            0x15F4 to ("Astrometa / Sony DTV" to "DVB-T2 / DVB-C / ISDB-T"),
            0x0B48 to ("TechnoTrend DVB Tuner" to "DVB-S/S2 / DVB-C / DVB-T"),
            0x734C to ("TBS Technologies DVB" to "DVB-S2 / DVB-T2 / DVB-C"),
            0x9022 to ("TeVii DVB-S2 Tuner" to "DVB-S/S2"),
            0x2659 to ("Sundtek MediaTV Tuner" to "DVB-T/T2 / DVB-C / DVB-S2 / ATSC"),
            0x0FD9 to ("Elgato EyeTV Tuner" to "DVB-T / ATSC / DVB-S"),
            0x0CCD to ("TerraTec Cinergy Tuner" to "DVB-T/T2 / DVB-C / DVB-S2"),
            0x07CA to ("AVerMedia TV Tuner" to "DVB-T / ISDB-T / ATSC"),
            0x2304 to ("Pinnacle PCTV Tuner" to "DVB-T/T2 / DVB-C / ATSC"),
            0x1B80 to ("Afatech / KWorld DTV" to "DVB-T / ISDB-T / ATSC"),
        )

        private val REALTEK_DVB_PIDS = setOf(0x2832, 0x2838, 0x2831, 0x2834, 0x2836, 0x2837, 0x283A, 0x283B)

        fun isVirtualTvInput(
            inputId: String,
            label: String,
            packageName: String,
        ): Boolean {
            val combined = "$inputId $label $packageName".lowercase(Locale.US)
            // Explicit physical hardware tuner keywords take precedence
            val hardwareKeywords = listOf(
                "dvb", "isdb", "atsc", "dtmb", "usb", "demod", "hal.tuner",
                "amlogic", "mediatek", "mtk.tv", "realtek", "broadcom", "hisilicon",
                "sony.dtv", "tcl.tv", "hisense.tv", "philips.tv", "antenna", "cable", "satellite",
            )
            if (hardwareKeywords.any { combined.contains(it) }) return false

            val virtualKeywords = listOf(
                "com.google.android.tv",
                "com.google.android.videos",
                "livetv",
                "live_tv",
                "live tv",
                "livechannels",
                "live channels",
                "virtual",
                "pluto",
                "plex",
                "tubi",
                "xumo",
                "haystack",
                "tvplus",
                "iptv",
                "ott",
                "streaming",
                "cloudtv",
            )
            return virtualKeywords.any { combined.contains(it) }
        }

        fun matchUsbDvbDevice(usb: UsbDevice): UsbDvbMatch? {
            val vid = usb.vendorId
            val pid = usb.productId
            val product = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                runCatching { usb.productName.orEmpty().trim() }.getOrDefault("")
            } else ""
            val manufacturer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                runCatching { usb.manufacturerName.orEmpty().trim() }.getOrDefault("")
            } else ""
            return matchUsbDvbDeviceRaw(vid, pid, manufacturer, product)
        }

        fun matchUsbDvbDeviceRaw(
            vendorId: Int,
            productId: Int,
            manufacturer: String,
            product: String,
        ): UsbDvbMatch? {
            val vidHex = "%04X".format(vendorId)
            val pidHex = "%04X".format(productId)
            val hexModel = "USB $vidHex:$pidHex"

            // Realtek VID (0x0BDA) also builds Wi-Fi/Ethernet/Audio adapters — require known DVB PID or DVB keyword
            if (vendorId == 0x0BDA) {
                val combined = "$manufacturer $product".lowercase(Locale.US)
                val isDvbKeyword = containsDvbKeyword(combined)
                if (productId !in REALTEK_DVB_PIDS && !isDvbKeyword) return null
            }

            val known = KNOWN_DVB_VENDORS[vendorId]
            if (known != null) {
                val displayName = product.ifBlank { known.first }
                val model = listOf(manufacturer, product, hexModel)
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString(" • ")
                val standard = inferStandardFromText("$manufacturer $product", known.second)
                return UsbDvbMatch(displayName = displayName, modelLabel = model, standard = standard)
            }

            val combined = "$manufacturer $product".lowercase(Locale.US)
            if (containsDvbKeyword(combined)) {
                val displayName = product.ifBlank { manufacturer.ifBlank { "USB TV Tuner ($vidHex:$pidHex)" } }
                val model = listOf(manufacturer, product, hexModel)
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString(" • ")
                val standard = inferStandardFromText(combined, "DVB / ISDB-T / ATSC")
                return UsbDvbMatch(displayName = displayName, modelLabel = model, standard = standard)
            }

            return null
        }

        private fun containsDvbKeyword(lower: String): Boolean {
            return lower.contains("dvb") ||
                lower.contains("isdb") ||
                lower.contains("atsc") ||
                lower.contains("dtmb") ||
                lower.contains("tv tuner") ||
                lower.contains("padtv") ||
                lower.contains("mygica") ||
                lower.contains("wintv") ||
                lower.contains("rtl283") ||
                lower.contains("siano")
        }

        private fun inferStandardFromText(text: String, fallback: String): String {
            val l = text.lowercase(Locale.US)
            return when {
                l.contains("isdb-t") || l.contains("isdbt") || l.contains("isdb") -> "ISDB-T"
                l.contains("dvb-s2") || l.contains("dvbs2") -> "DVB-S2"
                l.contains("dvb-s") || l.contains("dvbs") -> "DVB-S"
                l.contains("dvb-t2") || l.contains("dvbt2") -> "DVB-T2"
                l.contains("dvb-t") || l.contains("dvbt") -> "DVB-T"
                l.contains("dvb-c") || l.contains("dvbc") -> "DVB-C"
                l.contains("atsc") -> "ATSC"
                l.contains("dtmb") -> "DTMB"
                else -> fallback
            }
        }

        fun mapTvContractChannelType(type: String): String = when (type) {
            TvContract.Channels.TYPE_DVB_T -> "DVB-T"
            TvContract.Channels.TYPE_DVB_T2 -> "DVB-T2"
            TvContract.Channels.TYPE_DVB_S -> "DVB-S"
            TvContract.Channels.TYPE_DVB_S2 -> "DVB-S2"
            TvContract.Channels.TYPE_DVB_C -> "DVB-C"
            TvContract.Channels.TYPE_DVB_C2 -> "DVB-C2"
            TvContract.Channels.TYPE_ISDB_T -> "ISDB-T"
            TvContract.Channels.TYPE_ISDB_TB -> "ISDB-Tb"
            TvContract.Channels.TYPE_ISDB_S -> "ISDB-S"
            TvContract.Channels.TYPE_ISDB_C -> "ISDB-C"
            TvContract.Channels.TYPE_ATSC_T -> "ATSC"
            TvContract.Channels.TYPE_ATSC_C -> "ATSC-C"
            TvContract.Channels.TYPE_ATSC_M_H -> "ATSC-M/H"
            TvContract.Channels.TYPE_DTMB -> "DTMB"
            else -> ""
        }

        fun inferRegionBroadcastStandard(locale: Locale): String = when (locale.country.uppercase(Locale.US)) {
            "BR", "AR", "CL", "PE", "EC", "UY", "PY", "BO", "VE", "CR", "PH", "JP" -> "ISDB-T"
            "US", "CA", "MX", "KR" -> "ATSC"
            "CN", "HK", "MO" -> "DTMB"
            else -> "DVB-T/T2"
        }

        fun parsePrimaryChannelNumber(displayNumber: String, fallback: Int): Int {
            val major = displayNumber.trim()
                .substringBefore(".")
                .substringBefore("-")
                .filter { it.isDigit() }
            return major.toIntOrNull()?.takeIf { it > 0 } ?: fallback
        }

        fun formatFrequencyHz(freqHz: Long?): String {
            if (freqHz == null || freqHz <= 0L) return ""
            val normalizedHz = when {
                freqHz < 1_000L -> freqHz * 1_000_000L     // MHz value passed directly
                freqHz < 2_000_000L -> freqHz * 1_000L     // kHz value passed directly
                else -> freqHz                              // already Hz
            }
            val mhz = normalizedHz / 1_000_000.0
            return String.format(Locale.US, "%.3f MHz", mhz)
        }

        fun parseTunerRfMetadata(
            providerBytes: ByteArray?,
            displayNumber: String,
            standard: String,
            tsid: Int,
            serviceId: Int,
            providerId: String = "",
            providerFlags: List<Long> = emptyList(),
        ): ParsedRfMetadata {
            val rawText = buildString {
                if (providerBytes != null) {
                    runCatching { append(String(providerBytes, Charsets.UTF_8)) }
                }
                if (providerId.isNotBlank()) {
                    append(' ')
                    append(providerId)
                }
            }

            val freqMatch = Regex(
                """(?i)(?:freq(?:uency)?(?:_?hz|_?khz|_?mhz)?)["']?\s*[:=]\s*["']?([0-9]+(?:\.[0-9]+)?)"""
            ).find(rawText)?.groupValues?.getOrNull(1)
            var freqHz: Long? = freqMatch?.let { raw ->
                val asDouble = raw.toDoubleOrNull() ?: return@let null
                when {
                    asDouble < 2_000.0 -> (asDouble * 1_000_000.0).toLong()
                    asDouble < 2_000_000.0 -> (asDouble * 1_000.0).toLong()
                    else -> asDouble.toLong()
                }
            }

            // Fallback 1: check Android TV internal_provider_flag1..4 for Hz/kHz broadcast frequencies
            if (freqHz == null) {
                for (flag in providerFlags) {
                    when {
                        flag in 47_000_000L..900_000_000L -> { freqHz = flag; break }
                        flag in 47_000L..900_000L -> { freqHz = flag * 1_000L; break }
                    }
                }
            }

            // Fallback 2: scan binary internal_provider_data for 32-bit LE/BE broadcast frequency ints
            if (freqHz == null && providerBytes != null && providerBytes.size >= 4) {
                freqHz = extractBinaryFrequencyHz(providerBytes)
            }

            val symMatch = Regex(
                """(?i)(?:symbol_?rate|srate|sr)["']?\s*[:=]\s*["']?([0-9]+)"""
            ).find(rawText)?.groupValues?.getOrNull(1)
            val symbolRate = symMatch?.toLongOrNull()?.let { sr ->
                if (sr >= 100_000L) "${sr / 1000L} kS/s" else "$sr kS/s"
            } ?: ""

            val fecMatch = Regex(
                """(?i)(?:fec(?:_?inner|_?rate)?)["']?\s*[:=]\s*["']?([0-9]+/[0-9]+|auto|[0-9]+_[0-9]+)"""
            ).find(rawText)?.groupValues?.getOrNull(1)
                ?.replace('_', '/')
                ?.uppercase(Locale.US)
                ?: ""

            val rfChMatch = Regex(
                """(?i)(?:physical_?channel|real_?channel|rf_?channel|channel_?number)["']?\s*[:=]\s*(?:"([^"]+)"|'([^']+)'|([A-Za-z0-9.\-]+))"""
            ).find(rawText)?.let { m ->
                (m.groupValues[1].ifBlank { m.groupValues[2] }.ifBlank { m.groupValues[3] }).trim()
            }

            val hasVirtual = displayNumber.contains('.') || displayNumber.contains('-') ||
                (!rfChMatch.isNullOrBlank() && rfChMatch != displayNumber && displayNumber.isNotBlank())
            val virtualChannel = if (hasVirtual) displayNumber else ""

            val flagPhysicalCh = providerFlags.firstOrNull { it in 2L..69L }?.let { "UHF $it" }.orEmpty()

            val realChannel = when {
                !rfChMatch.isNullOrBlank() -> rfChMatch
                freqHz != null -> inferPhysicalRfChannel(freqHz, standard)
                    .ifBlank { displayNumber.substringBefore('.').substringBefore('-') }
                flagPhysicalCh.isNotBlank() -> flagPhysicalCh
                tsid > 0 && serviceId > 0 -> "TS $tsid / SID $serviceId"
                displayNumber.isNotBlank() -> displayNumber.substringBefore('.').substringBefore('-')
                else -> ""
            }

            return ParsedRfMetadata(
                frequencyHz = freqHz,
                frequencyLabel = formatFrequencyHz(freqHz),
                symbolRate = symbolRate,
                fec = fecMatch,
                virtualChannel = virtualChannel,
                realChannel = realChannel,
            )
        }

        /**
         * Scans raw binary OEM `internal_provider_data` for aligned 32-bit LE or BE integers
         * in standard VHF/UHF broadcast bands (47–900 MHz in Hz or kHz).
         */
        fun extractBinaryFrequencyHz(bytes: ByteArray): Long? {
            if (bytes.size < 4) return null
            for (i in 0..(bytes.size - 4)) {
                val le = ((bytes[i].toInt() and 0xFF)) or
                    ((bytes[i + 1].toInt() and 0xFF) shl 8) or
                    ((bytes[i + 2].toInt() and 0xFF) shl 16) or
                    ((bytes[i + 3].toInt() and 0xFF) shl 24)
                val leLong = le.toLong() and 0xFFFFFFFFL
                if (leLong in 47_000_000L..900_000_000L && (leLong % 1_000L == 0L)) return leLong

                val be = ((bytes[i].toInt() and 0xFF) shl 24) or
                    ((bytes[i + 1].toInt() and 0xFF) shl 16) or
                    ((bytes[i + 2].toInt() and 0xFF) shl 8) or
                    (bytes[i + 3].toInt() and 0xFF)
                val beLong = be.toLong() and 0xFFFFFFFFL
                if (beLong in 47_000_000L..900_000_000L && (beLong % 1_000L == 0L)) return beLong
            }
            for (i in 0..(bytes.size - 4)) {
                val le = ((bytes[i].toInt() and 0xFF)) or
                    ((bytes[i + 1].toInt() and 0xFF) shl 8) or
                    ((bytes[i + 2].toInt() and 0xFF) shl 16) or
                    ((bytes[i + 3].toInt() and 0xFF) shl 24)
                val leLong = le.toLong() and 0xFFFFFFFFL
                if (leLong in 47_000L..900_000L && (leLong % 100L == 0L || leLong % 143L == 0L || leLong % 1000L == 143L)) {
                    return leLong * 1_000L
                }
            }
            return null
        }

        fun inferPhysicalRfChannel(freqHz: Long, standard: String): String {
            val mhz = freqHz / 1_000_000.0
            val std = standard.uppercase(Locale.US)
            return when {
                // ISDB-T / ATSC 6 MHz UHF channels (14..69 -> 473..803 MHz)
                (std.contains("ISDB") || std.contains("ATSC")) && mhz in 470.0..806.0 -> {
                    val ch = 14 + ((mhz - 473.0) / 6.0).toInt().coerceAtLeast(0)
                    "UHF $ch"
                }
                // DVB-T/T2 8 MHz UHF channels (21..69 -> 474..858 MHz)
                std.contains("DVB-T") && mhz in 470.0..862.0 -> {
                    val ch = 21 + ((mhz - 474.0) / 8.0).toInt().coerceAtLeast(0)
                    "UHF $ch"
                }
                else -> ""
            }
        }

        fun buildLocalTvModelName(): String {
            val mfg = Build.MANUFACTURER?.trim().orEmpty()
            val model = Build.MODEL?.trim().orEmpty()
            return when {
                mfg.isBlank() && model.isBlank() -> "Android TV"
                model.startsWith(mfg, ignoreCase = true) -> model
                mfg.isBlank() -> model
                else -> "${mfg.replaceFirstChar { it.titlecase(Locale.US) }} $model"
            }
        }

        fun buildLocalTvServerStats(
            device: TunerDeviceInfo?,
            channel: Channel?,
            strings: AppStrings,
        ): ServerStatsInfo {
            val tvName = buildLocalTvModelName()
            val osInfo = "Android TV ${Build.VERSION.RELEASE ?: ""} (API ${Build.VERSION.SDK_INT})".trim()
            val country = Locale.getDefault().displayCountry.takeIf { it.isNotBlank() }
            val location = if (country != null) "${strings.tunerLocalTvLocation} ($country)" else strings.tunerLocalTvLocation
            val std = channel?.tunerParams?.standard?.takeIf { it.isNotBlank() }
                ?: device?.standard?.takeIf { it.isNotBlank() }
                ?: "DTV"
            val deviceDisplay = when {
                channel?.tunerParams?.tunerDeviceName?.isNotBlank() == true -> {
                    val n = channel.tunerParams.tunerDeviceName
                    val m = channel.tunerParams.tunerDeviceModel
                    if (m.isBlank() || n.contains(m, ignoreCase = true)) n else "$n ($m)"
                }
                device != null -> device.displayNameWithModel
                else -> strings.statsUnavailable
            }

            return ServerStatsInfo(
                serverName = tvName,
                operatingSystem = osInfo,
                ipAddress = "", // Intentionally hidden for Internal Tuner
                location = location,
                isp = "",       // Intentionally hidden for Internal Tuner
                contentType = "MPEG-TS ($std)",
                deviceName = deviceDisplay,
            )
        }

        fun buildTunerStatsInfo(
            channel: Channel,
            device: TunerDeviceInfo?,
            strings: AppStrings,
        ): TunerStatsInfo {
            val tp = channel.tunerParams
            val deviceDisplay = when {
                tp != null && tp.tunerDeviceName.isNotBlank() -> {
                    if (tp.tunerDeviceModel.isBlank() || tp.tunerDeviceName.contains(tp.tunerDeviceModel, ignoreCase = true)) {
                        tp.tunerDeviceName
                    } else {
                        "${tp.tunerDeviceName} (${tp.tunerDeviceModel})"
                    }
                }
                device != null -> device.displayNameWithModel
                else -> strings.statsUnavailable
            }
            return TunerStatsInfo(
                frequency = tp?.frequencyLabel?.ifBlank { strings.statsUnavailable } ?: strings.statsUnavailable,
                symbolRate = tp?.symbolRate?.ifBlank { strings.statsUnavailable } ?: strings.statsUnavailable,
                fec = tp?.fec?.ifBlank { strings.statsUnavailable } ?: strings.statsUnavailable,
                virtualChannel = tp?.virtualChannel.orEmpty(),
                realChannel = tp?.realChannel?.ifBlank { channel.number.toString() } ?: channel.number.toString(),
                standard = tp?.standard?.ifBlank { device?.standard.orEmpty() } ?: device?.standard.orEmpty(),
                deviceDisplay = deviceDisplay,
            )
        }

        private fun buildCallsign(name: String): String {
            val letters = name.uppercase(Locale.US).filter { it.isLetterOrDigit() }
            return letters.take(5).ifBlank { "DTV" }
        }
    }
}
