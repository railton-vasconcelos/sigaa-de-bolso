import { parseSigaaScheduleExpression } from './sigaa-schedule';
import { ParsedAtestadoSchema, type CourseSection, type ParsedAtestado } from './types';

export const DEFAULT_BLOCO_URL = 'https://facilita.dev/bloco';

const SEMESTER_REGEX = /(?:Per[ií]odo(?:\s+Letivo)?|Semestre)\s*:?\s*(20\d{2}\.[12])|\b(20\d{2}\.[12])\b/i;
const COURSE_LINE_REGEX = /\b([A-Z]{2,5}\d{3,5})\b/;
const SCHEDULE_EXPR_REGEX = /\b[2-7]+[MTN][1-6]+(?:\s+[2-7]+[MTN][1-6]+)*\b/gi;
const CLASS_CODE_REGEX = /\b(?:Turma\s*:?\s*|T\s*)([A-Z0-9]{2,4})\b/i;
const BLOCK_REGEX = /\b(?:BLOCO|BL\.?|B\.)\s*([0-9]{2,4}[A-Z]?)\b/i;
const LOCATION_HINT_REGEX = /\b(?:BLOCO|BL\.?|B\.|SALA|LAB(?:ORAT[ÓO]RIO)?|AUDIT[ÓO]RIO|ANFITEATRO)\b/i;
const FOOTER_STOP_REGEX = /^(?:Observa[çc][õo]es|Total\s+de\s+Componentes|Aten[çc][ãa]o|C[óo]digo\s+de\s+Verifica[çc][ãa]o|Emitido\s+em)\b/i;

/**
 * Extrai o identificador de bloco (ex.: "710", "705A") a partir do texto do local da turma.
 */
export function extractBlockNumber(location: string | undefined): string | null {
  if (!location) return null;
  const match = location.match(BLOCK_REGEX);
  return match ? match[1].toUpperCase() : null;
}

export function buildBlocoUrl(blockNumber: string, baseUrl: string = DEFAULT_BLOCO_URL): string {
  const cleanBase = baseUrl.replace(/\/+$/, '');
  return `${cleanBase}/?q=${encodeURIComponent(blockNumber)}`;
}

function cleanLine(line: string): string {
  return line.replace(/\s+/g, ' ').trim();
}

function extractSemesterId(text: string): string | null {
  const match = text.match(SEMESTER_REGEX);
  return match ? (match[1] ?? match[2] ?? null) : null;
}

function stripNoise(value: string): string {
  return value
    .replace(/\bMATRICULAD[OA]\b/gi, '')
    .replace(/\b(?:\d{2,3}\s*h(?:oras?)?)\b/gi, '')
    .replace(/[|•·\-–—]+/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

function parseCourseBlock(
  lines: string[],
  code: string,
  colorIndex: number,
  blocoBaseUrl: string
): CourseSection | null {
  const joined = lines.join(' ');
  const scheduleMatches = joined.match(SCHEDULE_EXPR_REGEX);
  if (!scheduleMatches || scheduleMatches.length === 0) {
    return null;
  }

  const scheduleRaw = scheduleMatches.map((m) => m.toUpperCase()).join(' ');
  const slots = parseSigaaScheduleExpression(scheduleRaw);
  if (slots.length === 0) {
    return null;
  }

  // Separa linha principal para extrair nome da disciplina
  const firstLine = lines[0] ?? '';
  const codePos = firstLine.indexOf(code);
  let nameCandidate = codePos >= 0 ? firstLine.slice(codePos + code.length) : firstLine;

  // Remove trecho de horário e turma caso estejam na mesma linha
  const firstScheduleMatch = nameCandidate.match(SCHEDULE_EXPR_REGEX);
  if (firstScheduleMatch && firstScheduleMatch[0]) {
    const idx = nameCandidate.indexOf(firstScheduleMatch[0]);
    if (idx >= 0) {
      nameCandidate = nameCandidate.slice(0, idx);
    }
  }

  // Remove eventual texto de local/sala caso venha antes do horário na mesma linha
  const locInline = nameCandidate.match(/\b(?:Bloco|BL\.?|Sala|Lab(?:orat[óo]rio)?|Audit[óo]rio)\b.*$/i);
  let locationCandidate: string | undefined;
  if (locInline && locInline[0]) {
    locationCandidate = locInline[0].trim();
    nameCandidate = nameCandidate.slice(0, locInline.index);
  }

  // Remove código de turma solto do final do nome
  nameCandidate = stripNoise(
    nameCandidate.replace(/\b(?:Turma\s*:?\s*)[A-Z0-9]{2,4}\b/gi, '')
  );

  // Se a linha do código tinha pouco texto, tenta a linha seguinte (comum em PDFs com quebra de coluna)
  if (nameCandidate.length < 3 && lines[1] && !SCHEDULE_EXPR_REGEX.test(lines[1])) {
    SCHEDULE_EXPR_REGEX.lastIndex = 0;
    nameCandidate = stripNoise(lines[1]);
  }
  SCHEDULE_EXPR_REGEX.lastIndex = 0;

  if (nameCandidate.length < 2) {
    nameCandidate = code;
  }

  // Procura turma
  const classMatch = joined.match(CLASS_CODE_REGEX);
  const classCode = classMatch ? classMatch[1].toUpperCase() : undefined;

  // Procura local (ex.: "Bloco 710 - Sala 201")
  if (!locationCandidate) {
    for (const line of lines) {
      if (LOCATION_HINT_REGEX.test(line)) {
        const cleaned = line
          .replace(SCHEDULE_EXPR_REGEX, '')
          .replace(COURSE_LINE_REGEX, '')
          .replace(/\bMATRICULAD[OA]\b/gi, '')
          .replace(/\s+/g, ' ')
          .trim();
        SCHEDULE_EXPR_REGEX.lastIndex = 0;
        const hintMatch = cleaned.match(/\b(?:Bloco|BL\.?|B\.|Sala|Lab(?:orat[óo]rio)?|Audit[óo]rio|Anfiteatro).*$/i);
        if (hintMatch && hintMatch[0]) {
          locationCandidate = hintMatch[0].replace(/[|•]+/g, ' ').trim();
          break;
        }
      }
    }
  }

  const blockNumber = extractBlockNumber(locationCandidate);
  const blocoUrl = blockNumber ? buildBlocoUrl(blockNumber, blocoBaseUrl) : null;

  return {
    code,
    name: nameCandidate,
    classCode,
    scheduleRaw,
    slots,
    location: locationCandidate,
    blockNumber,
    blocoUrl,
    colorIndex: colorIndex % 6,
  };
}

/**
 * Extrai semestre e disciplinas matriculadas a partir do texto extraído do PDF
 * do Atestado de Matrícula do SIGAA/UFC.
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
  const courseStarts: Array<{ index: number; code: string }> = [];

  for (let i = 0; i < rawLines.length; i += 1) {
    const line = rawLines[i];
    if (FOOTER_STOP_REGEX.test(line)) {
      break;
    }
    const match = line.match(COURSE_LINE_REGEX);
    if (!match) continue;

    // Ignora códigos de verificação de rodapé ou linhas que são claramente matrícula numérica
    const code = match[1].toUpperCase();
    courseStarts.push({ index: i, code });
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
      if (blockLines.length >= 6) break;
    }

    const parsed = parseCourseBlock(blockLines, start.code, courses.length, blocoBaseUrl);
    if (!parsed) continue;

    const uniqueKey = `${parsed.code}-${parsed.scheduleRaw}`;
    if (seenKeys.has(uniqueKey)) continue;
    seenKeys.add(uniqueKey);

    courses.push(parsed);
  }

  if (courses.length === 0) {
    throw new Error(
      'Não reconhecemos disciplinas com horário neste PDF. Confira se o arquivo é o Atestado de Matrícula do SIGAA da UFC.'
    );
  }

  return ParsedAtestadoSchema.parse({
    semesterId,
    courses,
  });
}
