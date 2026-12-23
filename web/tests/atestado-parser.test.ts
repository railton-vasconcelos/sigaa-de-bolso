import { describe, expect, it } from 'vitest';
import {
  buildBlocoUrl,
  extractBlockNumber,
  parseAtestadoText,
} from '../src/features/agenda/lib/atestado-parser';

const SAMPLE_ATESTADO_TEXT = `
Universidade Federal do Ceará
SIGAA - Sistema Integrado de Gestão de Atividades Acadêmicas
ATESTADO DE MATRÍCULA
Período Letivo: 2026.2

Código Componente Curricular Turma Horário Local Situação
CK0226 ESTRUTURA DE DADOS 01 24M12 Bloco 910 - Sala 02 MATRICULADO
CK0201 CÁLCULO I 02 35T12
Bloco 710 - Sala 201
MATRICULADO
QXD0010 ENGENHARIA DE SOFTWARE 01 6N12 Auditório Central MATRICULADO

Total de Componentes: 3
Código de Verificação: ABC123DEF456
`;

describe('atestado-parser', () => {
  it('extrai número do bloco em formatos comuns da UFC', () => {
    expect(extractBlockNumber('Bloco 710 - Sala 201')).toBe('710');
    expect(extractBlockNumber('BL. 910')).toBe('910');
    expect(extractBlockNumber('B. 705A - Lab 01')).toBe('705A');
    expect(extractBlockNumber('Auditório Central')).toBeNull();
  });

  it('monta URL para o /bloco sem duplicar barras', () => {
    expect(buildBlocoUrl('710', 'https://facilita.dev/bloco/')).toBe(
      'https://facilita.dev/bloco/?q=710'
    );
  });

  it('extrai semestre, disciplinas, horários e links do /bloco de um atestado', () => {
    const parsed = parseAtestadoText(SAMPLE_ATESTADO_TEXT);
    expect(parsed.semesterId).toBe('2026.2');
    expect(parsed.courses).toHaveLength(3);

    expect(parsed.courses[0]).toMatchObject({
      code: 'CK0226',
      scheduleRaw: '24M12',
      blockNumber: '910',
      blocoUrl: 'https://facilita.dev/bloco/?q=910',
    });
    expect(parsed.courses[0].slots).toHaveLength(2);

    expect(parsed.courses[1]).toMatchObject({
      code: 'CK0201',
      scheduleRaw: '35T12',
      blockNumber: '710',
      blocoUrl: 'https://facilita.dev/bloco/?q=710',
    });

    expect(parsed.courses[2]).toMatchObject({
      code: 'QXD0010',
      scheduleRaw: '6N12',
      blockNumber: null,
      blocoUrl: null,
    });
  });

  it('lança erro acionável para PDF sem texto ou sem disciplinas', () => {
    expect(() => parseAtestadoText('   ')).toThrow(/Não encontramos texto legível/i);
    expect(() => parseAtestadoText('Documento qualquer sem horário de aula')).toThrow(
      /Atestado de Matrícula/i
    );
  });
});
