# Fixtures HTML do SIGAA (100% Anonimizadas)

Todos os arquivos `.html` neste diretório são **sintéticos/anonimizados** no padrão estrutural do `si3.ufc.br/sigaa/`. **Nunca** commite HTML cru salvo do navegador.

## Como substituir ou complementar com páginas reais do seu SIGAA

1. No navegador (desktop), abra cada página desejada no `si3.ufc.br/sigaa/` e salve com `Ctrl + S` → *"Página da Web, somente HTML"* em uma pasta **fora** do repositório (ex.: `~/tmp/sigaa-raw/`).
2. Rode o script local de anonimização (Python 3 puro, 100% offline):
   ```bash
   python3 scripts/anonymize_sigaa_html.py ~/tmp/sigaa-raw/portal.html \
     --name "Seu Nome Completo" \
     --extra-term "seu.usuario" \
     --extra-term "sua_matricula" \
     -o android/app/src/test/resources/fixtures/sigaa/portal_discente.html
   ```
   Ou em lote:
   ```bash
   python3 scripts/anonymize_sigaa_html.py --in-dir ~/tmp/sigaa-raw --out-dir ~/tmp/sigaa-anon --name "Seu Nome Completo"
   ```
3. Revise manualmente o arquivo gerado com `grep` antes de copiar/commitar (confirme ausência de nome, matrícula, CPF, e-mail, `JSESSIONID` e `ViewState` real):
   ```bash
   grep -iE "(@|jsessionid|[0-9]{3}\.[0-9]{3}\.[0-9]{3}-[0-9]{2})" android/app/src/test/resources/fixtures/sigaa/*.html
   ```
4. Mantenha os nomes abaixo (ou adicione novos casos nos testes em `android/app/src/test/java/dev/facilita/sigaadebolso/data/sigaa/`):
   - `login_page.html` — tela de login (`verTelaLogin.do`)
   - `login_error.html` — retorno de credenciais inválidas
   - `login_captcha.html` — exemplo de tela com CAPTCHA (fallback WebView)
   - `vinculos.html` — seleção de múltiplos vínculos (`vinculos.jsf`)
   - `portal_discente.html` — portal com turmas, horários e locais/blocos
   - `course_info.html` — turma virtual (ementa, notícias, tópicos e materiais)
   - `attendance.html` — relatório de frequência/faltas
   - `grades.html` — tabela `tabelaRelatorio` ("Ver Notas")
   - `participants.html` — lista de docentes, monitores e discentes
