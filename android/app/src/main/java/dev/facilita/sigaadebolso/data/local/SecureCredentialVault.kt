package dev.facilita.sigaadebolso.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.GeneralSecurityException
import java.util.Base64

private val Context.credentialsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sigaa_credential_vault",
)

/**
 * Cofre local criptografado usando Jetpack DataStore + Google Tink (AEAD AES-256-GCM).
 * No Android, a chave mestra do keyset reside no Android Keystore (nunca sai do hardware/SO).
 * Substitui a antiga EncryptedSharedPreferences (depreciada).
 */
class SecureCredentialVault internal constructor(
    private val dataStore: DataStore<Preferences>,
    private val aeadProvider: () -> Aead,
) : CredentialVault {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Volatile
    private var cachedAead: Aead? = null

    private fun aead(): Aead {
        val current = cachedAead
        if (current != null) return current
        return synchronized(this) {
            cachedAead ?: aeadProvider().also { cachedAead = it }
        }
    }

    override suspend fun read(): SigaaCredentials? = withContext(Dispatchers.IO) {
        val prefs = dataStore.data.first()
        val encoded = prefs[ENCRYPTED_PAYLOAD_KEY] ?: return@withContext null
        try {
            val ciphertext = Base64.getDecoder().decode(encoded)
            val plaintext = aead().decrypt(ciphertext, ASSOCIATED_DATA)
            val payload = json.decodeFromString<VaultPayload>(String(plaintext, Charsets.UTF_8))
            if (payload.username.isBlank() || payload.password.isEmpty()) {
                clear()
                null
            } else {
                SigaaCredentials(
                    username = payload.username,
                    password = payload.password,
                    selectedBondIndex = payload.selectedBondIndex,
                    selectedBondLabel = payload.selectedBondLabel,
                )
            }
        } catch (_: GeneralSecurityException) {
            // Chave invalidada ou dado corrompido: limpa o cofre para evitar falhas repetidas.
            cachedAead = null
            clear()
            null
        } catch (_: IllegalArgumentException) {
            clear()
            null
        } catch (_: Exception) {
            clear()
            null
        }
    }

    override suspend fun save(credentials: SigaaCredentials) = withContext(Dispatchers.IO) {
        require(credentials.username.isNotBlank()) { "Usuário não pode ser vazio." }
        require(credentials.password.isNotEmpty()) { "Senha não pode ser vazia." }

        val payload = VaultPayload(
            username = credentials.username.trim(),
            password = credentials.password,
            selectedBondIndex = credentials.selectedBondIndex,
            selectedBondLabel = credentials.selectedBondLabel,
        )
        val plaintext = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
        val ciphertext = try {
            aead().encrypt(plaintext, ASSOCIATED_DATA)
        } catch (_: GeneralSecurityException) {
            cachedAead = null
            aead().encrypt(plaintext, ASSOCIATED_DATA)
        }
        val encoded = Base64.getEncoder().encodeToString(ciphertext)

        dataStore.edit { prefs ->
            prefs[ENCRYPTED_PAYLOAD_KEY] = encoded
        }
        Unit
    }

    override suspend fun updateSelectedBond(index: Int, label: String?) {
        val current = read() ?: return
        save(current.copy(selectedBondIndex = index, selectedBondLabel = label))
    }

    override suspend fun clear() = withContext(Dispatchers.IO) {
        dataStore.edit { prefs ->
            prefs.remove(ENCRYPTED_PAYLOAD_KEY)
        }
        Unit
    }

    @Serializable
    private data class VaultPayload(
        val username: String,
        val password: String,
        val selectedBondIndex: Int? = null,
        val selectedBondLabel: String? = null,
    )

    companion object {
        private val ENCRYPTED_PAYLOAD_KEY = stringPreferencesKey("encrypted_credentials_v1")
        private val ASSOCIATED_DATA = "dev.facilita.sigaadebolso.credentials.v1".toByteArray(Charsets.UTF_8)

        private const val KEYSET_NAME = "sigaa_vault_keyset"
        private const val KEYSET_PREF_FILE = "sigaa_vault_keyset_prefs"
        private const val MASTER_KEY_URI = "android-keystore://sigaa_de_bolso_master_key"

        @Suppress("DEPRECATION")
        private fun buildAead(appContext: Context, useMasterKey: Boolean): Aead {
            val builder = AndroidKeysetManager.Builder()
                .withSharedPref(appContext, KEYSET_NAME, KEYSET_PREF_FILE)
                .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
            if (useMasterKey) {
                builder.withMasterKeyUri(MASTER_KEY_URI)
            }
            return builder.build().keysetHandle.getPrimitive(Aead::class.java)
        }

        private fun clearKeysetPrefs(appContext: Context) {
            appContext.getSharedPreferences(KEYSET_PREF_FILE, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .commit()
        }

        private fun createAeadSafely(appContext: Context): Aead {
            AeadConfig.register()
            return try {
                buildAead(appContext, useMasterKey = true)
            } catch (_: Exception) {
                // Recupera de keyset corrompido ou chave do Android Keystore invalidada após reinstall/update.
                clearKeysetPrefs(appContext)
                try {
                    buildAead(appContext, useMasterKey = true)
                } catch (_: Exception) {
                    // Fallback para bug de Android Keystore em fabricantes específicos (sandbox MODE_PRIVATE + allowBackup=false).
                    clearKeysetPrefs(appContext)
                    buildAead(appContext, useMasterKey = false)
                }
            }
        }

        fun create(context: Context): SecureCredentialVault {
            val appContext = context.applicationContext
            return SecureCredentialVault(
                dataStore = appContext.credentialsDataStore,
                aeadProvider = { createAeadSafely(appContext) },
            )
        }
    }
}
