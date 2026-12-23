# SIGAA de Bolso — Facilita

> Transforma o PDF do Atestado de Matrícula da UFC em agenda sincronizada no Google Agenda (com corte automático de feriados e link para o bloco), arquivo `.ics` e papel de parede da semana — 100% no seu navegador, sem servidor nosso.

- **Rota no Facilita:** [`/agenda`](https://facilita.dev/agenda/)
- **Onde roda:** `No navegador` (Web/PWA) · `No aparelho do usuário` (APK Android — Fase 2)
- **Status:** `MVP em desenvolvimento` (Fase 1 Web pronta; Fase 2 APK especificada)
- **Fonte oficial dos dados:** [Calendário Universitário da UFC](https://www.ufc.br/calendario-universitario) e Atestado de Matrícula emitido pelo [SIGAA UFC](https://si3.ufc.br/sigaa/)
- **Licença:** [MIT](LICENSE)

---

## Privacidade e Auditoria (Zero Vigilância)

Este repositório é público para que qualquer estudante possa conferir linha por linha que **não existe vigilância, coleta de dados nem servidor intermediário**:

- **Zero backend próprio:** não há API nossa recebendo seu PDF, matrícula, senha ou horários.
- **Zero senha na Web:** a versão Web (`facilita.dev/agenda`) funciona apenas com o upload local do PDF do Atestado de Matrícula, lido em memória via `pdfjs-dist`.
- **Escopo mínimo no Google Agenda:** ao sincronizar com sua conta Google (`prompt=select_account`), o app solicita apenas `calendar.app.created` — ele cria e gerencia exclusivamente a agenda dedicada `UFC — <semestre>`, **sem permissão para ler sua agenda pessoal**.
- **Script Google sob demanda:** o script de login do Google só é carregado se você clicar em **"Sincronizar com Google Agenda"**. Se apenas enviar o PDF e baixar `.ics`/PNG, nenhuma requisição de rede é feita ao Google.
- **Zero trackers/analytics:** nenhum pixel, cookie de rastreamento ou SDK de telemetria.

Veja a lista completa de domínios externos em [SECURITY.md](SECURITY.md) e o passo a passo de verificação em [docs/PRIVACY-AND-AUDIT.md](docs/PRIVACY-AND-AUDIT.md).

---

## O que faz

### Fase 1 — Web / PWA (`web/`, rota `/agenda`)
- Lê o **PDF do Atestado de Matrícula** do SIGAA 100% localmente no navegador.
- Corta automaticamente feriados nacionais, do Ceará, de Fortaleza e recessos previstos no [Calendário Universitário da UFC](https://www.ufc.br/calendario-universitario) (`EXDATE`).
- Extrai o número do bloco do local da turma e adiciona link direto para o mapa em [`facilita.dev/bloco`](https://facilita.dev/bloco/).
- Sincroniza de forma **idempotente** com o Google Agenda (escolhendo a conta Google, criando calendário separado `UFC — <semestre>` sem duplicar aulas ao reimportar).
- Gera download imediato de **`.ics`** (RFC 5545, `America/Fortaleza`) compatível com Google Agenda, Apple Calendar e Outlook.
- Exporta a grade semanal como **papel de parede PNG (1080×1920)** no padrão visual **02. Instrumento** (Dark ou Light fosco).

### Fase 2 — APK Android (`android/`, planejado)
- Login direto do celular no `si3.ufc.br` (credenciais guardadas apenas no Android Keystore).
- Painel "SIGAA melhorado": faltas em horas **e em dias/encontros de aula**, calculadora de notas no padrão UFC (média 7,0 / AF 5,0) e links diretos.
- Widgets nativos (**Próxima Aula** e **Semáforo do Semestre**) + alertas locais via `WorkManager`.
- APK compilado publicamente via GitHub Actions nas Releases com checksum SHA-256.

---

## Arquitetura & Pastas (repositório híbrido)

Segue o padrão **Feature-First + Domínio Puro** definido em `facilita/docs/ARCHITECTURE.md` e o Design System **02. Instrumento**.

```text
sigaa-de-bolso/
├── web/                       # App Web / PWA (Vite + React + TS + Vitest + CF Worker)
│   ├── src/
│   │   ├── components/        # BrandMark (Corta Caminho /) e ThemeToggle
│   │   ├── data/              # calendario-ufc.json (feriados e janelas letivas)
│   │   ├── features/agenda/   # PdfDropzone, AgendaPage, hooks/ e lib/ pura
│   │   ├── lib/               # theme.ts (chave facilita-theme-mode)
│   │   └── styles/            # tokens.css, base.css e agenda.css
│   └── tests/                 # Testes unitários Vitest da lógica pura
├── android/                   # Especificação arquitetural do APK (Fase 2)
├── docs/
│   ├── PLAN.md                # Escopo, fases, riscos e DoD
│   └── PRIVACY-AND-AUDIT.md   # Guia de auditoria para estudantes
├── .github/                   # Template de PR e workflow de CI
├── SECURITY.md                # Política de segurança e domínios externos
└── LICENSE                    # MIT
```

---

## Como rodar localmente

```bash
cd web
npm install
cp .env.example .env    # opcional
npm run dev
```

## Scripts padrão (`cd web`)

| Comando | Descrição |
| --- | --- |
| `npm run dev` | Sobe o ambiente local |
| `npm run typecheck` | Checa tipos TypeScript (`tsc --noEmit`) |
| `npm test` | Roda testes unitários com Vitest |
| `npm run build` | Gera build de produção em `web/dist/` |
| `npm run preview` | Pré-visualiza o build gerado |

## Variáveis de ambiente (`web/.env.example`)

| Variável | Obrigatória | Descrição |
| --- | --- | --- |
| `VITE_BASE_PATH` | Não | Base path de deploy (`/agenda/` em produção, `/` em dev) |
| `VITE_HUB_URL` | Não | URL do hub principal Facilita (`https://facilita.dev`) |
| `VITE_BLOCO_URL` | Não | Base da ferramenta de blocos (`https://facilita.dev/bloco`) |
| `VITE_GOOGLE_CLIENT_ID` | Não | OAuth Client ID da Google Cloud (só necessário para sync direto com Google Agenda; o `.ics` e o PNG funcionam sem ela) |

## Contribuindo

- Branches: `feat/<escopo>-<resumo>`, `fix/<escopo>-<resumo>`
- Commits: Conventional Commits (`feat(agenda): descrição`)
- Antes de abrir PR: `cd web && npm run typecheck && npm test && npm run build`
- Qualquer novo domínio externo ou permissão precisa ser documentado em [SECURITY.md](SECURITY.md).
