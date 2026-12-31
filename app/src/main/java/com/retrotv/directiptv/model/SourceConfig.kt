package com.retrotv.directiptv.model

enum class M3uSourceMode {
    URL,
    FILE,
    DEMO,
}

enum class XmltvSourceMode {
    DUMMY,
    URL,
    FILE,
}

data class AppConfig(
    val m3uMode: M3uSourceMode = M3uSourceMode.URL,
    val m3uUrl: String = "",
    val m3uFileUri: String = "",
    val m3uFileName: String = "",
    val xmltvMode: XmltvSourceMode = XmltvSourceMode.DUMMY,
    val xmltvUrl: String = "",
    val xmltvFileUri: String = "",
    val xmltvFileName: String = "",
    val lastChannelIndex: Int = 0,
    val hasCompletedInitialSetup: Boolean = false,
    /** Empty string means auto-detect from device locale (falling back to English). */
    val appLanguageCode: String = "",
) {
    fun hasValidM3uSource(): Boolean = when (m3uMode) {
        M3uSourceMode.DEMO -> true
        M3uSourceMode.URL -> m3uUrl.isNotBlank()
        M3uSourceMode.FILE -> m3uFileUri.isNotBlank()
    }

    fun hasValidXmltvSource(): Boolean = when (xmltvMode) {
        XmltvSourceMode.DUMMY -> false
        XmltvSourceMode.URL -> xmltvUrl.isNotBlank()
        XmltvSourceMode.FILE -> xmltvFileUri.isNotBlank()
    }
}
