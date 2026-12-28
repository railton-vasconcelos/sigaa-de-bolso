package dev.facilita.sigaadebolso.data.local

/**
 * Credenciais mantidas exclusivamente no aparelho (DataStore + Google Tink / Android Keystore).
 * Sobrescreve toString() para impedir vazamento acidental em logs ou stacktraces.
 */
data class SigaaCredentials(
    val username: String,
    val password: String,
    val selectedBondIndex: Int? = null,
    val selectedBondLabel: String? = null,
) {
    override fun toString(): String =
        "SigaaCredentials(username=[REDACTED], password=[REDACTED], selectedBondIndex=$selectedBondIndex)"
}
