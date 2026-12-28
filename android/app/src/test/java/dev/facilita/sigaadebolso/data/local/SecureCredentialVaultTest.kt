package dev.facilita.sigaadebolso.data.local

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.aead.AeadConfig
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SecureCredentialVaultTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createVault(file: File): Pair<SecureCredentialVault, androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>> {
        val aead = KeysetHandle.generateNew(KeyTemplates.get("AES256_GCM")).getPrimitive(Aead::class.java)
        val dataStore = PreferenceDataStoreFactory.create(
            produceFile = { file },
        )
        return SecureCredentialVault(dataStore = dataStore, aeadProvider = { aead }) to dataStore
    }

    @Test
    fun `salva le atualiza vinculo e limpa credenciais cifradas com Tink`() = runTest {
        val storeFile = File(tempFolder.newFolder(), "vault.preferences_pb")
        val (vault, _) = createVault(storeFile)

        assertNull(vault.read())
        assertFalse(vault.hasCredentials())

        val secretPassword = "super-secret-password-999"
        val creds = SigaaCredentials(
            username = "usuario.anon",
            password = secretPassword,
            selectedBondIndex = null,
        )
        // Garante que toString() nunca vaza usuário nem senha.
        assertFalse(creds.toString().contains("usuario.anon"))
        assertFalse(creds.toString().contains(secretPassword))

        vault.save(creds)
        assertTrue(vault.hasCredentials())

        // Confirma que o arquivo em disco NÃO armazena texto puro.
        val rawDiskBytes = storeFile.readBytes().toString(Charsets.ISO_8859_1)
        assertFalse(rawDiskBytes.contains("usuario.anon"))
        assertFalse(rawDiskBytes.contains(secretPassword))

        val loaded = vault.read()
        assertEquals("usuario.anon", loaded?.username)
        assertEquals(secretPassword, loaded?.password)
        assertNull(loaded?.selectedBondIndex)

        vault.updateSelectedBond(index = 1, label = "Monitoria")
        val updated = vault.read()
        assertEquals(1, updated?.selectedBondIndex)
        assertEquals("Monitoria", updated?.selectedBondLabel)

        vault.clear()
        assertNull(vault.read())
        assertFalse(vault.hasCredentials())
    }

    @Test
    fun `limpa payload corrompido sem lancar excecao`() = runTest {
        val storeFile = File(tempFolder.newFolder(), "corrupted.preferences_pb")
        val (vault, dataStore) = createVault(storeFile)

        dataStore.edit { prefs ->
            prefs[stringPreferencesKey("encrypted_credentials_v1")] = "NOT_VALID_CIPHERTEXT!!!"
        }

        assertNull(vault.read())
        assertFalse(vault.hasCredentials())
    }

    companion object {
        @BeforeClass
        @JvmStatic
        fun registerTink() {
            AeadConfig.register()
        }
    }
}
