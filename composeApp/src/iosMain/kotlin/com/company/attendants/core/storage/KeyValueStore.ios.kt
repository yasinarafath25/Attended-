package com.company.attendants.core.storage

import platform.Foundation.NSUserDefaults

private class UserDefaultsKeyValueStore : KeyValueStore {
    private val defaults = NSUserDefaults.standardUserDefaults

    override fun getString(key: String): String? = defaults.stringForKey(key)

    override fun putString(key: String, value: String) {
        defaults.setObject(value, forKey = key)
    }

    override fun remove(key: String) {
        defaults.removeObjectForKey(key)
    }
}

private val storeInstance: KeyValueStore by lazy { UserDefaultsKeyValueStore() }

actual fun provideKeyValueStore(): KeyValueStore = storeInstance
