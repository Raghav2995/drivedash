package com.drivedash.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.drivedash.domain.AppState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

val AppJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }

private val Context.dataStore by preferencesDataStore("drivedash")

/** Single app-private DataStore holding all state as JSON; updates are atomic. */
class Prefs(context: Context) {
    private val ds = context.applicationContext.dataStore
    private val key = stringPreferencesKey("state")

    private fun decode(s: String?): AppState =
        s?.let { runCatching { AppJson.decodeFromString<AppState>(it) }.getOrNull() } ?: AppState()

    val state: Flow<AppState> = ds.data.map { decode(it[key]) }

    suspend fun update(f: (AppState) -> AppState) {
        ds.edit { p -> p[key] = AppJson.encodeToString(AppState.serializer(), f(decode(p[key]))) }
    }
}
