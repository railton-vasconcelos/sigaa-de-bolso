import { useCallback, useMemo, useState } from 'react';
import { parseAtestadoText } from '../lib/atestado-parser';
import {
  buildRecurringEvents,
  getActiveHolidaysInWindow,
  getSemesterCalendar,
} from '../lib/calendar-builder';
import type { ParsedAtestado, SemesterCalendar } from '../lib/types';

export type ImportStatus = 'idle' | 'loading' | 'error' | 'ready';

interface TextItemLike {
  str?: string;
  transform?: number[];
}

async function extractTextFromPdfFile(file: File): Promise<string> {
  const pdfjs = await import('pdfjs-dist');
  pdfjs.GlobalWorkerOptions.workerSrc = new URL(
    'pdfjs-dist/build/pdf.worker.min.mjs',
    import.meta.url
  ).toString();

  const bytes = new Uint8Array(await file.arrayBuffer());
  const loadingTask = pdfjs.getDocument({ data: bytes });
  const pdf = await loadingTask.promise;

  const pageTexts: string[] = [];

  for (let pageNum = 1; pageNum <= pdf.numPages; pageNum += 1) {
    const page = await pdf.getPage(pageNum);
    const content = await page.getTextContent();

    const rows = new Map<number, Array<{ x: number; text: string }>>();
    for (const rawItem of content.items) {
      const item = rawItem as TextItemLike;
      if (!item.str || !item.str.trim()) continue;

      const x = item.transform?.[4] ?? 0;
      const y = Math.round((item.transform?.[5] ?? 0) / 2.5) * 2.5;
      const row = rows.get(y) ?? [];
      row.push({ x, text: item.str.trim() });
      rows.set(y, row);
    }

    const sortedRows = [...rows.entries()]
      .sort((a, b) => b[0] - a[0])
      .map(([, items]) =>
        items
          .sort((a, b) => a.x - b.x)
          .map((it) => it.text)
          .join(' ')
      );

    pageTexts.push(sortedRows.join('\n'));
  }

  return pageTexts.join('\n');
}

export function useAgendaImport() {
  const [status, setStatus] = useState<ImportStatus>('idle');
  const [error, setError] = useState<string | null>(null);
  const [fileName, setFileName] = useState<string | null>(null);
  const [parsed, setParsed] = useState<ParsedAtestado | null>(null);
  const [semesterOverride, setSemesterOverride] = useState<{
    startDate: string;
    endDate: string;
  } | null>(null);

  const blocoBaseUrl = import.meta.env.VITE_BLOCO_URL || 'https://facilita.dev/bloco';

  const importPdf = useCallback(
    async (file: File) => {
      if (!file.name.toLowerCase().endsWith('.pdf') && file.type !== 'application/pdf') {
        setStatus('error');
        setError('Envie apenas um arquivo .pdf do Atestado de Matrícula baixado no SIGAA.');
        return;
      }

      setStatus('loading');
      setError(null);
      setFileName(file.name);

      try {
        const text = await extractTextFromPdfFile(file);
        const result = parseAtestadoText(text, { blocoBaseUrl });
        const calendar = getSemesterCalendar(result.semesterId, {
          startDate: result.startDate,
          endDate: result.endDate,
          city: result.city,
        });

        setParsed(result);
        setSemesterOverride({
          startDate: calendar.startDate,
          endDate: calendar.endDate,
        });
        setStatus('ready');
      } catch (err) {
        setParsed(null);
        setSemesterOverride(null);
        setStatus('error');
        setError(
          err instanceof Error
            ? err.message
            : 'Não foi possível ler este PDF. Confira se é o Atestado de Matrícula original do SIGAA.'
        );
      }
    },
    [blocoBaseUrl]
  );

  const reset = useCallback(() => {
    setStatus('idle');
    setError(null);
    setFileName(null);
    setParsed(null);
    setSemesterOverride(null);
  }, []);

  const semester: SemesterCalendar | null = useMemo(() => {
    if (!parsed) return null;
    const base = getSemesterCalendar(parsed.semesterId, {
      startDate: parsed.startDate,
      endDate: parsed.endDate,
      city: parsed.city,
    });
    if (!semesterOverride) return base;
    return {
      ...base,
      startDate: semesterOverride.startDate,
      endDate: semesterOverride.endDate,
    };
  }, [parsed, semesterOverride]);

  const events = useMemo(() => {
    if (!parsed || !semester) return [];
    return buildRecurringEvents(parsed.courses, semester);
  }, [parsed, semester]);

  const activeHolidays = useMemo(() => {
    if (!semester) return [];
    return getActiveHolidaysInWindow(semester);
  }, [semester]);

  const updateDateRange = useCallback((field: 'startDate' | 'endDate', value: string) => {
    if (!value) return;
    setSemesterOverride((current) => {
      if (!current) return current;
      return { ...current, [field]: value };
    });
  }, []);

  return {
    status,
    error,
    fileName,
    parsed,
    semester,
    events,
    activeHolidays,
    importPdf,
    updateDateRange,
    reset,
  };
}
