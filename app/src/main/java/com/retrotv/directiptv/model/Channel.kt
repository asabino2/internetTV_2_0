package com.retrotv.directiptv.model

data class Channel(
    val id: String,
    val number: Int,
    val name: String,
    val callsign: String,
    val streamUrl: String,
    val logoUrl: String? = null,
    val groupTitle: String = "Geral",
    val tvgId: String = "",
    val tvgName: String = "",
    val userAgent: String? = null,
    val referrer: String? = null,
    val tunerParams: TunerChannelParams? = null,
) {
    val isTunerChannel: Boolean
        get() = tunerParams != null
}
