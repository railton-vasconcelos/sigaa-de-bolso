# Plano de Projeto — SIGAA de Bolso (`/agenda`)

## 1. Problema e Objetivo
- **Dor real:** conferir horários no SIGAA, lançar manualmente no Google Agenda, lembrar quais dias são feriado na UFC, achar o bloco no campus e controlar quantos dias ainda pode faltar em cada cadeira.
- **Resultado esperado em 1 clique:**
  - **Na Web (`/agenda`):** subir o PDF do Atestado de Matrícula e sair com Google Agenda sincronizado (agenda dedicada, sem feriados, com link pro bloco), `.ics` ou papel de parede PNG da semana — sem instalar APK e sem senha.
  - **No APK Android (Fase 2):** conectar direto no `si3.ufc.br` do próprio celular para ter painel "SIGAA melhorado", faltas em dias, calculadora UFC, widgets e alertas locais.
- **Público:** `UFC`

---

## 2. Escopo

### Fase 1 — Web / PWA (`web/`, rota `/agenda`)
- [x] Estrutura híbrida pública e auditável (`web/`, `android/`, `docs/`, `SECURITY.md`, CI)
- [x] Upload **exclusivo por PDF** do Atestado de Matrícula (100% client-side com `pdfjs-dist`)
- [x] Parser interno de expressões de horário SIGAA (`24M12`, etc.) e extração de número de bloco
- [x] Corte automático de feriados/recessos via `calendario-ufc.json` (`EXDATE`)
- [x] Link direto `facilita.dev/bloco/?q=<bloco>` nos cards e na descrição dos eventos
- [x] Exportação `.ics` (RFC 5545, `America/Fortaleza`)
- [x] Sync Google Agenda client-side (`prompt: 'select_account'`, escopo `calendar.app.created`, idempotente via `extendedProperties.private`)
- [x] Papel de parede da grade semanal em PNG (`1080×1920`, Dark/Light **02. Instrumento**)
- [x] Regras puras UFC já isoladas e testadas (`ufc-rules.ts`) para reaproveitamento na Fase 2
- [ ] Calibrar `atestado-parser.ts` com um PDF real anonimizado do Atestado de Matrícula da UFC
- [ ] Conferir datas oficiais de início/fim de semestre em `calendario-ufc.json` contra a resolução publicada pela UFC
- [ ] Configurar `VITE_GOOGLE_CLIENT_ID` e verificação do escopo OAuth na Google Cloud Console

### Fase 2 — APK Android (`android/`)
- [ ] Cliente HTTP direto para `si3.ufc.br` (JSF + `ViewState`) com fixtures HTML anonimizadas em testes
- [ ] Armazenamento seguro de credenciais no Android Keystore
- [ ] Painel "SIGAA melhorado" (faltas em horas **e em dias/encontros**, calculadora UFC 7,0 / AF 5,0, links diretos)
- [ ] Dois widgets nativos: **Próxima Aula** e **Semáforo do Semestre**
- [ ] Sync periódico respeitoso via `WorkManager` (6–12h) + alertas locais (nota, falta, arquivo novo)
- [ ] Build público via GitHub Actions nas Releases com checksum SHA-256

### Fora de escopo (não-escopo)
- Servidor intermediário ou proxy de login do SIGAA (regra inegociável do ecossistema)
- Input manual de código `24M12` ou aba de colar texto na Web (decisão fechada: apenas upload de PDF)
- Telemetria, analytics, contas de usuário ou banco na nuvem

---

## 3. Arquitetura e Stack
- **Onde roda:** `No navegador (browser-first)` na Web · `No aparelho do usuário (local-first)` no APK Android
- **Padrão:** Repositório híbrido (`web/` + `android/`), Feature-First + Domínio Puro (`web/src/features/agenda/lib/`)
- **Design System:** `02. Instrumento` (CSS puro, Dark Mode First `#0F1115` + Light Mode fosco `#D2D7DE`, `IBM Plex Sans` + `IBM Plex Mono`, `--radius-btn: 12px`, `Corta Caminho /`)
- **Worker Cloudflare:** `facilita-agenda` (`basePath: '/agenda'`, `VITE_BASE_PATH=/agenda/`)
- **Fonte oficial de dados:** [Calendário Universitário da UFC](https://www.ufc.br/calendario-universitario) e Atestado de Matrícula do SIGAA

---

## 4. Riscos e Pontos de Atenção
1. **Formato do texto extraído do PDF:** o layout do Atestado de Matrícula do SIGAA pode variar ligeiramente entre versões/campi (ex.: quebra de coluna, nome longo de disciplina, formato de sala/bloco). **Mitigação:** calibrar `atestado-parser.ts` com PDF real anonimizado e manter fixtures em `web/tests/`.
2. **Datas do calendário acadêmico:** `calendario-ufc.json` inicia com `verified: false` para os períodos letivos; o usuário sempre pode ajustar início/fim do semestre na própria tela antes de sincronizar.
3. **Verificação OAuth Google Calendar:** o escopo `calendar.app.created` é bem mais restrito que `calendar.events` / `calendar`, mas ainda exige tela de consentimento e política de privacidade pública em `facilita.dev` para remover o limite de test users.
4. **Mudanças de HTML/ViewState no `si3.ufc.br` (Fase 2):** isolar o scraper em módulo próprio testado com fixtures HTML anonimizadas e respeitar intervalos de sync (`WorkManager` 6–12h).

---

## 5. Checklist de Lançamento (DoD — Fase 1 Web)
- [x] Lógica pura testada com Vitest
- [x] `typecheck`, `test` e `build` passando
- [ ] Dark + Light fosco conferidos no desktop e mobile (`>= 44px`)
- [ ] Estados `loading`, `error` e `empty` conferidos com PDF real anonimizado
- [ ] Datas oficiais do semestre confirmadas em `calendario-ufc.json`
- [x] Fonte oficial visível no rodapé
- [ ] `catalog.json` atualizado no hub `facilita` ao publicar em produção
