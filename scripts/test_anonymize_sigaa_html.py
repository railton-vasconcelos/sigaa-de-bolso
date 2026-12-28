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

    def test_masks_real_ufc_sigaa_patterns(self) -> None:
        raw_ufc = """
        <div id="info-usuario">
          <div class="nome_vinculo_deslogar_unidade_periodo">
            <div class="nome_usuario"><p>PEDRO ALVES COSTA</p></div>
            <div class="info_unidade"><p>CENTRO DE CIENCIAS (11.00.01.21)</p></div>
          </div>
        </div>
        <a onclick="jsfcljs(document.forms['formAva'],'formAva:arq,formAva:arq,id,123456,key,8b9331995e5be6196a6d65b7f9ce2e9a','_blank')">pdf</a>
        <table class="participantes">
          <tr class="odd">
            <td><strong><a href="https://www.si3.ufc.br/site/prof.real">PROF REAL DA SILVA</a></strong></td>
            <td><a onclick="Mensagem.show(1, 'prof.real');">msg</a></td>
          </tr>
          <tr class="even">
            <td>
              <strong>ALUNO REAL SOUZA <a href="#" onclick="A4J.AJAX.Submit('f',event,{'parameters':{'idPessoa':987654}})">p</a></strong>
              Matrícula: <em>601294</em>
              E-mail: <em>aluno.real@alu.ufc.br</em>
            </td>
          </tr>
        </table>
        <table class="tabelaRelatorio">
          <thead><tr><th>Matrícula</th><th>Nome</th><th>Unid. 1</th></tr></thead>
          <tbody>
            <tr class="linhaPar">
              <td>601294</td>
              <td>PEDRO ALVES COSTA</td>
              <td>4,0</td>
            </tr>
          </tbody>
        </table>
        """
        sanitized, stats = SigaaHtmlAnonymizer().anonymize(raw_ufc)
        for leaked in [
            "PEDRO ALVES COSTA",
            "CENTRO DE CIENCIAS",
            "8b9331995e5be6196a6d65b7f9ce2e9a",
            "prof.real",
            "PROF REAL DA SILVA",
            "ALUNO REAL SOUZA",
            "987654",
            "601294",
            "aluno.real@alu.ufc.br",
        ]:
            self.assertNotIn(leaked, sanitized, f"Padrão real UFC vazou: {leaked}")

        self.assertIn(",key,ANON_KEY", sanitized)
        self.assertIn("https://www.si3.ufc.br/site/docente.anon", sanitized)
        self.assertIn("Mensagem.show(1, 'usuario.anon')", sanitized)
        self.assertIn("'idPessoa':0", sanitized)
        self.assertIn("DOCENTE EXEMPLO 01", sanitized)
        self.assertIn("UNIDADE EXEMPLO - CAMPUS EXEMPLO", sanitized)
        self.assertGreaterEqual(stats.get("person_name", 0), 4)
        self.assertGreaterEqual(stats.get("registration", 0), 2)


if __name__ == "__main__":
    unittest.main()
