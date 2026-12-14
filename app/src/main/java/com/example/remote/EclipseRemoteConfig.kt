package com.example.remote

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class RemoteBannerConfig(
    val enabled: Boolean = false,
    val title: String = "",
    val message: String = "",
    val severity: String = "info",
    val actionLabel: String? = null,
    val actionUrl: String? = null,
    val dismissible: Boolean = true
) {
    val isVisible: Boolean
        get() = enabled && (title.isNotBlank() || message.isNotBlank())

    val signature: String
        get() = "$severity|$title|$message|${actionLabel.orEmpty()}|${actionUrl.orEmpty()}"
}

data class DynamicLabModule(
    val id: String,
    val title: String,
    val description: String = "",
    val enabled: Boolean = true,
    val type: String = TYPE_URL,
    val url: String? = null,
    val inlineHtml: String? = null,
    val badge: String? = null
) {
    val isInlineHtml: Boolean
        get() = type == TYPE_INLINE_HTML ||
            type == "html" ||
            type == "inline" ||
            (!inlineHtml.isNullOrBlank() && url.isNullOrBlank())

    val isLaunchable: Boolean
        get() = if (isInlineHtml) {
            !inlineHtml.isNullOrBlank()
        } else {
            EclipseRemoteUrlValidator.isSafeHttpsUrl(url)
        }

    companion object {
        const val TYPE_URL = "url"
        const val TYPE_INLINE_HTML = "inline_html"
    }
}

data class EclipseRemoteConfig(
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String = "",
    val banner: RemoteBannerConfig? = null,
    val featureFlags: Map<String, Boolean> = emptyMap(),
    val remoteVars: Map<String, String> = emptyMap(),
    val dynamicModules: List<DynamicLabModule> = emptyList(),
    val lastUpdatedMillis: Long = 0L,
    val isFromCache: Boolean = false
) {
    val activeBanner: RemoteBannerConfig?
        get() = banner?.takeIf { it.isVisible }

    val enabledModules: List<DynamicLabModule>
        get() = dynamicModules.filter { it.enabled && it.isLaunchable }

    fun isFlagEnabled(key: String, defaultValue: Boolean = false): Boolean {
        return featureFlags[key] ?: defaultValue
    }

    fun getVar(key: String, defaultValue: String = ""): String {
        return remoteVars[key] ?: defaultValue
    }
}

object EclipseRemoteUrlValidator {
    fun isSafeHttpsUrl(rawUrl: String?): Boolean {
        val candidate = rawUrl?.trim() ?: return false
        if (candidate.isEmpty() || candidate.any { it.isISOControl() }) {
            return false
        }
        val uri = runCatching { Uri.parse(candidate) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
        val host = uri.host?.trim() ?: return false
        return scheme == "https" && host.isNotEmpty()
    }
}

object EclipseRemoteConfigParser {

    fun parseAppConfig(
        rawJson: String,
        appId: String,
        timestampMillis: Long = System.currentTimeMillis(),
        isFromCache: Boolean = false
    ): EclipseRemoteConfig? {
        if (rawJson.isBlank()) return null

        return runCatching {
            val root = JSONObject(rawJson)
            val appsObject = root.optJSONObject("apps") ?: return null
            val appObject = appsObject.optJSONObject(appId)
                ?: return EclipseRemoteConfig(
                    lastUpdatedMillis = timestampMillis,
                    isFromCache = isFromCache
                )

            val maintenanceMode = appObject.optBooleanFlexible(
                "maintenanceMode",
                "maintenance_mode",
                defaultValue = false
            )
            val maintenanceMessage = appObject.optStringFlexible(
                "maintenanceMessage",
                "maintenance_message"
            )

            val banner = parseBanner(appObject)
            val featureFlags = parseFeatureFlags(
                appObject.optJSONObject("featureFlags")
                    ?: appObject.optJSONObject("feature_flags")
            )
            val remoteVars = parseRemoteVars(
                appObject.optJSONObject("remoteVars")
                    ?: appObject.optJSONObject("remote_vars")
            )
            val dynamicModules = parseDynamicModules(appObject)

            EclipseRemoteConfig(
                maintenanceMode = maintenanceMode,
                maintenanceMessage = maintenanceMessage,
                banner = banner,
                featureFlags = featureFlags,
                remoteVars = remoteVars,
                dynamicModules = dynamicModules,
                lastUpdatedMillis = timestampMillis,
                isFromCache = isFromCache
            )
        }.getOrNull()
    }

    private fun parseBanner(appObject: JSONObject): RemoteBannerConfig? {
        val rawBanner = appObject.opt("banner")
        if (rawBanner == null || rawBanner == JSONObject.NULL) return null

        if (rawBanner is String) {
            val message = rawBanner.trim()
            return if (message.isNotEmpty()) {
                RemoteBannerConfig(enabled = true, message = message)
            } else {
                null
            }
        }

        val bannerObj = rawBanner as? JSONObject ?: return null
        val enabled = bannerObj.optBooleanFlexible("enabled", "active", defaultValue = true)
        val title = bannerObj.optStringFlexible("title", "heading")
        val message = bannerObj.optStringFlexible("message", "text", "body")
        val severity = bannerObj.optStringFlexible("severity", "type", "level", "style")
            .lowercase(Locale.US)
            .ifBlank { "info" }
        val actionLabel = bannerObj.optStringFlexible("actionLabel", "action_label", "ctaLabel", "cta_label")
            .ifBlank { null }
        val candidateUrl = bannerObj.optStringFlexible("actionUrl", "action_url", "ctaUrl", "cta_url", "url")
            .ifBlank { null }
        val safeActionUrl = candidateUrl?.takeIf { EclipseRemoteUrlValidator.isSafeHttpsUrl(it) }
        val dismissible = bannerObj.optBooleanFlexible("dismissible", "canDismiss", defaultValue = true)

        return RemoteBannerConfig(
            enabled = enabled,
            title = title,
            message = message,
            severity = severity,
            actionLabel = actionLabel,
            actionUrl = safeActionUrl,
            dismissible = dismissible
        )
    }

    private fun parseFeatureFlags(flagsObj: JSONObject?): Map<String, Boolean> {
        if (flagsObj == null) return emptyMap()
        val result = LinkedHashMap<String, Boolean>()
        val keys = flagsObj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val raw = flagsObj.opt(key)
            if (raw != null && raw != JSONObject.NULL) {
                val parsed = when (raw) {
                    is Boolean -> raw
                    is Number -> raw.toInt() != 0
                    is String -> raw.equals("true", ignoreCase = true) || raw == "1"
                    else -> false
                }
                result[key] = parsed
            }
        }
        return result
    }

    private fun parseRemoteVars(varsObj: JSONObject?): Map<String, String> {
        if (varsObj == null) return emptyMap()
        val result = LinkedHashMap<String, String>()
        val keys = varsObj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val raw = varsObj.opt(key)
            if (raw != null && raw != JSONObject.NULL) {
                result[key] = raw.toString()
            }
        }
        return result
    }

    private fun parseDynamicModules(appObject: JSONObject): List<DynamicLabModule> {
        val rawModules = appObject.opt("dynamicModules")
            ?: appObject.opt("dynamic_modules")
            ?: return emptyList()

        val modules = mutableListOf<DynamicLabModule>()
        when (rawModules) {
            is JSONArray -> {
                for (index in 0 until rawModules.length()) {
                    val item = rawModules.optJSONObject(index) ?: continue
                    parseSingleModule(item, fallbackId = "lab_$index")?.let(modules::add)
                }
            }
            is JSONObject -> {
                val keys = rawModules.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val item = rawModules.optJSONObject(key) ?: continue
                    parseSingleModule(item, fallbackId = key)?.let(modules::add)
                }
            }
        }
        return modules
    }

    private fun parseSingleModule(item: JSONObject, fallbackId: String): DynamicLabModule? {
        val id = item.optStringFlexible("id").ifBlank { fallbackId }
        val title = item.optStringFlexible("title", "name").ifBlank { id }
        val description = item.optStringFlexible("description", "subtitle")
        val enabled = item.optBooleanFlexible("enabled", "active", defaultValue = true)
        val rawUrl = item.optStringFlexible("url", "targetUrl", "target_url").ifBlank { null }
        val safeUrl = rawUrl?.takeIf { EclipseRemoteUrlValidator.isSafeHttpsUrl(it) }
        val inlineHtml = item.optStringFlexible("inline_html", "inlineHtml", "html").ifBlank { null }
        val explicitType = item.optStringFlexible("type", "mode").lowercase(Locale.US)
        val resolvedType = when {
            explicitType.isNotBlank() -> explicitType
            !inlineHtml.isNullOrBlank() -> DynamicLabModule.TYPE_INLINE_HTML
            else -> DynamicLabModule.TYPE_URL
        }
        val badge = item.optStringFlexible("badge", "tag").ifBlank { null }

        return DynamicLabModule(
            id = id,
            title = title,
            description = description,
            enabled = enabled,
            type = resolvedType,
            url = safeUrl,
            inlineHtml = inlineHtml,
            badge = badge
        )
    }

    private fun JSONObject.optStringFlexible(vararg keys: String): String {
        for (key in keys) {
            if (has(key) && !isNull(key)) {
                val value = optString(key, "").trim()
                if (value.isNotEmpty() && !value.equals("null", ignoreCase = true)) {
                    return value
                }
            }
        }
        return ""
    }

    private fun JSONObject.optBooleanFlexible(
        vararg keys: String,
        defaultValue: Boolean
    ): Boolean {
        for (key in keys) {
            if (has(key) && !isNull(key)) {
                return when (val raw = opt(key)) {
                    is Boolean -> raw
                    is Number -> raw.toInt() != 0
                    is String -> when {
                        raw.equals("true", ignoreCase = true) || raw == "1" -> true
                        raw.equals("false", ignoreCase = true) || raw == "0" -> false
                        else -> defaultValue
                    }
                    else -> defaultValue
                }
            }
        }
        return defaultValue
    }
}
