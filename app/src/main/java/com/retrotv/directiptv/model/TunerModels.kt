package com.retrotv.directiptv.model

enum class TunerSourceKind {
    ANDROID_TV_INPUT,
    LINUX_DVB,
    USB_DVB,
    ANDROID_TUNER_HAL,
}

/**
 * Represents a detected built-in or USB-connected digital TV tuner
 * (DVB-T, DVB-T2, DVB-S, DVB-S2, DVB-C, ISDB-T, ATSC, DTMB, etc.).
 */
data class TunerDeviceInfo(
    val id: String,
    val name: String,
    val model: String,
    val standard: String,
    val sourceKind: TunerSourceKind,
    val tvInputId: String? = null,
    val usbVendorId: Int? = null,
    val usbProductId: Int? = null,
    val dvbAdapterPath: String? = null,
) {
    val displayNameWithModel: String
        get() = when {
            model.isBlank() || model.equals(name, ignoreCase = true) -> name
            name.contains(model, ignoreCase = true) -> name
            else -> "$name ($model)"
        }
}

/**
 * RF broadcast tuning parameters for a channel provided by an internal or USB TV tuner.
 */
data class TunerChannelParams(
    val tunerInputId: String? = null,
    val tvChannelUri: String? = null,
    val tunerDeviceId: String = "",
    val tunerDeviceName: String = "",
    val tunerDeviceModel: String = "",
    val standard: String = "",
    val frequencyHz: Long? = null,
    val frequencyLabel: String = "",
    val symbolRate: String = "",
    val fec: String = "",
    val virtualChannel: String = "",
    val realChannel: String = "",
    val originalNetworkId: Int = 0,
    val transportStreamId: Int = 0,
    val serviceId: Int = 0,
)
