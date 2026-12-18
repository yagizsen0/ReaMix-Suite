package com.reamix.remote.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.reamix.remote.data.model.AppSettings
import com.reamix.remote.data.model.ConnectionMode
import com.reamix.remote.data.model.ConnectionProfile
import com.reamix.remote.data.model.CustomDeckPad
import com.reamix.remote.data.model.CustomDeckPadCodec
import com.reamix.remote.data.model.InstalledFxItem
import com.reamix.remote.data.model.PluginNameSanitizer
import com.reamix.remote.data.model.RecordingStopBehavior
import com.reamix.remote.data.model.TimeDisplayMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "reamix_preferences")

/**
 * Persists host IP, port, optional credentials, saved connection profiles,
 * and console user preferences in Jetpack DataStore (Preferences).
 */
class PreferencesRepository(private val context: Context) {

    private object Keys {
        val ACTIVE_PROFILE_ID = stringPreferencesKey("active_profile_id")
        val HOST = stringPreferencesKey("host")
        val PORT = intPreferencesKey("port")
        val USERNAME = stringPreferencesKey("username")
        val PASSWORD = stringPreferencesKey("password")
        val PROFILE_LABEL = stringPreferencesKey("profile_label")
        val SAVED_PROFILES_JSON = stringPreferencesKey("saved_profiles_json")

        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val FULLSCREEN_IMMERSIVE = booleanPreferencesKey("fullscreen_immersive")
        val POLLING_INTERVAL_MS = longPreferencesKey("polling_interval_ms")
        val PIN_MASTER_FADER = booleanPreferencesKey("pin_master_fader")
        val SHOW_DB_SCALE = booleanPreferencesKey("show_db_scale")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val TIME_DISPLAY_MODE = stringPreferencesKey("time_display_mode")
        val CONNECTION_MODE = stringPreferencesKey("connection_mode")
        val USB_TURBO_POLLING_MS = longPreferencesKey("usb_turbo_polling_ms")
        val AUTO_FALLBACK_WIFI = booleanPreferencesKey("auto_fallback_wifi")
        val USB_TETHER_HOST = stringPreferencesKey("usb_tether_host")
        val RECORDING_STOP_BEHAVIOR = stringPreferencesKey("recording_stop_behavior")
        val FAVORITE_PLUGINS_JSON = stringPreferencesKey("favorite_plugins_json")
        val RECENT_PLUGINS_JSON = stringPreferencesKey("recent_plugins_json")
        val PINNED_FX_PARAMS_JSON = stringPreferencesKey("pinned_fx_params_json")
        val CUSTOM_DECK_PADS_JSON = stringPreferencesKey("custom_deck_pads_json")
    }

    private val safePrefs: Flow<Preferences> = context.dataStore.data
        .catch { ex ->
            if (ex is IOException) emit(emptyPreferences()) else throw ex
        }

    val activeProfileFlow: Flow<ConnectionProfile> = safePrefs.map { prefs ->
        ConnectionProfile(
            id = prefs[Keys.ACTIVE_PROFILE_ID] ?: "default",
            label = prefs[Keys.PROFILE_LABEL] ?: "Studio PC",
            host = prefs[Keys.HOST] ?: "192.168.1.100",
            port = prefs[Keys.PORT] ?: 8080,
            username = prefs[Keys.USERNAME] ?: "",
            password = prefs[Keys.PASSWORD] ?: ""
        )
    }

    val savedProfilesFlow: Flow<List<ConnectionProfile>> = safePrefs.map { prefs ->
        decodeProfiles(prefs[Keys.SAVED_PROFILES_JSON].orEmpty())
    }

    val favoritePluginsFlow: Flow<List<String>> = safePrefs.map { prefs ->
        decodeStringList(prefs[Keys.FAVORITE_PLUGINS_JSON].orEmpty())
    }

    val recentPluginsFlow: Flow<List<InstalledFxItem>> = safePrefs.map { prefs ->
        decodeRecentPlugins(prefs[Keys.RECENT_PLUGINS_JSON].orEmpty())
    }

    val pinnedFxParamsFlow: Flow<Map<String, Set<Int>>> = safePrefs.map { prefs ->
        decodePinnedFxParams(prefs[Keys.PINNED_FX_PARAMS_JSON].orEmpty())
    }

    val customDeckPadsFlow: Flow<List<CustomDeckPad>> = safePrefs.map { prefs ->
        CustomDeckPadCodec.decode(prefs[Keys.CUSTOM_DECK_PADS_JSON])
    }

    val settingsFlow: Flow<AppSettings> = safePrefs.map { prefs ->
        val mode = prefs[Keys.TIME_DISPLAY_MODE]?.let { raw ->
            runCatching { TimeDisplayMode.valueOf(raw) }.getOrNull()
        } ?: TimeDisplayMode.BOTH

        val connMode = prefs[Keys.CONNECTION_MODE]?.let { raw ->
            runCatching { ConnectionMode.valueOf(raw) }.getOrNull()
        } ?: ConnectionMode.WIFI

        val recStopBehavior = prefs[Keys.RECORDING_STOP_BEHAVIOR]?.let { raw ->
            runCatching { RecordingStopBehavior.valueOf(raw) }.getOrNull()
        } ?: RecordingStopBehavior.ASK_ON_PHONE

        AppSettings(
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
            fullscreenImmersive = prefs[Keys.FULLSCREEN_IMMERSIVE] ?: true,
            pollingIntervalMs = (prefs[Keys.POLLING_INTERVAL_MS] ?: 100L).coerceIn(50L, 250L),
            pinMasterFader = prefs[Keys.PIN_MASTER_FADER] ?: true,
            showDbScale = prefs[Keys.SHOW_DB_SCALE] ?: true,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            timeDisplayMode = mode,
            connectionMode = connMode,
            usbTurboPollingMs = (prefs[Keys.USB_TURBO_POLLING_MS] ?: 40L).coerceIn(30L, 75L),
            autoFallbackToWifi = prefs[Keys.AUTO_FALLBACK_WIFI] ?: true,
            usbTetherHost = prefs[Keys.USB_TETHER_HOST] ?: "",
            recordingStopBehavior = recStopBehavior
        )
    }

    suspend fun saveActiveProfile(profile: ConnectionProfile) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ACTIVE_PROFILE_ID] = profile.id
            prefs[Keys.PROFILE_LABEL] = profile.label
            prefs[Keys.HOST] = profile.cleanHost
            prefs[Keys.PORT] = profile.port.coerceIn(1, 65535)
            prefs[Keys.USERNAME] = profile.username
            prefs[Keys.PASSWORD] = profile.password
        }
    }

    suspend fun upsertSavedProfile(profile: ConnectionProfile) {
        context.dataStore.edit { prefs ->
            val current = decodeProfiles(prefs[Keys.SAVED_PROFILES_JSON].orEmpty()).toMutableList()
            val cleaned = profile.copy(
                host = profile.cleanHost,
                port = profile.port.coerceIn(1, 65535),
                label = profile.label.trim().ifEmpty { profile.displayEndpoint }
            )
            val existingIndex = current.indexOfFirst {
                it.id == cleaned.id || (it.cleanHost == cleaned.cleanHost && it.port == cleaned.port)
            }
            if (existingIndex >= 0) {
                current[existingIndex] = cleaned.copy(id = current[existingIndex].id)
            } else {
                current.add(0, cleaned)
            }
            prefs[Keys.SAVED_PROFILES_JSON] = encodeProfiles(current)
        }
    }

    suspend fun deleteSavedProfile(profileId: String) {
        context.dataStore.edit { prefs ->
            val current = decodeProfiles(prefs[Keys.SAVED_PROFILES_JSON].orEmpty())
                .filterNot { it.id == profileId }
            prefs[Keys.SAVED_PROFILES_JSON] = encodeProfiles(current)
        }
    }

    suspend fun addFavoritePlugin(pluginName: String) {
        val cleaned = pluginName.trim()
        if (cleaned.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = decodeStringList(prefs[Keys.FAVORITE_PLUGINS_JSON].orEmpty()).toMutableList()
            if (current.none { it.equals(cleaned, ignoreCase = true) }) {
                current.add(0, cleaned)
                prefs[Keys.FAVORITE_PLUGINS_JSON] = encodeStringList(current)
            }
        }
    }

    suspend fun removeFavoritePlugin(pluginName: String) {
        context.dataStore.edit { prefs ->
            val current = decodeStringList(prefs[Keys.FAVORITE_PLUGINS_JSON].orEmpty())
                .filterNot { it.equals(pluginName, ignoreCase = true) }
            prefs[Keys.FAVORITE_PLUGINS_JSON] = encodeStringList(current)
        }
    }

    suspend fun toggleFavoritePlugin(pluginKey: String) {
        val cleaned = pluginKey.trim()
        if (cleaned.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = decodeStringList(prefs[Keys.FAVORITE_PLUGINS_JSON].orEmpty()).toMutableList()
            val idx = current.indexOfFirst { it.equals(cleaned, ignoreCase = true) }
            if (idx >= 0) {
                current.removeAt(idx)
            } else {
                current.add(0, cleaned)
            }
            prefs[Keys.FAVORITE_PLUGINS_JSON] = encodeStringList(current)
        }
    }

    suspend fun recordRecentPlugin(item: InstalledFxItem) {
        val cleanedIdent = item.id.trim()
        if (cleanedIdent.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = decodeRecentPlugins(prefs[Keys.RECENT_PLUGINS_JSON].orEmpty())
                .filterNot {
                    it.id.equals(cleanedIdent, ignoreCase = true) ||
                        it.name.equals(item.name, ignoreCase = true)
                }
                .toMutableList()
            current.add(0, item.copy(id = cleanedIdent))
            val trimmed = current.take(MAX_RECENT_PLUGINS)
            prefs[Keys.RECENT_PLUGINS_JSON] = encodeRecentPlugins(trimmed)
        }
    }

    suspend fun togglePinnedFxParam(pluginName: String, paramIndex: Int) {
        val key = pluginName.trim()
        if (key.isEmpty()) return
        context.dataStore.edit { prefs ->
            val map = decodePinnedFxParams(prefs[Keys.PINNED_FX_PARAMS_JSON].orEmpty())
                .mapValues { it.value.toMutableSet() }
                .toMutableMap()
            val set = map.getOrPut(key) { mutableSetOf() }
            if (!set.add(paramIndex)) {
                set.remove(paramIndex)
            }
            if (set.isEmpty()) map.remove(key)
            prefs[Keys.PINNED_FX_PARAMS_JSON] = encodePinnedFxParams(map)
        }
    }

    suspend fun saveCustomDeckPad(pad: CustomDeckPad) {
        if (pad.slotIndex !in 0 until CustomDeckPadCodec.CUSTOM_PAD_COUNT) return
        context.dataStore.edit { prefs ->
            val current = CustomDeckPadCodec.decode(prefs[Keys.CUSTOM_DECK_PADS_JSON]).toMutableList()
            current[pad.slotIndex] = pad
            prefs[Keys.CUSTOM_DECK_PADS_JSON] = CustomDeckPadCodec.encode(current)
        }
    }

    suspend fun resetCustomDeckPads() {
        context.dataStore.edit { prefs ->
            prefs[Keys.CUSTOM_DECK_PADS_JSON] = CustomDeckPadCodec.encode(CustomDeckPadCodec.defaultPads())
        }
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { prefs ->
            val current = AppSettings(
                keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
                fullscreenImmersive = prefs[Keys.FULLSCREEN_IMMERSIVE] ?: true,
                pollingIntervalMs = (prefs[Keys.POLLING_INTERVAL_MS] ?: 100L).coerceIn(50L, 250L),
                pinMasterFader = prefs[Keys.PIN_MASTER_FADER] ?: true,
                showDbScale = prefs[Keys.SHOW_DB_SCALE] ?: true,
                hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
                timeDisplayMode = prefs[Keys.TIME_DISPLAY_MODE]?.let {
                    runCatching { TimeDisplayMode.valueOf(it) }.getOrNull()
                } ?: TimeDisplayMode.BOTH,
                connectionMode = prefs[Keys.CONNECTION_MODE]?.let {
                    runCatching { ConnectionMode.valueOf(it) }.getOrNull()
                } ?: ConnectionMode.WIFI,
                usbTurboPollingMs = (prefs[Keys.USB_TURBO_POLLING_MS] ?: 40L).coerceIn(30L, 75L),
                autoFallbackToWifi = prefs[Keys.AUTO_FALLBACK_WIFI] ?: true,
                usbTetherHost = prefs[Keys.USB_TETHER_HOST] ?: "",
                recordingStopBehavior = prefs[Keys.RECORDING_STOP_BEHAVIOR]?.let {
                    runCatching { RecordingStopBehavior.valueOf(it) }.getOrNull()
                } ?: RecordingStopBehavior.ASK_ON_PHONE
            )
            val updated = transform(current)
            prefs[Keys.KEEP_SCREEN_ON] = updated.keepScreenOn
            prefs[Keys.FULLSCREEN_IMMERSIVE] = updated.fullscreenImmersive
            prefs[Keys.POLLING_INTERVAL_MS] = updated.pollingIntervalMs.coerceIn(50L, 250L)
            prefs[Keys.PIN_MASTER_FADER] = updated.pinMasterFader
            prefs[Keys.SHOW_DB_SCALE] = updated.showDbScale
            prefs[Keys.HAPTIC_FEEDBACK] = updated.hapticFeedback
            prefs[Keys.TIME_DISPLAY_MODE] = updated.timeDisplayMode.name
            prefs[Keys.CONNECTION_MODE] = updated.connectionMode.name
            prefs[Keys.USB_TURBO_POLLING_MS] = updated.usbTurboPollingMs.coerceIn(30L, 75L)
            prefs[Keys.AUTO_FALLBACK_WIFI] = updated.autoFallbackToWifi
            prefs[Keys.RECORDING_STOP_BEHAVIOR] = updated.recordingStopBehavior.name
            prefs[Keys.USB_TETHER_HOST] = updated.usbTetherHost.trim()
        }
    }

    private fun encodeProfiles(profiles: List<ConnectionProfile>): String {
        val array = JSONArray()
        profiles.forEach { p ->
            array.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("label", p.label)
                    put("host", p.cleanHost)
                    put("port", p.port)
                    put("username", p.username)
                    put("password", p.password)
                }
            )
        }
        return array.toString()
    }

    private fun decodeProfiles(json: String): List<ConnectionProfile> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    add(
                        ConnectionProfile(
                            id = obj.optString("id").ifEmpty { "profile_$i" },
                            label = obj.optString("label", "Studio PC"),
                            host = obj.optString("host", "192.168.1.100"),
                            port = obj.optInt("port", 8080),
                            username = obj.optString("username", ""),
                            password = obj.optString("password", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeStringList(items: List<String>): String {
        val array = JSONArray()
        items.forEach { array.put(it) }
        return array.toString()
    }

    private fun decodeStringList(json: String): List<String> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val value = array.optString(i).trim()
                    if (value.isNotEmpty()) add(value)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodePinnedFxParams(map: Map<String, Set<Int>>): String {
        val root = JSONObject()
        map.forEach { (pluginName, indices) ->
            val arr = JSONArray()
            indices.sorted().forEach { arr.put(it) }
            root.put(pluginName, arr)
        }
        return root.toString()
    }

    private fun decodePinnedFxParams(json: String): Map<String, Set<Int>> {
        if (json.isBlank()) return emptyMap()
        return runCatching {
            val root = JSONObject(json)
            val result = LinkedHashMap<String, Set<Int>>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val pluginName = keys.next()
                val arr = root.optJSONArray(pluginName) ?: continue
                val set = LinkedHashSet<Int>()
                for (i in 0 until arr.length()) {
                    set.add(arr.optInt(i))
                }
                if (set.isNotEmpty()) result[pluginName] = set
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun encodeRecentPlugins(items: List<InstalledFxItem>): String {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("n", item.name)
                    put("t", item.format)
                    put("v", item.vendor)
                }
            )
        }
        return array.toString()
    }

    private fun decodeRecentPlugins(json: String): List<InstalledFxItem> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val ident = obj.optString("id").trim()
                    val rawName = obj.optString("n").trim()
                    if (ident.isEmpty() && rawName.isEmpty()) continue
                    val fmt = obj.optString("t").ifBlank { obj.optString("f", "FX") }.ifBlank { "FX" }
                    val cleaned = PluginNameSanitizer.parsePluginMeta(
                        raw = rawName.ifEmpty { ident },
                        explicitVendor = obj.optString("v", ""),
                        explicitFormat = fmt
                    )
                    val safeName = cleaned.displayName.ifEmpty { PluginNameSanitizer.sanitizePluginDisplayName(ident) }
                    if (safeName.isEmpty()) continue
                    add(
                        InstalledFxItem(
                            id = ident.ifEmpty { rawName },
                            name = safeName,
                            vendor = cleaned.vendor,
                            format = cleaned.format ?: fmt
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val MAX_RECENT_PLUGINS = 20
    }
}
