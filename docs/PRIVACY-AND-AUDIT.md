# Guia de Privacidade e Auditoria — SIGAA de Bolso

Quer conferir por conta própria que o **SIGAA de Bolso** não envia seu PDF nem vigia sua conta? Faça os testes abaixo em 2 minutos.

---

## 1. Verificar o upload do PDF no navegador (DevTools)

1. Abra `facilita.dev/agenda/` (ou sua instância local).
2. Pressione `F12` e vá na aba **Network** (Rede).
3. Marque **Preserve log** e limpe o histórico.
4. Envie seu PDF do Atestado de Matrícula.
5. **Resultado esperado:**
   - **Nenhuma** requisição `POST` ou `PUT` sai do navegador.
   - Seu arquivo PDF é lido inteiramente em memória pelo worker local do `pdfjs-dist`.
   - Clicar em **"Baixar .ics"** ou **"Baixar papel de parede (PNG)"** também funciona até com a internet desligada (offline).

---

## 2. Verificar o escopo do Google Agenda

Ao clicar em **"Sincronizar com Google Agenda"**:

1. O script `https://accounts.google.com/gsi/client` é carregado sob demanda (apenas nesse clique).
2. A tela de consentimento do Google aparece com `prompt=select_account` para você escolher qual conta usar.
3. Confira o escopo declarado em [`web/src/features/agenda/lib/google-calendar.ts`](../web/src/features/agenda/lib/google-calendar.ts):
   ```ts
   https://www.googleapis.com/auth/calendar.app.created
   ```
   Esse escopo permite **apenas** criar e atualizar a agenda `UFC — <semestre>` criada pelo próprio app. Sua agenda pessoal (`primary`) e agendas de terceiros ficam inacessíveis.

Você pode revogar o acesso a qualquer momento em: <https://myaccount.google.com/permissions>.

---

## 3. Conferir domínios no código-fonte

Na pasta `web/src/`, você pode buscar por URLs externas para confirmar a lista documentada em [`SECURITY.md`](../SECURITY.md):

```bash
grep -rnE "https?://" web/src/
```

Os únicos endereços externos presentes devem ser:
- `https://www.ufc.br/calendario-universitario` (link informativo de fonte oficial)
- `https://facilita.dev` / `https://facilita.dev/bloco` (navegação dentro do ecossistema)
- `https://accounts.google.com/gsi/client` e `https://www.googleapis.com/calendar/v3` (sync Google Agenda sob demanda)
- `https://github.com/railton-vasconcelos/sigaa-de-bolso` (link para auditoria do código)

---

## 4. Auditoria do APK Android (Fase 2)

Quando o APK for publicado:
- O código-fonte ficará integralmente em `android/`.
- Os releases serão compilados por workflow público no GitHub Actions.
- Compare o hash SHA-256 do arquivo baixado com o publicado na release:
  ```bash
  sha256sum sigaa-de-bolso-*.apk
  ```
