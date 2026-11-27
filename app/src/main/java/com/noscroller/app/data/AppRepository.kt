package com.noscroller.app.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.noScrollerDataStore by preferencesDataStore(name = "noscroller")

class AppRepository(context: Context) {
    private val dataStore = context.applicationContext.noScrollerDataStore
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private object Keys {
        val settings = stringPreferencesKey("settings")
        val accounts = stringPreferencesKey("accounts")
        val links = stringPreferencesKey("links")
        val usage = stringPreferencesKey("usage")
    }

    private val safeData: Flow<Preferences> = dataStore.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }

    val settings: Flow<AppSettings> = safeData.map { prefs ->
        decode(prefs[Keys.settings], AppSettings())
    }

    val accounts: Flow<List<Account>> = safeData.map { prefs ->
        decode(prefs[Keys.accounts], emptyList<Account>())
    }

    val links: Flow<List<SavedLink>> = safeData.map { prefs ->
        decode(prefs[Keys.links], emptyList<SavedLink>())
    }

    val usage: Flow<UsageState> = safeData.map { prefs ->
        decode(prefs[Keys.usage], UsageState())
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { prefs ->
            val current = decode(prefs[Keys.settings], AppSettings())
            prefs[Keys.settings] = json.encodeToString(transform(current))
        }
    }

    suspend fun upsertAccount(account: Account) {
        dataStore.edit { prefs ->
            val current = decode(prefs[Keys.accounts], emptyList<Account>())
            val updated = if (current.any { it.id == account.id }) {
                current.map { if (it.id == account.id) account else it }
            } else {
                current + account
            }
            prefs[Keys.accounts] = json.encodeToString(updated)
        }
    }

    suspend fun updateAccount(accountId: String, transform: (Account) -> Account) {
        dataStore.edit { prefs ->
            val current = decode(prefs[Keys.accounts], emptyList<Account>())
            prefs[Keys.accounts] = json.encodeToString(
                current.map { if (it.id == accountId) transform(it) else it }
            )
        }
    }

    suspend fun setDefaultAccount(accountId: String) {
        dataStore.edit { prefs ->
            val current = decode(prefs[Keys.accounts], emptyList<Account>())
            val target = current.firstOrNull { it.id == accountId } ?: return@edit
            prefs[Keys.accounts] = json.encodeToString(
                current.map { account ->
                    if (account.network == target.network) {
                        account.copy(isDefault = account.id == accountId)
                    } else {
                        account
                    }
                }
            )
        }
    }

    suspend fun deleteAccount(accountId: String) {
        dataStore.edit { prefs ->
            val current = decode(prefs[Keys.accounts], emptyList<Account>())
            val removed = current.firstOrNull { it.id == accountId }
            val remaining = current.filterNot { it.id == accountId }
            val normalized = if (removed != null && removed.isDefault) {
                val replacement = remaining.firstOrNull { it.network == removed.network }
                remaining.map { account ->
                    if (account.id == replacement?.id) account.copy(isDefault = true) else account
                }
            } else {
                remaining
            }
            prefs[Keys.accounts] = json.encodeToString(normalized)
        }
    }

    suspend fun addLink(link: SavedLink) {
        dataStore.edit { prefs ->
            val current = decode(prefs[Keys.links], emptyList<SavedLink>())
            val withoutDuplicate = current.filterNot { it.url == link.url }
            prefs[Keys.links] = json.encodeToString((listOf(link) + withoutDuplicate).take(200))
        }
    }

    suspend fun deleteLink(linkId: String) {
        dataStore.edit { prefs ->
            val current = decode(prefs[Keys.links], emptyList<SavedLink>())
            prefs[Keys.links] = json.encodeToString(current.filterNot { it.id == linkId })
        }
    }

    suspend fun clearLinks() {
        dataStore.edit { prefs -> prefs.remove(Keys.links) }
    }

    suspend fun setUsed(network: SocialNetwork, date: String, millis: Long) {
        dataStore.edit { prefs ->
            val current = decode(prefs[Keys.usage], UsageState())
            val base = if (current.date == date) current.used else emptyMap()
            val updated = base + (network.key to millis.coerceAtLeast(0L))
            prefs[Keys.usage] = json.encodeToString(UsageState(date = date, used = updated))
        }
    }

    suspend fun resetUsage() {
        dataStore.edit { prefs -> prefs.remove(Keys.usage) }
    }

    suspend fun clearAll() {
        dataStore.edit { prefs -> prefs.clear() }
    }

    private inline fun <reified T> decode(value: String?, fallback: T): T {
        if (value.isNullOrBlank()) return fallback
        return try {
            json.decodeFromString<T>(value)
        } catch (_: Exception) {
            fallback
        }
    }
}
