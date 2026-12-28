package dev.facilita.sigaadebolso.data.local

import org.junit.Assert.assertTrue
import org.junit.Test

class LastCrashStoreTest {
    @Test
    fun `formatCrashSummary inclui causa raiz, mensagem e frame do app`() {
        val root = IllegalStateException("Keystore indisponivel no aparelho")
        val wrapper = RuntimeException("Falha ao salvar credencial", root)

        val summary = LastCrashStore.formatCrashSummary(wrapper)

        assertTrue(summary.contains("IllegalStateException"))
        assertTrue(summary.contains("Keystore indisponivel no aparelho"))
        assertTrue(summary.contains("at LastCrashStoreTest."))
    }

    @Test
    fun `formatCrashSummary trunca mensagens muito longas e usa fallback sem mensagem`() {
        val longError = IllegalArgumentException("x".repeat(500))
        val longSummary = LastCrashStore.formatCrashSummary(longError)
        assertTrue(longSummary.length <= 350)

        val emptyError = NullPointerException()
        val emptySummary = LastCrashStore.formatCrashSummary(emptyError)
        assertTrue(emptySummary.contains("NullPointerException"))
        assertTrue(emptySummary.contains("sem detalhes"))
    }
}
