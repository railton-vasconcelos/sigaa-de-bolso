import { describe, expect, it } from 'vitest';
import {
  assemblePdfPageLines,
  buildBlocoUrl,
  extractBlockNumber,
  parseAtestadoText,
  parseWeekdayTimeSlots,
} from '../src/features/agenda/lib/atestado-parser';

// Fixture A — 100% anonimizada, espelhando extração por linha Y (pdfjs-dist)
const SAMPLE_ATESTADO_MERGED_ROWS = `
Universidade Federal do Ceará
Sistema Integrado de Gestão de Atividades Acadêmicas
Emitido em 02/12/2026 14:09
ATESTADO DE MATRÍCULA
Período Letivo: 2026.2 Nível: GRADUAÇÃO
Matrícula: 000000 Vínculo: REGULAR
Nome: ESTUDANTE EXEMPLO DA SILVA
Curso: FÍSICA - LICENCIATURA - TN Cidade: FORTALEZA
Formação: LICENCIATURA
TURMAS MATRICULADAS: 3
Componentes Curriculares/Docentes Status Horário
CB0535 - CÁLCULO DIFERENCIAL E INTEGRAL II MATRICULADO SEG 14:00-16:00
PROF DOCENTE UM EXEMPLO QUA 14:00-16:00
Tipo: DISCIPLINA Local: Bloco 919 - Sala 05 SEX 14:00-16:00
Ano/Periodo: 2026.2 Turma: 08A (10/08/2026 - 11/12/2026)
Duração da Turma: (10/08/2026 a 11/12/2026)
CD0505 - FÍSICA I MATRICULADO SEG 16:00-18:00
PROF DOCENTE DOIS EXEMPLO QUA 16:00-18:00
Tipo: DISCIPLINA Local: Sala 1067 - Bloco 924 SEX 16:00-18:00
Ano/Periodo: 2026.2 Turma: 01A (10/08/2026 - 11/12/2026)
Duração da Turma: (10/08/2026 a 11/12/2026)
CD0527 - INTRODUÇÃO À ASTROFÍSICA MATRICULADO TER 16:00-18:00
PROF DOCENTE TRES EXEMPLO QUI 16:00-18:00
Tipo: DISCIPLINA Local: Sala 1069 - Bloco 924 (10/08/2026 - 11/12/2026)
Ano/Periodo: 2026.2 Turma: 02A
Duração da Turma: (10/08/2026 a 11/12/2026)
Após os períodos de ajustes de matrículas, procure a coordenação do seu curso.
ATENÇÃO
Para verificar a autenticidade deste documento acesse http://www.si3.ufc.br/sigaa/documentos/ código 0000000000
SIGAA | Copyright © 2006-2026 - UFC
`;

// Fixture B — 100% anonimizada, espelhando extração coluna-a-coluna (stream/OCR)
const SAMPLE_ATESTADO_COLUMN_STREAM = `
Período Letivo: 2026.2
Cidade: FORTALEZA
Turmas Matriculadas: 3
Componentes Curriculares/Docentes Status Horário
CB0535 - CÁLCULO DIFERENCIAL E INTEGRAL II
PROF DOCENTE UM EXEMPLO
Tipo: DISCIPLINA Local: Bloco 919 - Sala 05
Ano/Periodo: 2026.2 Turma: 08A
Duração da Turma: (10/08/2026 a 11/12/2026)
MATRICULADO SEG 14:00-16:00
QUA 14:00-16:00
SEX 14:00-16:00
(10/08/2026 - 11/12/2026)
CD0505 - FÍSICA I
PROF DOCENTE DOIS EXEMPLO
Tipo: DISCIPLINA Local: Sala 1067 - Bloco 924
Ano/Periodo: 2026.2 Turma: 01A
Duração da Turma: (10/08/2026 a 11/12/2026)
MATRICULADO SEG 16:00-18:00
QUA 16:00-18:00
SEX 16:00-18:00
(10/08/2026 - 11/12/2026)
CD0527 - INTRODUÇÃO À ASTROFÍSICA
PROF DOCENTE TRES EXEMPLO
Tipo: DISCIPLINA Local: Sala 1069 - Bloco 924
Ano/Periodo: 2026.2 Turma: 02A
Duração da Turma: (10/08/2026 a 11/12/2026)
MATRICULADO TER 16:00-18:00
QUI 16:00-18:00
(10/08/2026 - 11/12/2026)
ATENÇÃO
SIGAA | Copyright © 2006-2026 - UFC
`;

describe('atestado-parser (formato real UFC)', () => {
  it('parseWeekdayTimeSlots decodifica horários por extenso e ignora inválidos', () => {
    const slots = parseWeekdayTimeSlots('SEX 14:00-16:00\nSEG 14:00-16:00\nQUA 14:00-16:00\nSEG 14:00-14:00\nSEG 14:00-16:00');
    expect(slots).toHaveLength(3);
    expect(slots.map((s) => s.weekday)).toEqual([2, 4, 6]);
    expect(slots[0]).toEqual({
      weekday: 2,
      startTime: '14:00',
      endTime: '16:00',
      durationMinutes: 120,
    });
  });

  it('extrai número do bloco antes ou depois da sala', () => {
    expect(extractBlockNumber('Bloco 919 - Sala 05')).toBe('919');
    expect(extractBlockNumber('Sala 1067 - Bloco 924')).toBe('924');
    expect(extractBlockNumber('B. 705A - Lab 01')).toBe('705A');
    expect(extractBlockNumber('Auditório Central')).toBeNull();
  });

  it('monta URL absoluta para o /bloco sem duplicar barras e normaliza caminhos relativos', () => {
    expect(buildBlocoUrl('919', 'https://facilita.dev/bloco/')).toBe(
      'https://facilita.dev/bloco/?q=919'
    );
    expect(buildBlocoUrl('919', '/bloco')).toBe('https://facilita.dev/bloco/?q=919');
    expect(buildBlocoUrl('919', '/bloco/')).toBe('https://facilita.dev/bloco/?q=919');
    expect(buildBlocoUrl('919', '')).toBe('https://facilita.dev/bloco/?q=919');
  });

  it('parseAtestadoText normaliza blocoBaseUrl relativa sem falhar no Zod', () => {
    const parsed = parseAtestadoText(SAMPLE_ATESTADO_MERGED_ROWS, { blocoBaseUrl: '/bloco' });
    expect(parsed.courses.map((c) => c.blocoUrl)).toEqual([
      'https://facilita.dev/bloco/?q=919',
      'https://facilita.dev/bloco/?q=924',
      'https://facilita.dev/bloco/?q=924',
    ]);
  });

  it.each([
    ['colunas mescladas por linha Y', SAMPLE_ATESTADO_MERGED_ROWS],
    ['stream coluna-a-coluna', SAMPLE_ATESTADO_COLUMN_STREAM],
  ])('extrai todos os campos corretamente no modo %s', (_label, fixture) => {
    const parsed = parseAtestadoText(fixture);

    expect(parsed.semesterId).toBe('2026.2');
    expect(parsed.city).toBe('FORTALEZA');
    expect(parsed.startDate).toBe('2026-08-10');
    expect(parsed.endDate).toBe('2026-12-11');
    expect(parsed.courses).toHaveLength(3);

    expect(parsed.courses[0]).toMatchObject({
      code: 'CB0535',
      name: 'CÁLCULO DIFERENCIAL E INTEGRAL II',
      professor: 'PROF DOCENTE UM EXEMPLO',
      classCode: '08A',
      status: 'MATRICULADO',
      startDate: '2026-08-10',
      endDate: '2026-12-11',
      location: 'Bloco 919 - Sala 05',
      blockNumber: '919',
      blocoUrl: 'https://facilita.dev/bloco/?q=919',
    });
    expect(parsed.courses[0].slots.map((s) => `${s.weekday}:${s.startTime}-${s.endTime}`)).toEqual([
      '2:14:00-16:00',
      '4:14:00-16:00',
      '6:14:00-16:00',
    ]);

    expect(parsed.courses[1]).toMatchObject({
      code: 'CD0505',
      name: 'FÍSICA I',
      professor: 'PROF DOCENTE DOIS EXEMPLO',
      classCode: '01A',
      location: 'Sala 1067 - Bloco 924',
      blockNumber: '924',
      blocoUrl: 'https://facilita.dev/bloco/?q=924',
    });
    expect(parsed.courses[1].slots.map((s) => `${s.weekday}:${s.startTime}-${s.endTime}`)).toEqual([
      '2:16:00-18:00',
      '4:16:00-18:00',
      '6:16:00-18:00',
    ]);

    expect(parsed.courses[2]).toMatchObject({
      code: 'CD0527',
      name: 'INTRODUÇÃO À ASTROFÍSICA',
      professor: 'PROF DOCENTE TRES EXEMPLO',
      classCode: '02A',
      location: 'Sala 1069 - Bloco 924',
      blockNumber: '924',
      blocoUrl: 'https://facilita.dev/bloco/?q=924',
    });
    expect(parsed.courses[2].slots.map((s) => `${s.weekday}:${s.startTime}-${s.endTime}`)).toEqual([
      '3:16:00-18:00',
      '5:16:00-18:00',
    ]);
  });

  it('assemblePdfPageLines agrupa colunas desalinhadas em Y e recompõe acentos separados', () => {
    const text = assemblePdfPageLines([
      // Linha com diferença de 0.2 pt cruzando múltiplo de 2.5 (488.8 vs 488.6 vs 487.8)
      { str: 'TER 16:00-18:00', transform: [1, 0, 0, 1, 444.7, 488.8], width: 50.6 },
      { str: 'CD0527 - INTRODU', transform: [1, 0, 0, 1, 66.1, 488.6], width: 71.3 },
      { str: 'ÇÃ', transform: [1, 0, 0, 1, 137.4, 488.6], width: 10.8 },
      { str: 'O', transform: [1, 0, 0, 1, 148.2, 488.6], width: 5.6 },
      { str: ' ', transform: [1, 0, 0, 1, 153.8, 488.6], width: 4.2 },
      { str: 'À', transform: [1, 0, 0, 1, 155.8, 488.6], width: 5.5 },
      { str: ' ', transform: [1, 0, 0, 1, 161.3, 488.6], width: 4.2 },
      { str: 'ASTROF', transform: [1, 0, 0, 1, 163.3, 488.6], width: 30.9 },
      { str: 'Í', transform: [1, 0, 0, 1, 194.3, 488.6], width: 2.4 },
      { str: 'SICA', transform: [1, 0, 0, 1, 196.6, 488.6], width: 18.3 },
      { str: 'MATRICULADO', transform: [1, 0, 0, 1, 338.6, 487.8], width: 55.5 },
      // Linha seguinte (9 pt abaixo)
      { str: 'QUI 16:00-18:00', transform: [1, 0, 0, 1, 445.3, 479.6], width: 50.6 },
      // Linha com gap > 1.0 entre Tipo: e DISCIPLINA
      { str: 'Tipo:', transform: [1, 0, 0, 1, 66.1, 470.6], width: 15.0 },
      { str: 'DISCIPLINA', transform: [1, 0, 0, 1, 82.7, 470.6], width: 34.4 },
      // Linha com acento separado em CB0535
      { str: 'CB0535 - C', transform: [1, 0, 0, 1, 66.1, 590.7], width: 41.9 },
      { str: 'Á', transform: [1, 0, 0, 1, 108.0, 590.7], width: 5.5 },
      { str: 'LCULO', transform: [1, 0, 0, 1, 113.5, 590.7], width: 25.0 },
    ]);

    expect(text.split('\n')).toEqual([
      'CB0535 - CÁLCULO',
      'CD0527 - INTRODUÇÃO À ASTROFÍSICA MATRICULADO TER 16:00-18:00',
      'QUI 16:00-18:00',
      'Tipo: DISCIPLINA',
    ]);
  });

  it('lança erro acionável para PDF sem texto ou sem disciplinas', () => {
    expect(() => parseAtestadoText('   ')).toThrow(/Não encontramos texto legível/i);
    expect(() => parseAtestadoText('Documento qualquer sem horário de aula')).toThrow(
      /Atestado de Matrícula/i
    );
  });
});
