import {
  ParsedAtestadoSchema,
  type CourseSection,
  type ParsedAtestado,
  type ScheduleSlot,
  type Weekday,
} from './types';

export const DEFAULT_BLOCO_URL = 'https://facilita.dev/bloco';

export interface PdfTextItemLike {
  str?: string;
  transform?: number[];
  width?: number;
}

interface PdfToken {
  x: number;
  y: number;
  width: number;
  raw: string;
  text: string;
}

/**
 * Agrupa itens de texto do pdfjs-dist em linhas por proximidade de coordenada Y
 * (evitando que diferenças de 0.2 pt entre colunas cruzem fronteiras de arredondamento)
 * e concatena tokens colados (ex.: acentos separados "C" + "Á" + "LCULO").
 */
export function assemblePdfPageLines(
  items: readonly PdfTextItemLike[],
  yTolerance: number = 3.0,
  spaceGapThreshold: number = 1.0
): string {
  const tokens: PdfToken[] = [];
  for (const item of items) {
    if (!item.str || item.str.trim().length === 0) continue;
    tokens.push({
      x: item.transform?.[4] ?? 0,
      y: item.transform?.[5] ?? 0,
      width: item.width ?? 0,
      raw: item.str,
      text: item.str.trim(),
    });
  }

  tokens.sort((a, b) => b.y - a.y || a.x - b.x);

  const rows: Array<{ anchorY: number; tokens: PdfToken[] }> = [];
  for (const token of tokens) {
    const current = rows[rows.length - 1];
    if (current && Math.abs(token.y - current.anchorY) <= yTolerance) {
      current.tokens.push(token);
    } else {
      rows.push({ anchorY: token.y, tokens: [token] });
    }
  }

  return rows
    .map((row) => {
      const sorted = row.tokens.sort((a, b) => a.x - b.x);
      let line = sorted[0].text;
      for (let i = 1; i < sorted.length; i += 1) {
        const prev = sorted[i - 1];
        const curr = sorted[i];
        const gap = curr.x - (prev.x + prev.width);
        const needsSpace =
          prev.width <= 0 ||
          gap > spaceGapThreshold ||
          /\s$/.test(prev.raw) ||
          /^\s/.test(curr.raw);
        line += needsSpace ? ` ${curr.text}` : curr.text;
      }
      return line;
    })
    .join('\n');
}

const WEEKDAY_MAP: Record<string, Weekday> = {
  SEG: 2,
  TER: 3,
  QUA: 4,
  QUI: 5,
  SEX: 6,
  SAB: 7,
  SÁB: 7,
};

const WEEKDAY_ABBR_BY_NUM: Record<Weekday, string> = {
  2: 'SEG',
  3: 'TER',
  4: 'QUA',
  5: 'QUI',
  6: 'SEX',
  7: 'SAB',
};

const SEMESTER_REGEX =
  /(?:Per[ií]odo(?:\s+Letivo)?|Ano\/Per[ií]odo)\s*:?\s*(20\d{2}\.[12])|\b(20\d{2}\.[12])\b/i;
const CITY_REGEX =
  /Cidade:\s*([A-ZÀ-Ú][A-ZÀ-Ú\s-]{1,40}?)(?=\s+(?:Forma[çc][ãa]o|Turmas|N[ií]vel|V[ií]nculo)|$)/i;
const COURSE_START_REGEX = /^([A-Z]{2,5}\d{3,5})\s*[-–—]\s*(.+)$/;
const WEEKDAY_TIME_REGEX =
  /\b(SEG|TER|QUA|QUI|SEX|S[AÁ]B)\s+(\d{2}:\d{2})\s*[-–—a]\s*(\d{2}:\d{2})\b/gi;
const LOCAL_REGEX =
  /Local:\s*(.+?)(?=\s+(?:SEG|TER|QUA|QUI|SEX|S[AÁ]B)\s+\d{2}:\d{2}|\s+Ano\/Per|\s+Turma:|\s+Dura[çc][ãa]o|\s+MATRICULAD|\s+\(\d{2}\/\d{2}\/\d{4}|$)/i;
const TURMA_REGEX = /Turma:\s*([A-Z0-9]{1,6})\b/i;
const BLOCK_REGEX = /\b(?:BLOCO|BL\.?|B\.)\s*([0-9]{2,4}[A-Z]?)\b/i;
const DATE_RANGE_REGEX =
  /\((\d{2})\/(\d{2})\/(\d{4})\s*(?:a|-|–|—)\s*(\d{2})\/(\d{2})\/(\d{4})\)/i;
const STATUS_REGEX = /\b(MATRICULAD[OA])\b/i;
const FOOTER_STOP_REGEX =
  /^(?:Ap[óo]s\s+os\s+per[ií]odos\s+de\s+ajustes|ATEN[ÇC][ÃA]O\b|Para\s+verificar\s+a\s+autenticidade|SIGAA\s*\||Observa[çc][õo]es|Total\s+de\s+Componentes|C[óo]digo\s+de\s+Verifica[çc][ãa]o|Emitido\s+em)/i;
const METADATA_LINE_REGEX = /^(?:Tipo:|Local:|Ano\/Per|Turma:|Dura[çc][ãa]o)/i;
const RIGHT_COL_SUFFIX_REGEX =
  /\s*(?:\bMATRICULAD[OA]\b|\b(?:SEG|TER|QUA|QUI|SEX|S[AÁ]B)\s+\d{2}:\d{2}\s*[-–—a]\s*\d{2}:\d{2}|\(\d{2}\/\d{2}\/\d{4}\s*(?:a|-|–|—)\s*\d{2}\/\d{2}\/\d{4}\)).*$/i;

function cleanLine(line: string): string {
  return line.replace(/\s+/g, ' ').trim();
}

function toMinutes(hhmm: string): number {
  const [h, m] = hhmm.split(':').map(Number);
  return h * 60 + m;
}

function brDateToIso(day: string, month: string, year: string): string {
  return `${year}-${month}-${day}`;
}

/**
 * Extrai horários por extenso do Atestado de Matrícula da UFC
 * (ex.: "SEG 14:00-16:00", "TER 16:00-18:00", "QUA 14:00-16:00").
 */
export function parseWeekdayTimeSlots(text: string): ScheduleSlot[] {
  const seen = new Set<string>();
  const slots: ScheduleSlot[] = [];
  const regex = new RegExp(WEEKDAY_TIME_REGEX.source, 'gi');

  for (const match of text.matchAll(regex)) {
    const abbr = match[1].toUpperCase();
    const weekday = WEEKDAY_MAP[abbr];
    const startTime = match[2];
    const endTime = match[3];
    if (!weekday) continue;

    const startMin = toMinutes(startTime);
    const endMin = toMinutes(endTime);
    if (endMin <= startMin) continue;

    const key = `${weekday}-${startTime}-${endTime}`;
    if (seen.has(key)) continue;
    seen.add(key);

    slots.push({
      weekday,
      startTime,
      endTime,
      durationMinutes: endMin - startMin,
    });
  }

  return slots.sort((a, b) => {
    if (a.weekday !== b.weekday) return a.weekday - b.weekday;
    return toMinutes(a.startTime) - toMinutes(b.startTime);
  });
}

function formatScheduleSummary(slots: ScheduleSlot[]): string {
  return slots
    .map((slot) => `${WEEKDAY_ABBR_BY_NUM[slot.weekday]} ${slot.startTime}-${slot.endTime}`)
    .join(' · ');
}

/**
 * Extrai o identificador de bloco (ex.: "919", "924", "705A") mesmo quando
 * o bloco vem depois da sala (ex.: "Sala 1067 - Bloco 924").
 */
export function extractBlockNumber(location: string | undefined): string | null {
  if (!location) return null;
  const match = location.match(BLOCK_REGEX);
  return match ? match[1].toUpperCase() : null;
}

export function buildBlocoUrl(blockNumber: string, baseUrl: string = DEFAULT_BLOCO_URL): string {
  const trimmed = baseUrl.trim();
  let resolved = DEFAULT_BLOCO_URL;

  if (trimmed) {
    try {
      resolved = /^https?:\/\//i.test(trimmed)
        ? new URL(trimmed).toString()
        : new URL(trimmed.startsWith('/') ? trimmed : `/${trimmed}`, DEFAULT_BLOCO_URL).toString();
    } catch {
      resolved = DEFAULT_BLOCO_URL;
    }
  }

  const cleanBase = resolved.replace(/\/+$/, '');
  return `${cleanBase}/?q=${encodeURIComponent(blockNumber)}`;
}

function extractSemesterId(text: string): string | null {
  const match = text.match(SEMESTER_REGEX);
  return match ? (match[1] ?? match[2] ?? null) : null;
}

function extractCity(text: string): string | null {
  for (const rawLine of text.split(/\r?\n/)) {
    const line = cleanLine(rawLine);
    const match = line.match(CITY_REGEX);
    if (match?.[1]) {
      return match[1].trim().toUpperCase();
    }
  }
  return null;
}

function stripRightColumns(line: string): string {
  return line.replace(RIGHT_COL_SUFFIX_REGEX, '').trim();
}

function parseCourseBlock(
  lines: string[],
  code: string,
  firstLineRest: string,
  colorIndex: number,
  blocoBaseUrl: string
): CourseSection | null {
  const joined = lines.join('\n');
  const slots = parseWeekdayTimeSlots(joined);
  if (slots.length === 0) {
    return null;
  }

  const name = stripRightColumns(firstLineRest).replace(/\s*[-–—]\s*$/, '').trim() || code;

  // Docente costuma aparecer na linha seguinte ao código + nome
  let professor: string | undefined;
  if (lines[1]) {
    const candidate = stripRightColumns(lines[1]);
    if (
      candidate.length >= 3 &&
      !METADATA_LINE_REGEX.test(candidate) &&
      !STATUS_REGEX.test(candidate) &&
      !/^\d{2}:\d{2}/.test(candidate)
    ) {
      professor = candidate;
    }
  }

  // Local ("Bloco 919 - Sala 05" ou "Sala 1067 - Bloco 924")
  let location: string | undefined;
  for (const line of lines) {
    const match = line.match(LOCAL_REGEX);
    if (match?.[1]) {
      location = match[1].replace(/\s*[-–—]\s*$/, '').trim();
      break;
    }
  }

  const classMatch = joined.match(TURMA_REGEX);
  const classCode = classMatch?.[1]?.toUpperCase();

  const statusMatch = joined.match(STATUS_REGEX);
  const status = statusMatch?.[1]?.toUpperCase();

  const dateRangeMatch = joined.match(DATE_RANGE_REGEX);
  const startDate = dateRangeMatch
    ? brDateToIso(dateRangeMatch[1], dateRangeMatch[2], dateRangeMatch[3])
    : undefined;
  const endDate = dateRangeMatch
    ? brDateToIso(dateRangeMatch[4], dateRangeMatch[5], dateRangeMatch[6])
    : undefined;

  const blockNumber = extractBlockNumber(location);
  const blocoUrl = blockNumber ? buildBlocoUrl(blockNumber, blocoBaseUrl) : null;

  return {
    code,
    name,
    professor,
    classCode,
    status,
    startDate,
    endDate,
    scheduleRaw: formatScheduleSummary(slots),
    slots,
    location,
    blockNumber,
    blocoUrl,
    colorIndex: colorIndex % 6,
  };
}

/**
 * Extrai semestre, cidade, janela de datas e disciplinas matriculadas a partir
 * do texto do PDF do Atestado de Matrícula real da UFC (colunas mescladas por Y
 * ou stream coluna-a-coluna).
 */
export function parseAtestadoText(
  text: string,
  options: { blocoBaseUrl?: string } = {}
): ParsedAtestado {
  const blocoBaseUrl = options.blocoBaseUrl ?? DEFAULT_BLOCO_URL;
  const rawLines = text
    .split(/\r?\n/)
    .map(cleanLine)
    .filter((line) => line.length > 0);

  if (rawLines.length === 0) {
    throw new Error(
      'Não encontramos texto legível neste PDF. Baixe o PDF original do Atestado de Matrícula no SIGAA (não escaneado como foto).'
    );
  }

  const semesterId = extractSemesterId(text);
  const city = extractCity(text);

  const courseStarts: Array<{ index: number; code: string; rest: string }> = [];
  for (let i = 0; i < rawLines.length; i += 1) {
    const line = rawLines[i];
    if (courseStarts.length > 0 && FOOTER_STOP_REGEX.test(line)) {
      break;
    }
    const match = line.match(COURSE_START_REGEX);
    if (!match) continue;
    courseStarts.push({ index: i, code: match[1].toUpperCase(), rest: match[2] });
  }

  const courses: CourseSection[] = [];
  const seenKeys = new Set<string>();

  for (let i = 0; i < courseStarts.length; i += 1) {
    const start = courseStarts[i];
    const nextStartIndex =
      i + 1 < courseStarts.length ? courseStarts[i + 1].index : rawLines.length;

    const blockLines: string[] = [];
    for (let lineIdx = start.index; lineIdx < nextStartIndex; lineIdx += 1) {
      const candidate = rawLines[lineIdx];
      if (FOOTER_STOP_REGEX.test(candidate)) break;
      blockLines.push(candidate);
      if (blockLines.length >= 12) break;
    }

    const parsed = parseCourseBlock(
      blockLines,
      start.code,
      start.rest,
      courses.length,
      blocoBaseUrl
    );
    if (!parsed) continue;

    const uniqueKey = `${parsed.code}-${parsed.classCode ?? ''}-${parsed.scheduleRaw}`;
    if (seenKeys.has(uniqueKey)) continue;
    seenKeys.add(uniqueKey);

    courses.push(parsed);
  }

  if (courses.length === 0) {
    throw new Error(
      'Não reconhecemos disciplinas com horário neste PDF. Confira se o arquivo é o Atestado de Matrícula do SIGAA da UFC.'
    );
  }

  const startDates = courses
    .map((c) => c.startDate)
    .filter((d): d is string => Boolean(d))
    .sort();
  const endDates = courses
    .map((c) => c.endDate)
    .filter((d): d is string => Boolean(d))
    .sort();

  return ParsedAtestadoSchema.parse({
    semesterId,
    city,
    startDate: startDates[0] ?? null,
    endDate: endDates[endDates.length - 1] ?? null,
    courses,
  });
}
