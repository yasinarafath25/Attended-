package com.company.attendants.core.storage

/**
 * Minimal persistent key/value store.
 * Android: SharedPreferences • iOS: NSUserDefaults • Tests: [InMemoryKeyValueStore].
 */
interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
}

class InMemoryKeyValueStore : KeyValueStore {
    private val map = mutableMapOf<String, String>()
    override fun getString(key: String): String? = map[key]
    override fun putString(key: String, value: String) {
        map[key] = value
    }
    override fun remove(key: String) {
        map.remove(key)
    }
}

object StorageKeys {
    const val SNAPSHOT = "attendants.snapshot.v1"
    const val LANGUAGE = "attendants.pref.language"
    const val DARK_MODE = "attendants.pref.darkMode"
    const val SESSION_EMPLOYEE_ID = "attendants.session.employeeId"
    /** "MANAGEMENT" or "EMPLOYEE": which door the user signed in through. */
    const val SESSION_PORTAL = "attendants.session.portal"
    /** "true" once a company was created on this phone (local mode), so it is never overwritten. */
    const val LOCAL_COMPANY = "attendants.local.companyCreated"
    const val SERVER_URL = "attendants.server.url"
    const val SERVER_TOKEN = "attendants.server.token"
    const val SERVER_SNAPSHOT = "attendants.server.snapshot.v1"
    const val SYNC_QUEUE = "attendants.server.queue.v1"
}

expect fun provideKeyValueStore(): KeyValueStore
