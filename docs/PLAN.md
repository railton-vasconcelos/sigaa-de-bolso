# Plano de Trabalho — SIGAA de Bolso (`/agenda`)

> Plano oficial de execução em **6 marcos** (Fase 1 Web + Fase 2 APK Android), alinhado a `facilita/docs/ARCHITECTURE.md` e ao Design System **02. Instrumento**.

---

## 1. Problema, Objetivo e Princípios Inegociáveis

- **Dor real:** conferir horários no SIGAA, lançar manualmente no Google Agenda, lembrar quais dias são feriado/recesso na UFC, achar o bloco no campus e controlar faltas (em dias/encontros), notas e participantes das turmas.
- **Resultado esperado:**
  - **Fase 1 — Web / PWA (`https://facilita.dev/agenda/`, Worker `facilita-agenda`):** subir o PDF do Atestado de Matrícula e sair com Google Agenda sincronizado (agenda dedicada, sem feriados/recessos, com link pro bloco), `.ics` (RFC 5545) ou papel de parede PNG `1080×1920` — sem instalar app e sem senha.
  - **Fase 2 — APK Android opcional (`android/`):** conectar direto do celular no `si3.ufc.br` para entregar um "SIGAA melhorado" (turmas, horários, informações/plano de ensino, participantes da turma, faltas em horas/dias, notas e simulador UFC) + widgets nativos configuráveis na tela inicial.
- **Princípios inegociáveis:**
  - **Zero backend no HAIKU (`192.168.10.125`):** sem proxy, sem banco remoto e sem container dedicado.
  - **Zero senha do SIGAA em servidor:** a Web usa apenas PDF em memória; o APK conversa diretamente do aparelho com `si3.ufc.br`.
  - **Zero telemetria:** sem analytics, pixels ou envio silencioso de erros.
  - **Design System `02. Instrumento`:** Dark Mode First (`#0F1115`), Light Mode fosco (`#D2D7DE`), `IBM Plex Sans` + `IBM Plex Mono`, `tabular-nums`, `--radius-btn: 12px` e logo `Corta Caminho /`.
- **Fonte oficial dos dados:** [Calendário Universitário da UFC](https://www.ufc.br/calendario-universitario) e Atestado de Matrícula / SIGAA UFC (`https://si3.ufc.br/sigaa/`).

---

## 2. Decisões Aprovadas (2026-12-27)

| Eixo | Decisão fechada |
| --- | --- |
| **Ordem de entrega** | Fechar e publicar primeiro a **Web (`facilita.dev/agenda`)** (Marcos 1–2); em seguida construir o **APK Android** (Marcos 3–6). |
| **Stack Android** | **Kotlin 2.1 Nativo** + **Jetpack Compose** + **Jetpack Glance** + **OkHttp 4** + **Jsoup** (+ `WebView` fallback local) + **Room** + **Jetpack DataStore + Google Tink (Android Keystore)** *(substituindo `EncryptedSharedPreferences`, depreciada)* + **WorkManager** + DI manual (`AppContainer`). |
| **Distribuição do APK** | **GitHub Releases** (grátis, build público no Actions + checksum `SHA256SUMS.txt`), sem Play Store por enquanto. |
| **Compilação Android** | **GitHub Actions** inicialmente (sem exigir JDK/Android SDK local agora). |
| **Calendário dinâmico sem servidor** | O Worker estático `facilita-agenda` também publica `/agenda/calendario-ufc.json` para o APK consultar atualizações de feriados/recessos sem novo release. |
| **Entrada na Web** | Apenas upload local do **PDF do Atestado de Matrícula** (`pdfjs-dist`), sem input manual `24M12`. |

---

## 3. Roadmap de Execução (6 Marcos)

### Marco 1 — Polimento Web & Calendário Oficial (`web/`)
- [x] Corrigir bug de timezone no `RRULE;UNTIL` em `web/src/features/agenda/lib/ics.ts` e `web/src/features/agenda/lib/google-calendar.ts` (`America/Fortaleza` UTC-3: converter fim do dia local para `(untilDate + 1 dia)T025959Z` para não cortar aulas noturnas `21:00–22:00`).
- [x] Corrigir edge case em `web/src/features/agenda/lib/calendar-builder.ts` quando `DTSTART` da primeira ocorrência cai em feriado/recesso (avançar `+7 dias` e remover essa data do `EXDATE`).
- [x] Expandir `web/src/features/agenda/lib/types.ts` e `web/src/data/calendario-ufc.json` com:
  - `recesses` multi-dia (`startDate..endDate`, ex.: Encontros Universitários e recessos oficiais).
  - Escopos de campi UFC (`nacional`, `ceara`, `ufc`, `fortaleza`, `sobral`, `quixada`, `russas`, `crateus`, `itapaje`).
  - Conferência CEPE de `2026.1`, `2026.2`, `2027.1` (`2027-03-01` a `2027-07-22`) e adição de `2027.2` (`2027-08-09` a `2027-12-22`).
- [x] Expor `calendario-ufc.json` no build (`dist/calendario-ufc.json`) a partir da mesma fonte única `web/src/data/calendario-ufc.json`.
- [x] Mapear `colorIndex` → `colorId` no Google Calendar + seletor de lembrete padrão (`Sem aviso` / `15 min` / `30 min`) aplicado em `VALARM` (`.ics`) e `reminders.overrides` (Google Calendar).
- [x] Permitir desmarcar feriados/recessos individuais na `AgendaPage.tsx` e adicionar seção/modal de **Privacidade & Auditoria** (requisito da verificação OAuth do Google).
- [x] Criar suíte `web/tests/google-calendar.test.ts` e expandir `calendar-builder.test.ts` e `ics.test.ts`.

### Marco 2 — Publicação Web (`facilita.dev/agenda`) & Integração no Hub
- [x] Criar repositório público `railton-vasconcelos/sigaa-de-bolso` no GitHub e validar CI verde (`.github/workflows/ci.yml`).
- [x] **[Ação manual do Railton]** Criar OAuth Client ID Web na Google Cloud Console (origem `https://facilita.dev`, escopo restrito `calendar.app.created`) e fornecer `VITE_GOOGLE_CLIENT_ID`.
- [x] Publicar Cloudflare Worker `facilita-agenda` (`VITE_BASE_PATH=/agenda/ VITE_HUB_URL=/ VITE_BLOCO_URL=/bloco npm run build && npx cf deploy ./dist`).
- [x] Atualizar `facilita/docs/catalog.json` (`id: 4` → `status: "live"`), `facilita/docs/ROADMAP.md` e `facilita/README.md`.

### Marco 3 — Fundação Android (`android/`)
- [x] Scaffolding Gradle (`gradle/libs.versions.toml`, Kotlin 2.1, Jetpack Compose, Jetpack Glance, Room, DataStore + Tink, OkHttp 4, Jsoup, WorkManager).
- [x] `InstrumentoTheme` (Dark `#0F1115`, Light fosco `#D2D7DE`, `IBM Plex Sans` + `IBM Plex Mono`, logo `Corta Caminho /`).
- [x] `domain/rules/UfcRules.kt` (paridade 1:1 com `web/src/features/agenda/lib/ufc-rules.ts`) + `NextClassResolver.kt` + testes JVM.
- [x] Workflow `.github/workflows/android-ci.yml` (`./gradlew testDebugUnitTest lintDebug assembleDebug`).

### Marco 4 — Cliente SIGAA & Parsers (`si3.ufc.br`)
- [x] Script local de anonimização de HTML do SIGAA (`scripts/anonymize_sigaa_html.py`, 100% offline; remove nome, matrícula/SIAPE, CPF, RG, e-mail, telefone, fotos e tokens de sessão/ViewState).
- [x] **[Calibração com HTML real do SIGAA]** Estrutura real do `si3.ufc.br` capturada via sessão local e validada sem salvar PII no repo (`Portal`, `Turma Virtual`, `Mapa de Freqüências`, `Ver Notas`, `Participantes`). Anonimizador endurecido (`#info-usuario .nome_usuario`, `Matrícula: <em>`, `table.participantes`, `table.tabelaRelatorio`, `jsfcljs` CSV `,key,`, `idPessoa`, `Mensagem.show`, `/site/<docente>` — zero residual na auditoria). Os 5 parsers foram calibrados com 5 fixtures reais-estruturais 100% fictícias (`ufc_real_*.html`) e testes dedicados. *(Tela `vinculos.jsf` não apareceu na conta de teste e segue coberta pela fixture sintética.)*
- [x] Implementar `SigaaClient` (`OkHttp 4` + `SigaaCookieJar` em memória + `javax.faces.ViewState` + bloqueio de redirect externo), `SigaaLoginFlow` (HTTP + `vinculos.jsf` + interface `SigaaWebViewFallback`) e cofre seguro (`SecureCredentialVault` com DataStore + Google Tink / Android Keystore) conectado ao `AppContainer`.
- [x] Implementar e testar 5 parsers `Jsoup` isolados com JUnit + `MockWebServer` (`PortalParser`, `CourseInfoParser`, `AttendanceParser`, `GradesParser` e `ParticipantsParser`) — `.github/workflows/android-ci.yml` verde no run `52207358200` (34 testes JVM, `lintDebug` e `assembleDebug`).

### Marco 5 — UI "SIGAA Melhorado" + Sync Background
- [x] Telas Compose no Design System **02. Instrumento** (`IBM Plex Sans` + `IBM Plex Mono` estáticas embutidas em `res/font/`, `tabular-nums`, `--radius-btn: 12px`, `CortaCaminhoLogo`): `LoginScreen` (com seleção de vínculo `vinculos.jsf` e fallback `WebView` local isolada), `HomeScreen` (Próxima Aula via `NextClassResolver` + Semáforo via `UfcRules` + link `facilita.dev/bloco/?q=<bloco>`), `TimetableScreen` (grade semanal + lista por dia + export `.ics` RFC 5545), `CourseDetailScreen` (4 abas: Informações, Faltas em horas/dias, Notas & Simulador UFC, Participantes com busca) e `SettingsScreen` (tema, sync 6/8/12h, notificações, campus/calendário UFC estático, privacidade & auditoria, logout/limpar cofre).
- [x] Cache offline-first via `Room` (`SigaaDatabase`, `SigaaDao`, `CourseEntity`, `CourseSnapshotCodec`) + `SigaaSyncEngine` (com `SigaaCourseMenuExtractor` e tolerância a falha parcial) + `SigaaSyncWorker` (`WorkManager` 6–12h com `NetworkType.CONNECTED` + `BatteryNotLow` + refresh manual) + `ChangeDetector` + `LocalNotifier` (nova nota, nova falta, alerta ≥ 75%/80% do limite, novo arquivo/tarefa) + 6 novas suítes JVM (`ChangeDetectorTest`, `IcsExporterTest`, `UfcCalendarTest`, `SigaaCourseMenuExtractorTest`, `CourseSnapshotCodecTest`, `SigaaSyncEngineTest`) — `.github/workflows/android-ci.yml` verde no run `52211516264` (commit `84ad5ac`: `testDebugUnitTest`, `lintDebug`, `assembleDebug`).

### Marco 6 — Widgets Glance + Release Pública do APK
- [x] `CourseCardWidget` (2×2 / 4×1 redimensionável com `CourseWidgetConfigActivity` para escolher qual cadeira o widget acompanha — permitindo 1 widget por cadeira com nome, código, bloco/sala, próximo horário, faltas em horas/dias e nota; toque no bloco abre `https://facilita.dev/bloco/?q=<bloco>` e toque no card abre direto a turma via `MainActivity.EXTRA_COURSE_KEY`).
- [x] `SemesterOverviewWidget` (4×2+ lista rolável com todas as cadeiras, faltas em horas/dias, semáforo e notas; toque na linha abre a turma e toque no bloco abre `facilita.dev/bloco`).
- [x] Atualização automática dos widgets após cada sync, logout, troca de tema/campus ou atualização do calendário (`WidgetUpdater` conectado em `SigaaRepository` / `AppContainer` / `SigaaDeBolsoApp`), receivers/providers registrados no `AndroidManifest.xml` e suíte JVM `WidgetStateMapperTest`.
- [x] Assinatura condicional `release` em `android/app/build.gradle.kts`, revisão de `android/app/proguard-rules.pro`, workflow `.github/workflows/android-release.yml` (tags `android-v*` → APK assinado + `SHA256SUMS.txt` no GitHub Releases) e banner de download atualizado em `web/src/features/agenda/AgendaPage.tsx` (`https://github.com/railton-vasconcelos/sigaa-de-bolso/releases/latest`). Commit `ae5501a` — `Android CI` verde no run `52212455298` (`testDebugUnitTest`, `lintDebug`, `assembleDebug`) e `CI` web verde no run `52212455297`.
- [ ] **[Ação manual do Railton antes da primeira tag `android-v*`]** Gerar a keystore Android (guardar fora do repo com backup seguro) e cadastrar os **4 GitHub Secrets** no repositório `railton-vasconcelos/sigaa-de-bolso`:
  - `ANDROID_KEYSTORE_BASE64` — conteúdo da keystore codificado em base64 (ex.: `base64 -w0 release-keystore.jks`)
  - `ANDROID_KEY_ALIAS` — alias da chave (ex.: `sigaa-de-bolso`)
  - `ANDROID_KEYSTORE_PASSWORD` — senha da keystore
  - `ANDROID_KEY_PASSWORD` — senha da chave privada
  ```bash
  keytool -genkeypair -v -keystore release-keystore.jks -storetype PKCS12 \
    -alias sigaa-de-bolso -keyalg RSA -keysize 4096 -validity 10000
  # Depois, cadastrar os 4 secrets (ex.: gh secret set ... --repo railton-vasconcelos/sigaa-de-bolso)
  # E disparar a primeira release pública:
  git tag android-v0.1.0 && git push origin android-v0.1.0
  ```

---

## 4. Fora de Escopo

- Servidor intermediário ou proxy de login do SIGAA no HAIKU.
- Input manual de código `24M12` ou aba de colar texto na Web (apenas upload de PDF).
- Telemetria, analytics, contas de usuário ou banco na nuvem.
- Publicação na Google Play Store neste ciclo inicial.

---

## 5. Riscos e Pontos de Atenção

1. **Formato do texto extraído do PDF:** calibrado no layout real da UFC (`CB0535 - NOME`, docente, `Local: Bloco 919 - Sala 05` ou `Sala 1067 - Bloco 924`, horários `SEG 14:00-16:00` e `Duração da Turma: (DD/MM/AAAA a DD/MM/AAAA)`), com suporte a extração mesclada por Y e stream coluna-a-coluna.
2. **Datas do calendário acadêmico:** quando o PDF traz a duração das turmas, `verified` é automaticamente `true`; nos demais casos, `calendario-ufc.json` serve de fallback e o aluno pode ajustar início/fim na tela.
3. **Verificação OAuth Google Calendar:** o escopo `calendar.app.created` é restrito, mas ainda exige tela de consentimento e política de privacidade pública em `facilita.dev/agenda` para remover o limite de test users. Enquanto isso, `.ics` e PNG funcionam para todos.
4. **Mudanças de HTML/ViewState no `si3.ufc.br` (Fase 2):** isolar os parsers em módulo próprio testado com fixtures HTML anonimizadas, respeitar intervalos de sync (`WorkManager` 6–12h) e manter fallback `WebView` local.

---

## 6. Critérios de Pronto (DoD)

### Fase 1 — Web (`facilita.dev/agenda`)
- [x] Estrutura Feature-First + lógica pura isolada em `web/src/features/agenda/lib/`
- [x] `typecheck`, `test` e `build` passando (base inicial com 16 testes)
- [x] Marco 1 concluído (timezone `UNTIL`, `DTSTART` em feriado, recessos multi-dia, campi UFC, `2027.2`, `colorId`/lembretes, Privacidade & Auditoria, `google-calendar.test.ts`, `dist/calendario-ufc.json`)
- [ ] Dark + Light fosco conferidos no desktop e mobile (`>= 44px`, sem scroll horizontal)
- [ ] Auditoria `grep -rnE "https?://" web/src/` alinhada com `SECURITY.md`
- [x] Worker `facilita-agenda` publicado e `facilita/docs/catalog.json` atualizado

### Fase 2 — Android (`android/`)
- [x] `./gradlew testDebugUnitTest lintDebug assembleDebug` verde no GitHub Actions (`52212455298`)
- [x] Widgets `CourseCardWidget` (por cadeira) e `SemesterOverviewWidget` implementados com testes JVM (`WidgetStateMapperTest`) — validação visual em device real (Dark/Light) pendente
- [ ] Release assinada publicada no GitHub Releases com `SHA256SUMS.txt` (aguardando keystore/secrets + primeira tag `android-v*`)
- [x] Banner de download atualizado em `web/src/features/agenda/AgendaPage.tsx` (redeploy do Worker `facilita-agenda` quando a primeira release sair)
