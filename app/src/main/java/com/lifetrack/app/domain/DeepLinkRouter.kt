package com.lifetrack.app.domain

import java.net.URI

sealed interface LifeTrackDeepLink {
    data class OpenSession(val uuid: String) : LifeTrackDeepLink
    data class QuickCheckIn(val habitId: Long? = null) : LifeTrackDeepLink
    data class OpenFocusTimer(val sessionUuid: String? = null) : LifeTrackDeepLink
    data object LogMood : LifeTrackDeepLink
    data object OpenSettings : LifeTrackDeepLink
}

object DeepLinkRouter {
    const val SCHEME = "lifetrack"

    fun buildHabitCheckInUri(habitId: Long): String = "$SCHEME://checkin/$habitId"
    fun buildSessionFocusUri(uuid: String): String = "$SCHEME://session/$uuid"
    fun buildFocusUri(sessionUuid: String? = null): String =
        if (sessionUuid.isNullOrBlank()) "$SCHEME://focus" else "$SCHEME://focus/$sessionUuid"
    fun buildMoodUri(): String = "$SCHEME://mood"

    /**
     * Pure JVM-safe URI parser supporting both `lifetrack://` app shortcuts and NFC NDEF tags.
     * Strictly rejects unknown schemes, hosts, blank segments, or malformed IDs.
     */
    fun parseUri(uriString: String?): LifeTrackDeepLink? {
        if (uriString.isNullOrBlank()) return null
        val uri = runCatching { URI(uriString.trim()) }.getOrNull() ?: return null
        if (!SCHEME.equals(uri.scheme, ignoreCase = true)) return null
        val host = uri.host?.lowercase() ?: return null
        val segment = uri.path?.trim('/')?.takeIf { it.isNotEmpty() }?.substringBefore('/')

        return when (host) {
            "session" -> segment?.let { LifeTrackDeepLink.OpenSession(it) }
            "checkin" -> {
                if (segment == null) {
                    LifeTrackDeepLink.QuickCheckIn(null)
                } else {
                    val id = segment.toLongOrNull()?.takeIf { it > 0L } ?: return null
                    LifeTrackDeepLink.QuickCheckIn(id)
                }
            }
            "focus" -> LifeTrackDeepLink.OpenFocusTimer(segment)
            "mood" -> LifeTrackDeepLink.LogMood
            "settings" -> LifeTrackDeepLink.OpenSettings
            else -> null
        }
    }
}
