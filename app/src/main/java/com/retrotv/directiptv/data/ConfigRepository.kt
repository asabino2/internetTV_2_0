package com.retrotv.directiptv.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.retrotv.directiptv.model.AppConfig
import com.retrotv.directiptv.model.M3uSourceMode
import com.retrotv.directiptv.model.MissingEpgBehavior
import com.retrotv.directiptv.model.PlaylistProfile
import com.retrotv.directiptv.model.ScannedTunerChannelRecord
import com.retrotv.directiptv.model.TunerFrequencyEntry
import com.retrotv.directiptv.model.XmltvSourceMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.configDataStore by preferencesDataStore(name = "retrotv_iptv_config")

class ConfigRepository(private val context: Context) {

    private object Keys {
        val M3U_MODE = stringPreferencesKey("m3u_mode")
        val M3U_URL = stringPreferencesKey("m3u_url")
        val M3U_USERNAME = stringPreferencesKey("m3u_username")
        val M3U_PASSWORD = stringPreferencesKey("m3u_password")
        val M3U_FILE_URI = stringPreferencesKey("m3u_file_uri")
        val M3U_FILE_NAME = stringPreferencesKey("m3u_file_name")
        val XMLTV_MODE = stringPreferencesKey("xmltv_mode")
        val XMLTV_URL = stringPreferencesKey("xmltv_url")
        val XMLTV_USERNAME = stringPreferencesKey("xmltv_username")
        val XMLTV_PASSWORD = stringPreferencesKey("xmltv_password")
        val XMLTV_FILE_URI = stringPreferencesKey("xmltv_file_uri")
        val XMLTV_FILE_NAME = stringPreferencesKey("xmltv_file_name")
        val MISSING_EPG_BEHAVIOR = stringPreferencesKey("missing_epg_behavior")
        val LAST_CHANNEL_INDEX = intPreferencesKey("last_channel_index")
        val SETUP_COMPLETED = booleanPreferencesKey("setup_completed")
        val APP_LANGUAGE_CODE = stringPreferencesKey("app_language_code")
        val APP_THEME_ID = stringPreferencesKey("app_theme_id")
        val SELECTED_TUNER_DEVICE_ID = stringPreferencesKey("selected_tuner_device_id")
        val TUNER_FREQUENCIES_JSON = stringPreferencesKey("tuner_frequencies_json")
        val SCANNED_TUNER_CHANNELS_JSON = stringPreferencesKey("scanned_tuner_channels_json")
        val PLAYLIST_PROFILES_JSON = stringPreferencesKey("playlist_profiles_json")
        val ACTIVE_PROFILE_ID = stringPreferencesKey("active_profile_id")
    }

    val configFlow: Flow<AppConfig> = context.configDataStore.data.map { prefs ->
        val legacyM3uMode = prefs[Keys.M3U_MODE]?.let { runCatching { M3uSourceMode.valueOf(it) }.getOrNull() }
            ?: M3uSourceMode.URL
        val legacyM3uUrl = prefs[Keys.M3U_URL].orEmpty()
        val legacyM3uUser = prefs[Keys.M3U_USERNAME].orEmpty()
        val legacyM3uPass = prefs[Keys.M3U_PASSWORD].orEmpty()
        val legacyM3uFileUri = prefs[Keys.M3U_FILE_URI].orEmpty()
        val legacyM3uFileName = prefs[Keys.M3U_FILE_NAME].orEmpty()
        val legacyXmltvMode = prefs[Keys.XMLTV_MODE]?.let { runCatching { XmltvSourceMode.valueOf(it) }.getOrNull() }
            ?: XmltvSourceMode.DUMMY
        val legacyXmltvUrl = prefs[Keys.XMLTV_URL].orEmpty()
        val legacyXmltvUser = prefs[Keys.XMLTV_USERNAME].orEmpty()
        val legacyXmltvPass = prefs[Keys.XMLTV_PASSWORD].orEmpty()
        val legacyXmltvFileUri = prefs[Keys.XMLTV_FILE_URI].orEmpty()
        val legacyXmltvFileName = prefs[Keys.XMLTV_FILE_NAME].orEmpty()
        val legacyMissingEpg = prefs[Keys.MISSING_EPG_BEHAVIOR]?.let {
            runCatching { MissingEpgBehavior.valueOf(it) }.getOrNull()
        } ?: MissingEpgBehavior.DUMMY_EPG
        val legacyLastChannel = prefs[Keys.LAST_CHANNEL_INDEX] ?: 0
        val setupCompleted = prefs[Keys.SETUP_COMPLETED] ?: false
        val languageCode = prefs[Keys.APP_LANGUAGE_CODE].orEmpty()
        val themeId = prefs[Keys.APP_THEME_ID].orEmpty()
        val selectedTunerDeviceId = prefs[Keys.SELECTED_TUNER_DEVICE_ID].orEmpty()
        val savedFrequencies = TunerFrequencyEntry.deserializeList(prefs[Keys.TUNER_FREQUENCIES_JSON])
        val savedScannedChannels = ScannedTunerChannelRecord.deserializeList(prefs[Keys.SCANNED_TUNER_CHANNELS_JSON])

        val rawSavedProfiles = PlaylistProfile.deserializeList(prefs[Keys.PLAYLIST_PROFILES_JSON])
        val savedActiveId = prefs[Keys.ACTIVE_PROFILE_ID].orEmpty()

        // v1.6.0: Demo & Internal Tuner are fixed playlists; exclude any legacy persisted fixed entries from user profiles
        val userProfiles = rawSavedProfiles.filterNot { it.isFixed }
        val legacyWasDemoActive = savedActiveId == PlaylistProfile.FIXED_DEMO_PROFILE_ID ||
            rawSavedProfiles.firstOrNull { it.id == savedActiveId }?.isFixedDemo == true ||
            (savedActiveId.isBlank() && legacyM3uMode == M3uSourceMode.DEMO && setupCompleted)
        val isInternalTunerActive = savedActiveId == PlaylistProfile.FIXED_TUNER_PROFILE_ID ||
            (savedActiveId.isBlank() && legacyM3uMode == M3uSourceMode.INTERNAL_TUNER && setupCompleted)

        when {
            isInternalTunerActive -> AppConfig(
                m3uMode = M3uSourceMode.INTERNAL_TUNER,
                xmltvMode = XmltvSourceMode.DUMMY,
                missingEpgBehavior = legacyMissingEpg,
                lastChannelIndex = legacyLastChannel,
                hasCompletedInitialSetup = setupCompleted,
                appLanguageCode = languageCode,
                appThemeId = themeId,
                selectedTunerDeviceId = selectedTunerDeviceId,
                tunerFrequencies = savedFrequencies,
                scannedTunerChannels = savedScannedChannels,
                profiles = userProfiles,
                activeProfileId = PlaylistProfile.FIXED_TUNER_PROFILE_ID,
            )

            legacyWasDemoActive -> AppConfig(
                m3uMode = M3uSourceMode.DEMO,
                xmltvMode = XmltvSourceMode.DUMMY,
                missingEpgBehavior = legacyMissingEpg,
                lastChannelIndex = legacyLastChannel,
                hasCompletedInitialSetup = setupCompleted,
                appLanguageCode = languageCode,
                appThemeId = themeId,
                selectedTunerDeviceId = selectedTunerDeviceId,
                tunerFrequencies = savedFrequencies,
                scannedTunerChannels = savedScannedChannels,
                profiles = userProfiles,
                activeProfileId = PlaylistProfile.FIXED_DEMO_PROFILE_ID,
            )

            userProfiles.isNotEmpty() -> {
                val active = userProfiles.firstOrNull { it.id == savedActiveId } ?: userProfiles.first()
                AppConfig(
                    m3uMode = active.m3uMode,
                    m3uUrl = active.m3uUrl,
                    m3uUsername = active.m3uUsername,
                    m3uPassword = active.m3uPassword,
                    m3uFileUri = active.m3uFileUri,
                    m3uFileName = active.m3uFileName,
                    xmltvMode = active.xmltvMode,
                    xmltvUrl = active.xmltvUrl,
                    xmltvUsername = active.xmltvUsername,
                    xmltvPassword = active.xmltvPassword,
                    xmltvFileUri = active.xmltvFileUri,
                    xmltvFileName = active.xmltvFileName,
                    missingEpgBehavior = active.missingEpgBehavior,
                    lastChannelIndex = active.lastChannelIndex,
                    hasCompletedInitialSetup = setupCompleted,
                    appLanguageCode = languageCode,
                    appThemeId = themeId,
                    selectedTunerDeviceId = selectedTunerDeviceId,
                    tunerFrequencies = savedFrequencies,
                    scannedTunerChannels = savedScannedChannels,
                    profiles = userProfiles,
                    activeProfileId = active.id,
                )
            }

            else -> {
                // Automatic migration from v0.x single-playlist configuration
                val legacyValid = when (legacyM3uMode) {
                    M3uSourceMode.DEMO, M3uSourceMode.INTERNAL_TUNER -> false
                    M3uSourceMode.URL -> legacyM3uUrl.isNotBlank()
                    M3uSourceMode.FILE -> legacyM3uFileUri.isNotBlank()
                }
                val migratedProfiles = if (legacyValid) {
                    val migratedName = when (legacyM3uMode) {
                        M3uSourceMode.FILE -> legacyM3uFileName.ifBlank { "Playlist 1" }
                        else -> "Playlist 1"
                    }
                    listOf(
                        PlaylistProfile(
                            id = "default-profile",
                            name = migratedName,
                            m3uMode = legacyM3uMode,
                            m3uUrl = legacyM3uUrl,
                            m3uUsername = legacyM3uUser,
                            m3uPassword = legacyM3uPass,
                            m3uFileUri = legacyM3uFileUri,
                            m3uFileName = legacyM3uFileName,
                            xmltvMode = legacyXmltvMode,
                            xmltvUrl = legacyXmltvUrl,
                            xmltvUsername = legacyXmltvUser,
                            xmltvPassword = legacyXmltvPass,
                            xmltvFileUri = legacyXmltvFileUri,
                            xmltvFileName = legacyXmltvFileName,
                            missingEpgBehavior = legacyMissingEpg,
                            lastChannelIndex = legacyLastChannel,
                        )
                    )
                } else {
                    emptyList()
                }

                AppConfig(
                    m3uMode = legacyM3uMode,
                    m3uUrl = legacyM3uUrl,
                    m3uUsername = legacyM3uUser,
                    m3uPassword = legacyM3uPass,
                    m3uFileUri = legacyM3uFileUri,
                    m3uFileName = legacyM3uFileName,
                    xmltvMode = legacyXmltvMode,
                    xmltvUrl = legacyXmltvUrl,
                    xmltvUsername = legacyXmltvUser,
                    xmltvPassword = legacyXmltvPass,
                    xmltvFileUri = legacyXmltvFileUri,
                    xmltvFileName = legacyXmltvFileName,
                    missingEpgBehavior = legacyMissingEpg,
                    lastChannelIndex = legacyLastChannel,
                    hasCompletedInitialSetup = setupCompleted,
                    appLanguageCode = languageCode,
                    appThemeId = themeId,
                    selectedTunerDeviceId = selectedTunerDeviceId,
                    tunerFrequencies = savedFrequencies,
                    scannedTunerChannels = savedScannedChannels,
                    profiles = migratedProfiles,
                    activeProfileId = migratedProfiles.firstOrNull()?.id.orEmpty(),
                )
            }
        }
    }

    suspend fun readConfig(): AppConfig = configFlow.first()

    suspend fun saveConfig(config: AppConfig) {
        context.configDataStore.edit { prefs ->
            prefs[Keys.M3U_MODE] = config.m3uMode.name
            prefs[Keys.M3U_URL] = config.m3uUrl
            prefs[Keys.M3U_USERNAME] = config.m3uUsername
            prefs[Keys.M3U_PASSWORD] = config.m3uPassword
            prefs[Keys.M3U_FILE_URI] = config.m3uFileUri
            prefs[Keys.M3U_FILE_NAME] = config.m3uFileName
            prefs[Keys.XMLTV_MODE] = config.xmltvMode.name
            prefs[Keys.XMLTV_URL] = config.xmltvUrl
            prefs[Keys.XMLTV_USERNAME] = config.xmltvUsername
            prefs[Keys.XMLTV_PASSWORD] = config.xmltvPassword
            prefs[Keys.XMLTV_FILE_URI] = config.xmltvFileUri
            prefs[Keys.XMLTV_FILE_NAME] = config.xmltvFileName
            prefs[Keys.MISSING_EPG_BEHAVIOR] = config.missingEpgBehavior.name
            prefs[Keys.LAST_CHANNEL_INDEX] = config.lastChannelIndex
            prefs[Keys.SETUP_COMPLETED] = config.hasCompletedInitialSetup
            prefs[Keys.APP_LANGUAGE_CODE] = config.appLanguageCode
            prefs[Keys.APP_THEME_ID] = config.appThemeId
            prefs[Keys.SELECTED_TUNER_DEVICE_ID] = config.selectedTunerDeviceId
            prefs[Keys.TUNER_FREQUENCIES_JSON] = TunerFrequencyEntry.serializeList(config.tunerFrequencies)
            prefs[Keys.SCANNED_TUNER_CHANNELS_JSON] = ScannedTunerChannelRecord.serializeList(config.scannedTunerChannels)
            prefs[Keys.PLAYLIST_PROFILES_JSON] = PlaylistProfile.serializeList(config.profiles.filterNot { it.isFixed })
            prefs[Keys.ACTIVE_PROFILE_ID] = config.activeProfileId
        }
    }

    suspend fun saveLastChannelIndex(index: Int) {
        context.configDataStore.edit { prefs ->
            prefs[Keys.LAST_CHANNEL_INDEX] = index
            val existing = PlaylistProfile.deserializeList(prefs[Keys.PLAYLIST_PROFILES_JSON])
            val activeId = prefs[Keys.ACTIVE_PROFILE_ID].orEmpty()
            if (existing.isNotEmpty() && activeId.isNotBlank()) {
                val updated = existing.map { p ->
                    if (p.id == activeId) p.copy(lastChannelIndex = index) else p
                }
                prefs[Keys.PLAYLIST_PROFILES_JSON] = PlaylistProfile.serializeList(updated)
            }
        }
    }

    suspend fun saveLanguageCode(languageCode: String) {
        context.configDataStore.edit { prefs ->
            prefs[Keys.APP_LANGUAGE_CODE] = languageCode
        }
    }

    suspend fun saveThemeId(themeId: String) {
        context.configDataStore.edit { prefs ->
            prefs[Keys.APP_THEME_ID] = themeId
        }
    }

    suspend fun saveSelectedTunerDeviceId(deviceId: String) {
        context.configDataStore.edit { prefs ->
            prefs[Keys.SELECTED_TUNER_DEVICE_ID] = deviceId
        }
    }

    suspend fun saveTunerScanData(
        frequencies: List<TunerFrequencyEntry>,
        scannedChannels: List<ScannedTunerChannelRecord>,
    ) {
        context.configDataStore.edit { prefs ->
            prefs[Keys.TUNER_FREQUENCIES_JSON] = TunerFrequencyEntry.serializeList(frequencies)
            prefs[Keys.SCANNED_TUNER_CHANNELS_JSON] = ScannedTunerChannelRecord.serializeList(scannedChannels)
        }
    }
}
