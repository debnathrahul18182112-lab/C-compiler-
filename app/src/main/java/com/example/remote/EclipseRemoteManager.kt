package com.example.remote

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

private const val APP_ID = "cstudio"
private const val PRIMARY_CONFIG_URL =
    "https://api.github.com/repos/debnathrahul18182112-lab/Hikari-Deck/contents/remote-control/apps-config.json"
private const val FALLBACK_RAW_CONFIG_URL =
    "https://raw.githubusercontent.com/debnathrahul18182112-lab/Hikari-Deck/main/remote-control/apps-config.json"
private const val NETWORK_TIMEOUT_MS = 6_000
private const val REFRESH_THROTTLE_MS = 15_000L
private const val MAX_CONFIG_BYTES = 1_048_576
private const val PREFS_NAME = "eclipse_core_remote_prefs"
private const val KEY_CACHED_JSON = "cached_apps_config_json"
private const val KEY_CACHED_AT_MS = "cached_apps_config_timestamp_ms"

class EclipseRemoteManager private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(loadCachedConfig())
    val config: StateFlow<EclipseRemoteConfig> = _config.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val lastRefreshAttemptMs = AtomicLong(0L)
    private val fetchInFlight = AtomicBoolean(false)

    fun isFeatureEnabled(key: String, defaultValue: Boolean = false): Boolean {
        return _config.value.isFlagEnabled(key, defaultValue)
    }

    fun getVar(key: String, defaultValue: String = ""): String {
        return _config.value.getVar(key, defaultValue)
    }

    fun refreshInBackground(scope: CoroutineScope, force: Boolean = false) {
        scope.launch {
            refresh(force = force)
        }
    }

    suspend fun refresh(force: Boolean = false): Boolean {
        val now = System.currentTimeMillis()
        if (!force && (now - lastRefreshAttemptMs.get()) < REFRESH_THROTTLE_MS) {
            return false
        }
        if (!fetchInFlight.compareAndSet(false, true)) {
            return false
        }

        lastRefreshAttemptMs.set(now)
        _isRefreshing.value = true

        return try {
            val rawJson = withContext(Dispatchers.IO) {
                fetchRemoteJson()
            }
            if (rawJson.isNullOrBlank()) {
                return false
            }

            val parsed = EclipseRemoteConfigParser.parseAppConfig(
                rawJson = rawJson,
                appId = APP_ID,
                timestampMillis = System.currentTimeMillis(),
                isFromCache = false
            ) ?: return false

            saveCachedConfig(rawJson, parsed.lastUpdatedMillis)
            _config.value = parsed
            true
        } catch (_: Exception) {
            false
        } finally {
            _isRefreshing.value = false
            fetchInFlight.set(false)
        }
    }

    private fun fetchRemoteJson(): String? {
        val primaryBody = fetchUrl(
            urlString = PRIMARY_CONFIG_URL,
            acceptHeader = "application/vnd.github.raw+json"
        )
        if (!primaryBody.isNullOrBlank()) {
            return primaryBody
        }

        val fallbackUrl = "$FALLBACK_RAW_CONFIG_URL?t=${System.currentTimeMillis()}"
        return fetchUrl(
            urlString = fallbackUrl,
            acceptHeader = "application/json"
        )
    }

    private fun fetchUrl(urlString: String, acceptHeader: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = NETWORK_TIMEOUT_MS
                readTimeout = NETWORK_TIMEOUT_MS
                useCaches = false
                instanceFollowRedirects = true
                setRequestProperty("Accept", acceptHeader)
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("User-Agent", "EclipseCore-Android")
            }

            val responseCode = connection.responseCode
            if (responseCode != HttpURLConnection.HTTP_OK) {
                return null
            }

            connection.inputStream.use { stream ->
                readBoundedUtf8(stream, MAX_CONFIG_BYTES)
            }
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun readBoundedUtf8(inputStream: InputStream, maxBytes: Int): String? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        var totalBytes = 0
        while (true) {
            val read = inputStream.read(buffer)
            if (read == -1) break
            totalBytes += read
            if (totalBytes > maxBytes) {
                return null
            }
            output.write(buffer, 0, read)
        }
        return output.toString(Charsets.UTF_8.name())
    }

    private fun loadCachedConfig(): EclipseRemoteConfig {
        val cachedJson = prefs.getString(KEY_CACHED_JSON, null) ?: return EclipseRemoteConfig()
        val cachedAt = prefs.getLong(KEY_CACHED_AT_MS, 0L)
        return EclipseRemoteConfigParser.parseAppConfig(
            rawJson = cachedJson,
            appId = APP_ID,
            timestampMillis = cachedAt,
            isFromCache = true
        ) ?: EclipseRemoteConfig()
    }

    private fun saveCachedConfig(rawJson: String, timestampMillis: Long) {
        prefs.edit()
            .putString(KEY_CACHED_JSON, rawJson)
            .putLong(KEY_CACHED_AT_MS, timestampMillis)
            .apply()
    }

    companion object {
        @Volatile
        private var instance: EclipseRemoteManager? = null

        fun getInstance(context: Context): EclipseRemoteManager {
            return instance ?: synchronized(this) {
                instance ?: EclipseRemoteManager(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }
}
