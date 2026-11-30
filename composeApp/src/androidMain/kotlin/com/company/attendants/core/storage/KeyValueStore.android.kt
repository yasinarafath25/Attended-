package com.company.attendants.core.storage

import android.content.Context
import com.company.attendants.core.platform.AndroidPlatformContext

private class SharedPrefsKeyValueStore(context: Context) : KeyValueStore {
    private val prefs = context.getSharedPreferences("attendants_store", Context.MODE_PRIVATE)

    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }
}

private val storeInstance: KeyValueStore by lazy {
    AndroidPlatformContext.context()?.let { SharedPrefsKeyValueStore(it) } ?: InMemoryKeyValueStore()
}

actual fun provideKeyValueStore(): KeyValueStore = storeInstance
