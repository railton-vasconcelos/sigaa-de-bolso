# Brief de Planejamento — SIGAA de Bolso v0.2 / v0.3 (Frontend Mobile de Consulta)

> Documento-base para a próxima etapa de arquitetura e planejamento técnico do APK Android **SIGAA de Bolso**. Não altera código ainda — serve para alinhar escopo, telas, parsers, migrações de banco local e marcos antes da implementação.

---

## 1. Estado Atual Validado (2026-12-28)

- **Web / PWA (`web/`):** publicada em `https://facilita.dev/agenda/` (Worker `facilita-agenda`, commit `fa8cf8c`, CI `.github/workflows/ci.yml` verde). Foco exclusivo em conversão local de PDF do Atestado de Matrícula → Google Agenda (escopo mínimo `calendar.app.created`), `.ics` (RFC 5545) e papel de parede PNG.
- **APK Android (`android/`):** release pública **`android-v0.1.4`** (`https://github.com/railton-vasconcelos/sigaa-de-bolso/releases/tag/android-v0.1.4`), validada em aparelho real contra `si3.ufc.br`:
  - Rede e autenticação: `GlobalSign Root R46` embutida em `network_security_config.xml`, `HTTP/1.1`, retry para quedas transitórias de TCP SYN, upgrade HTTPS same-host, envio de `Referer` same-host e fallback de `WebView` local isolada em `verTelaLogin.do`.
  - Segurança/armazenamento: `SecureCredentialVault` (DataStore + Google Tink / Android Keystore, `allowBackup=false`), `Room` (`SigaaDatabase`, `SigaaDao`, `CourseEntity`, `CourseSnapshotCodec`), `WorkManager` (`SigaaSyncWorker` 6–12h), `ChangeDetector` e `LocalNotifier`.
  - UI atual: 5 telas Compose no Design System **02. Instrumento** (`LoginScreen`, `HomeScreen`, `TimetableScreen`, `CourseDetailScreen`, `SettingsScreen`) + 2 widgets Glance (`CourseCardWidget` configurável e `SemesterOverviewWidget`).
- **Decisão de produto:** manter **2 produtos** no mesmo repositório (`web/` para `/agenda` e `android/` como APK único = Frontend Mobile do SIGAA + Widgets + Alertas). Não duplicar motor de login, cofre e parsers em dois APKs distintos.

---

## 2. Estratégia Arquitetural — 80/20 Híbrida

### A. 100% Nativo em Jetpack Compose (Offline-First em Room)
Tudo que é **leitura, consulta, visualização estática e download**:

- **Turma Virtual completa (v0.2):**
  - Tópicos / conteúdo de aula organizados por unidade/data.
  - Materiais e arquivos da turma (listagem + download e abertura de PDFs/slides em 1 toque via leitor do sistema / `FileProvider`).
  - Notícias e avisos do docente (mural limpo + notificação local via `ChangeDetector` / `LocalNotifier`).
  - Tarefas, questionários e avaliações / prazos (linha do tempo unificada na Home e dentro da turma + alerta local 24h antes).
  - Visualização aprimorada das turmas atuais (mantendo compatibilidade total com `UfcRules`, `NextClassResolver` e widgets Glance).
- **Documentação e vida acadêmica (v0.3):**
  - Emissão e download em 1 toque de documentos PDF: Atestado de Matrícula, Declaração de Vínculo e Histórico Escolar.
  - Perfil acadêmico e indicadores: IRA, demais índices acadêmicos, carga horária integralizada / pendente e boletim de semestres anteriores.
  - Consulta de turmas/componentes curriculares e menu de atalhos organizados.

### B. WebView Isolada Autenticada ("Abrir no SIGAA")
Tudo que é **escrita, mutação JSF ou fluxo crítico/raro** permanece no site oficial dentro da `WebView` isolada do app reaproveitando o `JSESSIONID` ativo (sem risco de enviar `ViewState` ou botão JSF errado):

- Matrícula, rematrícula, ajuste e trancamento.
- Envio de arquivos de tarefa / TCC e submissão de questionários.
- Fóruns de discussão e enquetes.
- Avaliação institucional / docente.
- Alteração de cadastro e módulos menos frequentes (Biblioteca, Bolsas, etc.).

---

## 3. Princípios e Restrições Inegociáveis

1. **Zero backend / proxy próprio:** toda comunicação vai direto do aparelho do aluno para `si3.ufc.br`.
2. **Zero senha fora do aparelho** e **zero telemetria**.
3. **Zero PII no repositório:** toda captura de HTML para calibrar parsers deve passar antes por `scripts/anonymize_sigaa_html.py` e gerar fixtures 100% fictícias.
4. **Calibração baseada em evidência:** nenhum parser novo é escrito no chute — validar sempre com HTML real anonimizado + testes JVM (`JUnit` + `MockWebServer`).
5. **Migração Room segura:** qualquer nova tabela/coluna precisa de `Migration` explícita sem apagar dados em cache nem quebrar widgets de quem já está na `v0.1.4`.
6. **Design System `02. Instrumento`:** manter sobriedade (Dark `#0F1115`, Light fosco `#D2D7DE`, `IBM Plex Sans` + `IBM Plex Mono`, `tabular-nums`, sem excesso de neon) e compatibilidade com `CourseCardWidget` / `SemesterOverviewWidget`.
7. **Aviso claro de app não oficial** (sem usar brasão/marca oficial da UFC como app da STI).
8. **Resiliência e cortesia com o servidor:** sem polling agressivo em background; sync periódico 6–12h + pull-to-refresh sob demanda, degradando com elegância (*"não foi possível ler esta seção — abrir no SIGAA"*) se a STI mudar alguma tabela.
9. **Pipelines intactos:** preservar `.github/workflows/android-ci.yml` e `.github/workflows/android-release.yml`.

---

## 4. Entregáveis Esperados no Planejamento (Antes do Código)

1. **Arquitetura detalhada:** novas telas/abas, navegação, mapa de componentes Compose, fluxo de abertura autenticada da `WebView` e `FileProvider` para PDFs/arquivos.
2. **Schema Room e estratégia de migração** a partir da versão atual da `v0.1.4`.
3. **Especificação dos novos parsers `Jsoup`** e extensões do `SigaaSyncEngine` (com tolerância a falha parcial por seção).
4. **Lista exata de páginas HTML do `si3.ufc.br`** que precisamos capturar e anonimizar antes de implementar cada parser (ex.: Tópicos/Conteúdo, Materiais/Arquivos, Notícias, Tarefas, Documentos, Histórico/Boletim, Índices).
5. **Plano de implementação em marcos fechados (`v0.2`, `v0.3`, ...)** com critérios de aceite, testes JVM e verificação manual em aparelho real.
