package dev.facilita.sigaadebolso.data.local

interface CredentialVault {
    suspend fun read(): SigaaCredentials?
    suspend fun save(credentials: SigaaCredentials)
    suspend fun updateSelectedBond(index: Int, label: String?)
    suspend fun clear()
    suspend fun hasCredentials(): Boolean = read() != null
}
