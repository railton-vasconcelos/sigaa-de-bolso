# SIGAA de Bolso — Android (Fase 2)

> Especificação arquitetural do APK Android **local-first**, complementar à ferramenta Web (`web/`). Roadmap completo em [`docs/PLAN.md`](../docs/PLAN.md).

## Princípio Inegociável

**Zero servidor nosso.** O app conversa diretamente do celular do estudante com `si3.ufc.br`, mantendo credenciais e histórico acadêmico exclusivamente no aparelho.

---

## Módulos Planejados

1. **Cliente SIGAA (`data/sigaa`)**
   - Fluxo HTTP/JSF (`OkHttp 4` + `CookieJar` + `javax.faces.ViewState`) direto com `https://si3.ufc.br/sigaa/`.
   - Suporte a seleção de múltiplos vínculos (`vinculos.jsf`) e **fallback de `WebView` local isolada** (apenas se o SIGAA exibir CAPTCHA ou mudança de fluxo de login).
   - 5 parsers `Jsoup` isolados e cobertos por testes JVM com `MockWebServer` e fixtures HTML anonimizadas:
     - `PortalParser` (turmas, horários, locais/blocos)
     - `CourseInfoParser` (ementa, notícias, tópicos/arquivos, avaliações)
     - `AttendanceParser` (faltas em horas, carga horária e histórico por data)
     - `GradesParser` (avaliações parciais, pesos, média e AF)
     - `ParticipantsParser` (docentes e colegas matriculados na turma, com busca)
2. **Cofre Local (`data/local`)**
   - Credenciais guardadas exclusivamente com **Jetpack DataStore + Google Tink (`AndroidKeysetManager` no Android Keystore)** — substituindo `EncryptedSharedPreferences` (depreciada).
   - Zero analytics, zero crash reporting externo, `allowBackup="false"` e `cleartextTrafficPermitted="false"`.
3. **Cache, Calendário e Regras UFC (`domain` + `data`)**
   - Banco local **Room** (SQLite offline-first) com snapshot das turmas, horários, informações, participantes, faltas, notas e anexos.
   - Espelha as regras já validadas em `web/src/features/agenda/lib/ufc-rules.ts` (`UfcRules.kt`):
     - Limite de 25% de faltas em horas **e em dias/encontros de aula**.
     - Cálculo de nota necessária para aprovação direta (média `7,0`) e AF (`(média + AF) / 2 ≥ 5,0`, piso `4,0`).
   - Calendário UFC embutido + atualização opcional via `GET https://facilita.dev/agenda/calendario-ufc.json` (arquivo estático público, sem backend).
4. **Sync em Background e Alertas Locais (`sync`)**
   - `WorkManager` com intervalo respeitoso (6–12h, `NetworkType.CONNECTED` + `BatteryNotLow`) + botão manual de atualizar.
   - `ChangeDetector` compara snapshot novo com anterior localmente para notificar:
     - Nova nota lançada.
     - Nova falta registrada ou alerta de proximidade do limite (≥ 75% / ≥ 80%).
     - Novo arquivo/tarefa publicado na turma.
5. **Widgets Nativos (Jetpack Glance)**
   - **Card da Cadeira (`CourseCardWidget`, 2×2 / 4×1 redimensionável):** configurável por disciplina via `CourseWidgetConfigActivity` (o estudante pode manter 1 widget por cadeira na tela inicial). Mostra nome, bloco/sala, horário, faltas em horas/dias e nota. Toque no bloco abre `facilita.dev/bloco/?q=<bloco>`; toque no card abre direto a turma no app.
   - **Semáforo do Semestre (`SemesterOverviewWidget`, 4×2+):** lista rolável com todas as cadeiras, faltas e notas.
6. **Sync com Google Agenda (opcional)**
   - Mesma estratégia da Web: `prompt=select_account`, escopo `calendar.app.created`, calendário dedicado `UFC — <semestre>` e diff idempotente.

---

## Stack Definida

- **Kotlin 2.1 + Jetpack Compose + Jetpack Glance + Room + DataStore + Google Tink (Android Keystore) + OkHttp 4 + Jsoup (+ WebView fallback local) + WorkManager**
- Injeção manual limpa (`AppContainer`, sem boilerplate pesado de Hilt/Dagger)
- Design System **02. Instrumento** (Dark Mode First `#0F1115`, Light Mode fosco `#D2D7DE`, `IBM Plex Sans` + `IBM Plex Mono`, `tabular-nums`, `--radius-btn: 12px`)

---

## Build, Distribuição e Transparência

- Compilação inicial exclusivamente via **GitHub Actions** (`.github/workflows/android-ci.yml` e `.github/workflows/android-release.yml`) a partir de tags públicas `android-v*`.
- Distribuição inicial via **GitHub Releases** (sem Play Store por enquanto), publicando o APK assinado e o checksum **`SHA256SUMS.txt`** em cada release para verificação independente.
