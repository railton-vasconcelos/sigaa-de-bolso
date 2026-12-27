# REPO_MAP — `sigaa-de-bolso`

Repositório híbrido (`web/` + `android/`), **público e auditável**, do ecossistema `facilita.dev`.
- **Rota pública:** `https://facilita.dev/agenda/`
- **Worker Cloudflare:** `facilita-agenda` (`basePath: '/agenda'`, `VITE_BASE_PATH=/agenda/`)
- **Regra inegociável:** zero servidor próprio, zero senha no backend, zero telemetria.

## Estrutura Principal
- `README.md` — visão geral, privacidade/auditoria e comandos
- `SECURITY.md` — inventário exato de domínios externos e política de builds reproduzíveis
- `LICENSE` — MIT
- `docs/PLAN.md` — escopo Fase 1 (Web) + Fase 2 (APK), riscos e DoD
- `docs/PRIVACY-AND-AUDIT.md` — guia de auditoria (DevTools, escopo Google, grep de URLs)
- `android/README.md` — spec da Fase 2 (Kotlin + Compose + Glance + Keystore + WorkManager)
- `.github/workflows/ci.yml` — CI Node 22 (`typecheck`, `test`, `build` em `web/`)
- `web/` — App Web / PWA (Vite + React 18 + TS + Zod + `pdfjs-dist` + `vite-plugin-pwa` + Vitest)
  - `web/cloudflare.config.ts` — config Worker `facilita-agenda`
  - `web/.env.example` — `VITE_BASE_PATH`, `VITE_HUB_URL`, `VITE_BLOCO_URL`, `VITE_GOOGLE_CLIENT_ID`
  - `web/src/data/calendario-ufc.json` — feriados nacionais/CE/Fortaleza e janelas `2026.1`, `2026.2`, `2027.1`
  - `web/src/styles/{tokens,base,agenda}.css` — tokens **02. Instrumento** (Dark `#0F1115` / Light fosco `#D2D7DE`, zero hex solto em feature)
  - `web/src/lib/theme.ts` — persistência `facilita-theme-mode`
  - `web/src/components/BrandMark.tsx` — logo oficial `Corta Caminho /` + `ThemeToggle`
  - `web/src/features/agenda/`
    - `AgendaPage.tsx` — casca visual `/agenda`, grade semanal, lista com docente/bloco, ações (Google Agenda, `.ics`, PNG 9:16)
    - `components/PdfDropzone.tsx` — upload **exclusivo** de PDF (sem input manual)
    - `hooks/useAgendaImport.ts` — leitura PDF em memória via `pdfjs-dist` + agrupamento por Y
    - `lib/types.ts` — schemas Zod (`ScheduleSlot`, `CourseSection`, `ParsedAtestado`, `SemesterCalendar`, `RecurringClassEvent`)
    - `lib/atestado-parser.ts` — parser real da UFC (`SEG 14:00-16:00`, docente, turma, duração, cidade, bloco antes/depois da sala)
    - `lib/calendar-builder.ts` — janelas por turma, filtro de feriado municipal de Fortaleza, `EXDATE`
    - `lib/ics.ts` — gerador RFC 5545 (`America/Fortaleza`, CRLF, `EXDATE`)
    - `lib/google-calendar.ts` — OAuth client-side (`select_account`, `calendar.app.created`, GSI sob demanda, diff idempotente)
    - `lib/grade-png.ts` — Canvas 2D `1080×1920` (Dark/Light **02. Instrumento**)
    - `lib/ufc-rules.ts` — faltas 25% em dias/horas + média 7,0 / AF 5,0 (pronto pra Fase 2)
  - `web/tests/` — 4 suítes Vitest (`atestado-parser`, `calendar-builder`, `ics`, `ufc-rules`)

## Decisões Fechadas
1. **Ordem de entrega:** Web (`facilita.dev/agenda`, Marcos 1–2) primeiro; depois APK Android (Marcos 3–6) conforme `docs/PLAN.md`.
2. **Entrada na Web:** apenas upload do PDF do Atestado de Matrícula (sem `24M12` e sem colar texto).
3. **Privacidade:** fixtures em testes são 100% anonimizadas; zero dados pessoais no repo; zero backend no HAIKU.
4. **Google Agenda:** escopo restrito `calendar.app.created` + `prompt: 'select_account'` + agenda dedicada `UFC — <semestre>`.
5. **Cross-over e calendário estático:** link `https://facilita.dev/bloco/?q=<bloco>` nos cards, eventos e widgets + `/agenda/calendario-ufc.json` estático servido pelo Worker `facilita-agenda`.
6. **Stack & distribuição Android:** Kotlin 2.1 + Compose + Glance + Room + DataStore/Tink (Keystore) + OkHttp/Jsoup (+ WebView fallback) + WorkManager; build via GitHub Actions e distribuição via GitHub Releases (`SHA256SUMS.txt`), sem Play Store inicialmente.

## Comandos de Validação
```bash
cd web && npm run typecheck && npm test && npm run build
```

## Próximos Passos (6 Marcos em `docs/PLAN.md`)
1. **Marco 1 (`web/`):** corrigir timezone `UNTIL` noturno (UTC-3), `DTSTART` em feriado, `recesses` multi-dia + campi UFC + `2027.2`, publicar `dist/calendario-ufc.json`, `colorId`/lembretes, desmarcar feriados/recessos, seção de Privacidade & Auditoria e `google-calendar.test.ts`.
2. **Marco 2 (Deploy Web + Hub):** criar repo remoto no GitHub, configurar `VITE_GOOGLE_CLIENT_ID`, `cf deploy` do Worker `facilita-agenda` e atualizar `facilita/docs/catalog.json`, `ROADMAP.md` e `README.md`.
3. **Marcos 3–6 (`android/`):** fundação Gradle/Compose/Glance + `UfcRules.kt`, cliente SIGAA/5 parsers com fixtures anonimizadas, UI "SIGAA melhorado" + `WorkManager`, widgets `CourseCardWidget` (por cadeira) / `SemesterOverviewWidget` e release assinada no GitHub Actions.
