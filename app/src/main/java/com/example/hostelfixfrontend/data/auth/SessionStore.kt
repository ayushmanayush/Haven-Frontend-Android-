package com.example.hostelfixfrontend.data.auth

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.sessionDataStore by preferencesDataStore(name = "hostelfix_session")

class SessionStore(private val context: Context) {
    private val accessKey = stringPreferencesKey("access_token")
    private val refreshKey = stringPreferencesKey("refresh_token")
    val accessToken: Flow<String?> = context.sessionDataStore.data.map { it[accessKey] }
    suspend fun save(access: String, refresh: String) = context.sessionDataStore.edit {
        it[accessKey] = access
        it[refreshKey] = refresh
    }
    suspend fun currentRefresh(): String? = context.sessionDataStore.data.first()[refreshKey]
    suspend fun clear() = context.sessionDataStore.edit { it.clear() }
}
