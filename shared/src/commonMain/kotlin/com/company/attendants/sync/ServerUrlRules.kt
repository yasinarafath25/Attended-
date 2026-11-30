package com.company.attendants.sync

/**
 * Which server addresses the app accepts. Internet servers must use HTTPS (PINs and attendance
 * data travel over the network); plain HTTP is allowed only for local testing on this phone's
 * network: localhost, the Android emulator host (10.0.2.2), private LAN ranges and *.local.
 */
object ServerUrlRules {

    /** Returns an error message, or null if [url] is acceptable. Blank = demo mode (always OK). */
    fun check(url: String): String? {
        val u = url.trim()
        if (u.isEmpty()) return null
        val scheme = u.substringBefore("://", missingDelimiterValue = "").lowercase()
        if (scheme != "http" && scheme != "https") return "Server address must start with https://"
        val host = hostOf(u)
        if (host.isEmpty()) return "Server address is missing the host name."
        if (scheme == "http" && !isLocal(host)) {
            return "Use https:// for internet servers. Plain http:// is only allowed on a local network."
        }
        return null
    }

    fun hostOf(url: String): String {
        val rest = url.trim().substringAfter("://")
        val authority = rest.substringBefore('/').substringBefore('?').substringAfterLast('@')
        return if (authority.startsWith("[")) authority.substringBefore(']') + "]"
        else authority.substringBefore(':').lowercase()
    }

    fun isLocal(host: String): Boolean {
        if (host == "localhost" || host.endsWith(".local") || host == "[::1]") return true
        val parts = host.split('.').map { it.toIntOrNull() ?: return false }
        if (parts.size != 4 || parts.any { it !in 0..255 }) return false
        val (a, b) = parts[0] to parts[1]
        return a == 10 || a == 127 || (a == 192 && b == 168) || (a == 172 && b in 16..31)
    }
}
