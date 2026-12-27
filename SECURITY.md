# Política de Segurança e Privacidade — SIGAA de Bolso

O **SIGAA de Bolso** foi projetado para ser auditável por qualquer pessoa. Este documento lista exatamente o que o aplicativo acessa, armazena e envia pela rede.

---

## 1. Garantias Verificáveis

- **Zero backend próprio:** não existe servidor mantido pelo projeto recebendo PDFs, senhas, matrículas, notas ou horários.
- **Zero senha na Web:** a versão Web (`facilita.dev/agenda`) nunca pede login ou senha do SIGAA. O processamento do PDF do Atestado de Matrícula acontece em memória no navegador (`pdfjs-dist`).
- **Zero telemetria:** não há Google Analytics, PostHog, Sentry, pixels ou envio silencioso de erros.
- **Persistência local mínima:** na Web, apenas a preferência visual de tema (`facilita-theme-mode`: `dark` ou `light`) é salva no `localStorage`.
- **Escopo restrito no Google Calendar:** solicita apenas `https://www.googleapis.com/auth/calendar.app.created`, impedindo o app de ler ou alterar sua agenda pessoal.

---

## 2. Inventário Completo de Domínios Externos

Qualquer domínio fora desta lista não deve ser contatado pelo aplicativo.

### Web (`facilita.dev/agenda`)
| Domínio | Quando é contatado | Finalidade |
| --- | --- | --- |
| `fonts.googleapis.com` / `fonts.gstatic.com` | Ao carregar a página | Fontes `IBM Plex Sans` e `IBM Plex Mono` |
| `accounts.google.com` | **Somente** se clicar em *"Sincronizar com Google Agenda"* | Script oficial Google Identity Services (`gsi/client`) e fluxo OAuth `select_account` |
| `www.googleapis.com` | **Somente** após autorização OAuth | Google Calendar API v3 para criar/atualizar a agenda `UFC — <semestre>` |

> Nenhum domínio recebe o arquivo PDF do Atestado de Matrícula.

### Android APK (Fase 2 — planejado)
| Domínio | Quando é contatado | Finalidade |
| --- | --- | --- |
| `si3.ufc.br` | Login manual e sync periódico em background (`WorkManager`) | Leitura direta de turmas, informações, participantes, faltas, notas e links pelo próprio aparelho |
| `facilita.dev` | Opcional (`GET /agenda/calendario-ufc.json`) | Somente leitura de JSON estático público com feriados e recessos oficiais da UFC (zero dados enviados) |
| `accounts.google.com` / `www.googleapis.com` | **Opcional**, se o usuário ativar sync com Google Agenda | Mesma integração de calendário dedicado |

No Android, as credenciais serão armazenadas exclusivamente no armazenamento criptografado local (**Jetpack DataStore + Google Tink / Android Keystore**).

---

## 3. Compromisso de Builds do APK (Fase 2)

Quando o APK entrar em produção:
- Todo binário oficial será compilado diretamente por **GitHub Actions** a partir de código público taggeado neste repositório.
- Cada release publicará o **checksum SHA-256** do APK gerado para conferência independente.
- Apenas permissões estritamente necessárias serão declaradas (`INTERNET` e notificações locais opcionais).

---

## 4. Como Reportar Vulnerabilidades

Se encontrar qualquer falha de segurança, exposição indevida ou comportamento divergente deste documento:

1. **Não publique** detalhes exploráveis em issue pública se houver risco a usuários.
2. Utilize o recurso de **Private Vulnerability Reporting** (Security Advisories) do repositório no GitHub (`railton-vasconcelos/sigaa-de-bolso`), ou abra contato direto com o mantenedor pelo perfil GitHub `railton-vasconcelos`.
3. Relatórios confirmados serão corrigidos com prioridade e creditados (se desejado).
