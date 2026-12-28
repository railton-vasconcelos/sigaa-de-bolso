package dev.facilita.sigaadebolso.data.sigaa

object TestFixtures {
    fun load(name: String): String {
        val stream = requireNotNull(
            TestFixtures::class.java.classLoader?.getResourceAsStream("fixtures/sigaa/$name"),
        ) {
            "Fixture não encontrada em resources/fixtures/sigaa/$name"
        }
        return stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }
}
