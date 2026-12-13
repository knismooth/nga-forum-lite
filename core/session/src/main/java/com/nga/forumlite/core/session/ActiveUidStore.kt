package com.nga.forumlite.core.session

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 激活账号 uid 存储（SessionStore 的 DataStore 部分，架构说明） */
interface ActiveUidStore {
    val activeUid: Flow<String>

    suspend fun set(uid: String)

    suspend fun clear()
}

private val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore(name = "session_store")

class DataStoreActiveUidStore(
    context: Context,
) : ActiveUidStore {
    private val dataStore = context.sessionDataStore

    override val activeUid: Flow<String> =
        dataStore.data.map { it[KEY_ACTIVE_UID] ?: "" }

    override suspend fun set(uid: String) {
        dataStore.edit { it[KEY_ACTIVE_UID] = uid }
    }

    override suspend fun clear() {
        dataStore.edit { it.remove(KEY_ACTIVE_UID) }
    }

    companion object {
        private val KEY_ACTIVE_UID = stringPreferencesKey("active_uid")
    }
}
