import tempfile
import unittest
from pathlib import Path

from anonymize_sigaa_html import SigaaHtmlAnonymizer, main


SAMPLE_RAW_HTML = """<!DOCTYPE html>
<html>
<body>
  <div id="info-usuario">
    <p class="usuario"><span>MARIA DA SILVA SOUZA</span></p>
    <p class="unidade">Centro de Ciências - Fortaleza</p>
  </div>
  <form action="/sigaa/logar.do;jsessionid=ABCDEF123456.jvm1?dispatch=logOn&amp;idUsuario=987654" method="post">
    <input type="hidden" name="javax.faces.ViewState" value="j_id99:super_secret_state_xyz" />
    <input type="hidden" name="csrf_token" value="tok-999888777" />
    <input type="password" name="user.senha" value="senhaUltraSecreta" />
  </form>
  <table>
    <tr><th>Discente:</th><td>Maria da Silva Souza</td></tr>
    <tr><th>Docente:</th><td>Prof. Dr. João Pereira</td></tr>
    <tr><th>Matrícula:</th><td>543210</td></tr>
    <tr><th>CPF:</th><td>123.456.789-00</td></tr>
    <tr><th>E-mail:</th><td><a href="mailto:maria.silva@alu.ufc.br">maria.silva@alu.ufc.br</a></td></tr>
    <tr><th>Usuário:</th><td>mariasilva</td></tr>
    <tr><th>Telefone:</th><td>(85) 99123-4567</td></tr>
    <tr>
      <td><img src="/sigaa/verFoto?idFoto=112233&key=abcde12345" /></td>
      <td class="nome"><strong>Carlos Eduardo Lima</strong></td>
    </tr>
  </table>
  <a href="#" onclick="jsfcljs(document.getElementById('f'),{'idTurma':'778899','idFoto':'112233','javax.faces.ViewState':'state123'},'');return false">Abrir</a>
</body>
</html>
"""


class AnonymizeSigaaHtmlTest(unittest.TestCase):
    def test_masks_personal_data_and_session_tokens(self) -> None:
        anonymizer = SigaaHtmlAnonymizer(
            explicit_names=["Maria da Silva Souza"],
            extra_terms=["super_apelido_secreto"],
        )
        sanitized, stats = anonymizer.anonymize(SAMPLE_RAW_HTML + " super_apelido_secreto")

        forbidden_values = [
            "MARIA DA SILVA SOUZA",
            "Maria da Silva Souza",
            "João Pereira",
            "Carlos Eduardo Lima",
            "543210",
            "123.456.789-00",
            "maria.silva@alu.ufc.br",
            "mariasilva",
            "(85) 99123-4567",
            "ABCDEF123456.jvm1",
            "j_id99:super_secret_state_xyz",
            "tok-999888777",
            "senhaUltraSecreta",
            "987654",
            "112233",
            "abcde12345",
            "state123",
            "super_apelido_secreto",
        ]
        for secret in forbidden_values:
            self.assertNotIn(secret, sanitized, f"Dado sensível vazou: {secret}")

        # Mantém estrutura JSF e idTurma (não é dado pessoal)
        self.assertIn('name="javax.faces.ViewState" value="ANON_VIEWSTATE_TOKEN"', sanitized)
        self.assertIn(";jsessionid=ANON_SESSION_ID", sanitized)
        self.assertIn("'idTurma':'778899'", sanitized)
        self.assertIn("000.000.000-00", sanitized)
        self.assertIn("DOCENTE EXEMPLO 01", sanitized)
        self.assertIn("@anon.ufc.example", sanitized)
        self.assertIn("/sigaa/img/no_picture.png", sanitized)
        self.assertGreater(stats.get("cpf", 0), 0)
        self.assertGreater(stats.get("viewstate", 0), 0)
        self.assertGreater(stats.get("session_token", 0), 0)

    def test_cli_single_file_and_dry_run(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            src = Path(tmp) / "raw.html"
            dst = Path(tmp) / "anon.html"
            src.write_text(SAMPLE_RAW_HTML, encoding="utf-8")

            rc_dry = main([str(src), "-o", str(dst), "--dry-run"])
            self.assertEqual(rc_dry, 0)
            self.assertFalse(dst.exists())

            rc_real = main([str(src), "-o", str(dst), "--name", "Maria da Silva Souza"])
            self.assertEqual(rc_real, 0)
            self.assertTrue(dst.exists())
            output = dst.read_text(encoding="utf-8")
            self.assertNotIn("123.456.789-00", output)
            self.assertNotIn("ABCDEF123456", output)


if __name__ == "__main__":
    unittest.main()
