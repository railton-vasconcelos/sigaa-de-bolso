## O que mudou
<!-- Resuma em 1–3 bullets o objetivo deste PR. -->
- 

## Tipo de mudança
- [ ] `feat` (nova funcionalidade)
- [ ] `fix` (correção de bug)
- [ ] `style` (visual/tokens/CSS)
- [ ] `refactor` (melhoria interna sem mudar comportamento)
- [ ] `test` (testes)
- [ ] `docs` (documentação)
- [ ] `chore` (config/build/deps)

## Checklist de qualidade
- [ ] `cd web && npm run typecheck` passou
- [ ] `cd web && npm test` passou
- [ ] `cd web && npm run build` passou
- [ ] Segue tokens `02. Instrumento` (Dark Mode First + Light Mode fosco, sem hex solto em CSS de feature)
- [ ] Testado no mobile (alvos de toque `>= 44px`, sem quebra de layout)
- [ ] Zero telemetria, zero coleta de credenciais e nenhum novo domínio externo não documentado em `SECURITY.md`
- [ ] Sem segredos/credenciais no diff (`.env.example` atualizado se criou env nova)
- [ ] `README.md` / `docs/PLAN.md` atualizados (quando aplicável)

## Evidências visuais (se mudou UI)
<!-- Anexe print em Dark Mode e Light Mode fosco. -->
