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
1. **Entrada na Web:** apenas upload do PDF do Atestado de Matrícula (sem `24M12` e sem colar texto).
2. **Privacidade:** fixtures em `web/tests/` são 100% anonimizadas; zero dados pessoais no repo.
3. **Google Agenda:** escopo restrito `calendar.app.created` + `prompt: 'select_account'` + agenda dedicada `UFC — <semestre>`.
4. **Cross-over:** link `https://facilita.dev/bloco/?q=<bloco>` nos cards e eventos + papel de parede PNG.

## Comandos de Validação
```bash
cd web && npm run typecheck && npm test && npm run build
```

## Próximos Passos (para a próxima sessão)
1. Planejar e iniciar deploy Web (`VITE_GOOGLE_CLIENT_ID` na Google Cloud Console, criar repo remoto no GitHub, `cf deploy` do Worker `facilita-agenda`, atualizar `facilita/docs/catalog.json`).
2. Planejar Fase 2 (`android/`): cliente HTTP/JSF `si3.ufc.br`, Android Keystore, widgets Glance e workflow GitHub Actions para APK com SHA-256.
3. Conferir datas oficiais de `2026.1` e `2027.1` em `web/src/data/calendario-ufc.json`.
