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
- [x] Parser calibrado no layout real do Atestado de Matrícula da UFC (horários por extenso `SEG 14:00-16:00`, docente, turma, duração da turma, cidade e extração de bloco antes/depois da sala)
- [x] Corte automático de feriados/recessos via `calendario-ufc.json` (`EXDATE`, filtrando feriado municipal de Fortaleza fora de Fortaleza)
- [x] Link direto `facilita.dev/bloco/?q=<bloco>` nos cards e na descrição dos eventos
- [x] Exportação `.ics` (RFC 5545, `America/Fortaleza`)
- [x] Sync Google Agenda client-side (`prompt: 'select_account'`, escopo `calendar.app.created`, idempotente via `extendedProperties.private`)
- [x] Papel de parede da grade semanal em PNG (`1080×1920`, Dark/Light **02. Instrumento**)
- [x] Regras puras UFC já isoladas e testadas (`ufc-rules.ts`) para reaproveitamento na Fase 2
- [x] Calibrar `atestado-parser.ts` com o layout real do Atestado de Matrícula da UFC (fixtures 100% anonimizadas)
- [ ] Conferir datas oficiais de início/fim dos demais semestres em `calendario-ufc.json` contra a resolução publicada pela UFC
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
1. **Formato do texto extraído do PDF:** calibrado no layout real da UFC (`CB0535 - NOME`, docente, `Local: Bloco 919 - Sala 05` ou `Sala 1067 - Bloco 924`, horários `SEG 14:00-16:00` e `Duração da Turma: (DD/MM/AAAA a DD/MM/AAAA)`), com suporte a extração mesclada por Y e stream coluna-a-coluna.
2. **Datas do calendário acadêmico:** quando o PDF traz a duração das turmas, `verified` é automaticamente `true`; nos demais casos, `calendario-ufc.json` serve de fallback e o aluno pode ajustar início/fim na tela.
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
