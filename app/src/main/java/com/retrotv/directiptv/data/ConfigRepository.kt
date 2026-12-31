package com.retrotv.directiptv.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.retrotv.directiptv.model.AppConfig
import com.retrotv.directiptv.model.M3uSourceMode
import com.retrotv.directiptv.model.XmltvSourceMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.configDataStore by preferencesDataStore(name = "retrotv_iptv_config")

class ConfigRepository(private val context: Context) {

    private object Keys {
        val M3U_MODE = stringPreferencesKey("m3u_mode")
        val M3U_URL = stringPreferencesKey("m3u_url")
        val M3U_FILE_URI = stringPreferencesKey("m3u_file_uri")
        val M3U_FILE_NAME = stringPreferencesKey("m3u_file_name")
        val XMLTV_MODE = stringPreferencesKey("xmltv_mode")
        val XMLTV_URL = stringPreferencesKey("xmltv_url")
        val XMLTV_FILE_URI = stringPreferencesKey("xmltv_file_uri")
        val XMLTV_FILE_NAME = stringPreferencesKey("xmltv_file_name")
        val LAST_CHANNEL_INDEX = intPreferencesKey("last_channel_index")
        val SETUP_COMPLETED = booleanPreferencesKey("setup_completed")
        val APP_LANGUAGE_CODE = stringPreferencesKey("app_language_code")
    }

    val configFlow: Flow<AppConfig> = context.configDataStore.data.map { prefs ->
        AppConfig(
            m3uMode = prefs[Keys.M3U_MODE]?.let { runCatching { M3uSourceMode.valueOf(it) }.getOrNull() }
                ?: M3uSourceMode.URL,
            m3uUrl = prefs[Keys.M3U_URL].orEmpty(),
            m3uFileUri = prefs[Keys.M3U_FILE_URI].orEmpty(),
            m3uFileName = prefs[Keys.M3U_FILE_NAME].orEmpty(),
            xmltvMode = prefs[Keys.XMLTV_MODE]?.let { runCatching { XmltvSourceMode.valueOf(it) }.getOrNull() }
                ?: XmltvSourceMode.DUMMY,
            xmltvUrl = prefs[Keys.XMLTV_URL].orEmpty(),
            xmltvFileUri = prefs[Keys.XMLTV_FILE_URI].orEmpty(),
            xmltvFileName = prefs[Keys.XMLTV_FILE_NAME].orEmpty(),
            lastChannelIndex = prefs[Keys.LAST_CHANNEL_INDEX] ?: 0,
            hasCompletedInitialSetup = prefs[Keys.SETUP_COMPLETED] ?: false,
            appLanguageCode = prefs[Keys.APP_LANGUAGE_CODE].orEmpty(),
        )
    }

    suspend fun readConfig(): AppConfig = configFlow.first()

    suspend fun saveConfig(config: AppConfig) {
        context.configDataStore.edit { prefs ->
            prefs[Keys.M3U_MODE] = config.m3uMode.name
            prefs[Keys.M3U_URL] = config.m3uUrl
            prefs[Keys.M3U_FILE_URI] = config.m3uFileUri
            prefs[Keys.M3U_FILE_NAME] = config.m3uFileName
            prefs[Keys.XMLTV_MODE] = config.xmltvMode.name
            prefs[Keys.XMLTV_URL] = config.xmltvUrl
            prefs[Keys.XMLTV_FILE_URI] = config.xmltvFileUri
            prefs[Keys.XMLTV_FILE_NAME] = config.xmltvFileName
            prefs[Keys.LAST_CHANNEL_INDEX] = config.lastChannelIndex
            prefs[Keys.SETUP_COMPLETED] = config.hasCompletedInitialSetup
            prefs[Keys.APP_LANGUAGE_CODE] = config.appLanguageCode
        }
    }

    suspend fun saveLastChannelIndex(index: Int) {
        context.configDataStore.edit { prefs ->
            prefs[Keys.LAST_CHANNEL_INDEX] = index
        }
    }

    suspend fun saveLanguageCode(languageCode: String) {
        context.configDataStore.edit { prefs ->
            prefs[Keys.APP_LANGUAGE_CODE] = languageCode
        }
    }
}
