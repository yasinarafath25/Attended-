package com.company.attendants.server

import java.util.concurrent.ConcurrentHashMap

/**
 * Brute-force protection for PIN sign-in (a 4-digit PIN has only 10,000 combinations).
 *
 * Per account: after [maxFailures] wrong PINs the account is locked for [baseLockMillis];
 * every further lock doubles the time, up to 24 h. A correct sign-in clears the account's record.
 * Per client address: at most [maxFailuresPerAddress] wrong attempts per window, to stop
 * one attacker trying many accounts. State is in memory (resets when the server restarts).
 */
class LoginThrottle(
    private val now: () -> Long = System::currentTimeMillis,
    private val maxFailures: Int = 5,
    private val baseLockMillis: Long = 15 * 60_000L,
    private val maxFailuresPerAddress: Int = 30,
    private val windowMillis: Long = 15 * 60_000L
) {
    private class Entry(var failures: Int = 0, var locks: Int = 0, var lockedUntil: Long = 0, var windowStart: Long = 0)

    private val accounts = ConcurrentHashMap<String, Entry>()
    private val addresses = ConcurrentHashMap<String, Entry>()

    /** Throws 429 if this account or address is currently blocked. */
    fun check(identifier: String, address: String) {
        val t = now()
        accounts[key(identifier)]?.let { e ->
            if (e.lockedUntil > t) throw tooMany(e.lockedUntil - t)
        }
        addresses[address]?.let { e ->
            if (t - e.windowStart < windowMillis && e.failures >= maxFailuresPerAddress) {
                throw tooMany(e.windowStart + windowMillis - t)
            }
        }
    }

    fun recordFailure(identifier: String, address: String) {
        val t = now()
        synchronized(this) {
            val a = accounts.getOrPut(key(identifier)) { Entry() }
            a.failures++
            if (a.failures >= maxFailures) {
                a.locks++
                val lock = (baseLockMillis shl (a.locks - 1).coerceAtMost(7)).coerceAtMost(24 * 3_600_000L)
                a.lockedUntil = t + lock
                a.failures = 0
            }
            val ip = addresses.getOrPut(address) { Entry(windowStart = t) }
            if (t - ip.windowStart >= windowMillis) {
                ip.windowStart = t
                ip.failures = 0
            }
            ip.failures++
        }
    }

    fun recordSuccess(identifier: String) {
        accounts.remove(key(identifier))
    }

    private fun key(identifier: String) = identifier.trim().lowercase().replace(" ", "")

    private fun tooMany(remainingMillis: Long): ApiException {
        val minutes = ((remainingMillis + 59_999) / 60_000).coerceAtLeast(1)
        return ApiException(429, "Too many wrong attempts. Try again in $minutes minute(s).")
    }
}
