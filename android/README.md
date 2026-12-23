# SIGAA de Bolso — Android (Fase 2)

> Especificação inicial do APK Android **local-first**, complementar à ferramenta Web (`web/`).

## Princípio Inegociável

**Zero servidor nosso.** O app conversa diretamente do celular do estudante com `si3.ufc.br`, mantendo credenciais e histórico acadêmico exclusivamente no aparelho.

---

## Módulos Planejados

1. **Cliente SIGAA (`sigaa-client`)**
   - Fluxo HTTP/JSF (`ViewState` + cookies de sessão em memória) direto com `https://si3.ufc.br/sigaa/`.
   - Parser HTML isolado e coberto por testes unitários com fixtures HTML anonimizadas.
2. **Cofre Local (`security`)**
   - Login/senha guardados apenas com **Android Keystore** (`EncryptedSharedPreferences`).
   - Zero analytics, zero crash reporting externo, zero backup automático de credenciais em nuvem (`allowBackup=false`).
3. **Cache e Regras UFC (`domain` + `data`)**
   - Banco local SQLite/Room com snapshot das turmas, faltas, notas e anexos.
   - Espelha as regras já validadas em `web/src/features/agenda/lib/ufc-rules.ts`:
     - Limite de 25% de faltas em horas **e em dias/encontros de aula**.
     - Cálculo de nota necessária para aprovação direta (média `7,0`) e AF (`(média + AF) / 2 ≥ 5,0`, piso `4,0`).
4. **Sync em Background e Alertas Locais (`sync`)**
   - `WorkManager` com intervalo respeitoso (6–12h) + botão manual de atualizar.
   - Compara snapshot novo com anterior localmente para notificar:
     - Nova nota lançada.
     - Nova falta registrada ou alerta de proximidade do limite (≥ 75% / ≥ 80%).
     - Novo arquivo/tarefa publicado na turma.
5. **Widgets Nativos (Jetpack Glance)**
   - **Próxima Aula:** disciplina, horário, bloco/sala (deep link para `facilita.dev/bloco/?q=<bloco>`) e folga de faltas em dias.
   - **Semáforo do Semestre:** resumo visual verde/amarelo/vermelho de todas as cadeiras + última nota.
6. **Sync com Google Agenda (opcional)**
   - Mesma estratégia da Web: `prompt=select_account`, escopo `calendar.app.created`, calendário dedicado `UFC — <semestre>` e diff idempotente.

---

## Stack Sugerida

- **Kotlin + Jetpack Compose + Jetpack Glance** (widget nativo sem ponte extra, APK enxuto, `WorkManager` e Keystore nativos)
- Design System **02. Instrumento** (Dark Mode First `#0F1115`, Light Mode fosco `#D2D7DE`, `IBM Plex Sans` + `IBM Plex Mono`, `tabular-nums`)

---

## Build e Transparência

O APK será compilado exclusivamente via **GitHub Actions** a partir de tags públicas deste repositório, publicando checksum **SHA-256** em cada GitHub Release para verificação independente.
