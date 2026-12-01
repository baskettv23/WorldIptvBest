package com.worldiptvbest.app.core.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Almacén cifrado (AES-256 GCM, clave en Android Keystore) para claves API y tokens.
 * Nunca se guardan secretos en texto plano ni en DataStore.
 */
class SecureStore(context: Context) {

    private val prefs: SharedPreferences = create(context.applicationContext)
    private val _version = MutableStateFlow(0)

    /** Cambia cada vez que se modifica algún secreto (útil para refrescar estados en la UI). */
    val version: StateFlow<Int> = _version.asStateFlow()

    fun get(key: String): String? = prefs.getString(key, null)?.takeIf { it.isNotBlank() }

    fun put(key: String, value: String?) {
        prefs.edit().apply {
            if (value.isNullOrBlank()) remove(key) else putString(key, value.trim())
        }.apply()
        _version.value++
    }

    fun getLong(key: String): Long = prefs.getLong(key, 0L)

    fun putLong(key: String, value: Long) {
        prefs.edit().putLong(key, value).apply()
        _version.value++
    }

    fun remove(vararg keys: String) {
        prefs.edit().apply { keys.forEach { remove(it) } }.apply()
        _version.value++
    }

    companion object {
        private const val FILE = "wib_secure_store"

        const val TMDB_KEY = "tmdb_key"

        const val RD_MODE = "rd_mode" // "oauth" | "token"
        const val RD_ACCESS = "rd_access_token"
        const val RD_REFRESH = "rd_refresh_token"
        const val RD_CLIENT_ID = "rd_client_id"
        const val RD_CLIENT_SECRET = "rd_client_secret"
        const val RD_EXPIRES_AT = "rd_expires_at"

        const val TORBOX_KEY = "torbox_key"

        private fun build(context: Context): SharedPreferences {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            return EncryptedSharedPreferences.create(
                context,
                FILE,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }

        private fun create(context: Context): SharedPreferences = try {
            build(context)
        } catch (e: Exception) {
            // Si el Keystore se invalidó (p. ej. restauración de otro dispositivo) se reinicia el almacén.
            context.deleteSharedPreferences(FILE)
            build(context)
        }
    }
}
