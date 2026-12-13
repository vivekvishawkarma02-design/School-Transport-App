package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.orgSelectionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "org_selection_prefs"
)

interface OrgSelectionLocalStore {
    suspend fun loadSelectedOrgId(uid: String): String?
    suspend fun saveSelectedOrgId(uid: String, orgId: String?)
    suspend fun clearAll()
}

class DataStoreOrgSelectionLocalStore(context: Context) : OrgSelectionLocalStore {
    private val dataStore = context.applicationContext.orgSelectionDataStore

    override suspend fun loadSelectedOrgId(uid: String): String? {
        if (uid.isBlank()) return null
        val key = stringPreferencesKey(keyForUid(uid))
        return dataStore.data.map { prefs ->
            prefs[key]?.takeIf { it.isNotBlank() }
        }.first()
    }

    override suspend fun saveSelectedOrgId(uid: String, orgId: String?) {
        if (uid.isBlank()) return
        val key = stringPreferencesKey(keyForUid(uid))
        dataStore.edit { prefs ->
            val clean = orgId?.trim().orEmpty()
            if (clean.isEmpty()) {
                prefs.remove(key)
            } else {
                prefs[key] = clean
            }
        }
    }

    override suspend fun clearAll() {
        dataStore.edit { prefs ->
            prefs.clear()
        }
    }

    private fun keyForUid(uid: String): String = "selected_org_$uid"
}

class InMemoryOrgSelectionLocalStore : OrgSelectionLocalStore {
    private val store = LinkedHashMap<String, String>()

    override suspend fun loadSelectedOrgId(uid: String): String? = store[uid]

    override suspend fun saveSelectedOrgId(uid: String, orgId: String?) {
        if (orgId.isNullOrBlank()) {
            store.remove(uid)
        } else {
            store[uid] = orgId
        }
    }

    override suspend fun clearAll() {
        store.clear()
    }
}
