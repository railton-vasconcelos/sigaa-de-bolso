import { useState } from 'react';
import {
  AlertCircle,
  ArrowLeft,
  Calendar,
  CheckCircle2,
  Download,
  ExternalLink,
  Image as ImageIcon,
  Loader2,
  MapPin,
  ShieldCheck,
  Smartphone,
} from 'lucide-react';
import { FacilitaLogo, ThemeToggle } from '../../components/BrandMark';
import type { ThemeMode } from '../../lib/theme';
import { PdfDropzone } from './components/PdfDropzone';
import { useAgendaImport } from './hooks/useAgendaImport';
import {
  requestGoogleAccessToken,
  syncEventsToGoogleCalendar,
  type CalendarSyncResult,
} from './lib/google-calendar';
import { renderScheduleWallpaperDataUrl } from './lib/grade-png';
import { buildIcsContent } from './lib/ics';
import { WEEKDAY_SHORT, type Weekday } from './lib/types';

interface AgendaPageProps {
  mode: ThemeMode;
  onToggleMode: () => void;
}

const HUB_URL = import.meta.env.VITE_HUB_URL || 'https://facilita.dev';
const GOOGLE_CLIENT_ID = import.meta.env.VITE_GOOGLE_CLIENT_ID || '';
const REPO_URL = 'https://github.com/railton-vasconcelos/sigaa-de-bolso';

type SyncState =
  | { kind: 'idle' }
  | { kind: 'loading' }
  | { kind: 'ok'; result: CalendarSyncResult }
  | { kind: 'error'; message: string };

function triggerDownload(href: string, filename: string): void {
  const link = document.createElement('a');
  link.href = href;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
}

function formatShortDateBr(isoDate: string): string {
  const [, month, day] = isoDate.split('-');
  return `${day}/${month}`;
}

export function AgendaPage({ mode, onToggleMode }: AgendaPageProps) {
  const {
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
  } = useAgendaImport();

  const [syncState, setSyncState] = useState<SyncState>({ kind: 'idle' });
  const [pngFeedback, setPngFeedback] = useState<string | null>(null);

  const hasSaturday = parsed?.courses.some((c) => c.slots.some((s) => s.weekday === 7)) ?? false;
  const visibleDays: Weekday[] = hasSaturday ? [2, 3, 4, 5, 6, 7] : [2, 3, 4, 5, 6];

  const handleDownloadIcs = () => {
    if (!semester || events.length === 0) return;
    const ics = buildIcsContent(events, semester);
    const blob = new Blob([ics], { type: 'text/calendar;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    triggerDownload(url, `ufc-${semester.id}.ics`);
    window.setTimeout(() => URL.revokeObjectURL(url), 1000);
  };

  const handleDownloadWallpaper = () => {
    if (!parsed || !semester) return;
    try {
      const dataUrl = renderScheduleWallpaperDataUrl(parsed.courses, semester.id, mode);
      triggerDownload(dataUrl, `grade-ufc-${semester.id}-${mode}.png`);
      setPngFeedback(`Papel de parede salvo no tema ${mode === 'dark' ? 'escuro' : 'claro suave'}.`);
      window.setTimeout(() => setPngFeedback(null), 4000);
    } catch {
      setPngFeedback('Não foi possível gerar a imagem neste navegador.');
    }
  };

  const handleSyncGoogle = async () => {
    if (!semester || events.length === 0) return;
    if (!GOOGLE_CLIENT_ID) {
      setSyncState({
        kind: 'error',
        message:
          'A sincronização direta com Google Agenda ainda não está configurada neste ambiente (VITE_GOOGLE_CLIENT_ID vazio). Use o botão "Baixar .ics" para importar agora mesmo.',
      });
      return;
    }

    setSyncState({ kind: 'loading' });
    try {
      const accessToken = await requestGoogleAccessToken(GOOGLE_CLIENT_ID);
      const result = await syncEventsToGoogleCalendar(accessToken, semester, events);
      setSyncState({ kind: 'ok', result });
    } catch (err) {
      setSyncState({
        kind: 'error',
        message:
          err instanceof Error
            ? err.message
            : 'Falha ao sincronizar com o Google Agenda. Você ainda pode baixar o arquivo .ics.',
      });
    }
  };

  const handleReset = () => {
    reset();
    setSyncState({ kind: 'idle' });
    setPngFeedback(null);
  };

  return (
    <>
      <header className="topbar">
        <div className="topbar-inner">
          <a href={HUB_URL} className="topbar-back" aria-label="Voltar para o hub Facilita">
            <ArrowLeft size={16} aria-hidden="true" />
            <FacilitaLogo size="sm" />
          </a>

          <div className="topbar-actions">
            <ThemeToggle mode={mode} onToggle={onToggleMode} />
          </div>
        </div>
      </header>

      <main className="page-shell">
        <header className="tool-header">
          <div className="tool-header-top">
            <h1 className="tool-title">SIGAA de Bolso</h1>
            <span className="badge badge-ok">
              <ShieldCheck size={14} aria-hidden="true" />
              100% no navegador
            </span>
          </div>
          <p className="tool-subtitle">
            Envie o PDF do Atestado de Matrícula da UFC para sincronizar suas aulas no Google Agenda
            (com corte automático de feriados e link para o bloco), baixar <code className="mono">.ics</code> ou gerar o papel de parede da semana.
          </p>
        </header>

        <PdfDropzone
          status={status}
          error={error}
          fileName={fileName}
          onSelectFile={importPdf}
          onReset={handleReset}
        />

        {status === 'ready' && parsed && semester && (
          <>
            <section className="panel" aria-label="Configuração do semestre e exportação">
              <div className="summary-row">
                <div className="summary-stats">
                  <span className="badge badge-accent tabular-nums">
                    Semestre {semester.id}
                  </span>
                  {parsed.startDate && parsed.endDate && (
                    <span className="badge badge-ok">
                      Datas lidas do Atestado
                    </span>
                  )}
                  <span className="badge tabular-nums">
                    {parsed.courses.length} disciplinas · {events.length} encontros semanais
                  </span>
                  <span className="badge tabular-nums">
                    {activeHolidays.length} feriados/recessos cortados
                  </span>
                </div>

                <div className="date-controls">
                  <div className="field">
                    <label htmlFor="semester-start">Início das aulas</label>
                    <input
                      id="semester-start"
                      type="date"
                      value={semester.startDate}
                      onChange={(e) => updateDateRange('startDate', e.target.value)}
                    />
                  </div>
                  <div className="field">
                    <label htmlFor="semester-end">Fim das aulas</label>
                    <input
                      id="semester-end"
                      type="date"
                      value={semester.endDate}
                      onChange={(e) => updateDateRange('endDate', e.target.value)}
                    />
                  </div>
                </div>
              </div>

              {!semester.verified && (
                <div className="status-banner is-warn">
                  <AlertCircle size={16} aria-hidden="true" />
                  <span>
                    Confira as datas de início e fim acima com o{' '}
                    <a href={semester.sourceUrl} target="_blank" rel="noreferrer">
                      Calendário Universitário oficial da UFC
                    </a>{' '}
                    antes de sincronizar.
                  </span>
                </div>
              )}

              <div className="actions-bar">
                <button
                  type="button"
                  className="btn btn-primary"
                  onClick={handleSyncGoogle}
                  disabled={syncState.kind === 'loading'}
                  aria-busy={syncState.kind === 'loading'}
                >
                  {syncState.kind === 'loading' ? (
                    <Loader2 size={16} className="spin" aria-hidden="true" />
                  ) : (
                    <Calendar size={16} aria-hidden="true" />
                  )}
                  {syncState.kind === 'loading'
                    ? 'Sincronizando…'
                    : 'Sincronizar com Google Agenda'}
                </button>

                <button
                  type="button"
                  className="btn btn-secondary"
                  onClick={handleDownloadIcs}
                >
                  <Download size={16} aria-hidden="true" />
                  Baixar .ics
                </button>

                <button
                  type="button"
                  className="btn btn-secondary"
                  onClick={handleDownloadWallpaper}
                >
                  <ImageIcon size={16} aria-hidden="true" />
                  Baixar papel de parede (PNG)
                </button>
              </div>

              {syncState.kind === 'ok' && (
                <div className="status-banner is-ok" role="status">
                  <CheckCircle2 size={16} aria-hidden="true" />
                  <span>
                    Agenda <strong>{syncState.result.calendarName}</strong> atualizada na sua conta Google
                    {' '}(+{syncState.result.created} criadas, {syncState.result.updated} atualizadas,{' '}
                    {syncState.result.deleted} removidas).
                  </span>
                </div>
              )}

              {syncState.kind === 'error' && (
                <div className="status-banner is-error" role="alert">
                  <AlertCircle size={16} aria-hidden="true" />
                  <span>{syncState.message}</span>
                </div>
              )}

              {pngFeedback && (
                <div className="status-banner is-ok" role="status">
                  <CheckCircle2 size={16} aria-hidden="true" />
                  <span>{pngFeedback}</span>
                </div>
              )}

              {activeHolidays.length > 0 && (
                <ul className="holidays-list" aria-label="Feriados e recessos cortados automaticamente">
                  {activeHolidays.map((holiday) => (
                    <li key={holiday.date} className="holiday-chip tabular-nums">
                      <span className="mono">{formatShortDateBr(holiday.date)}</span>
                      <span>{holiday.name}</span>
                    </li>
                  ))}
                </ul>
              )}
            </section>

            <section aria-label="Grade semanal">
              <div className="section-heading">
                <h2>Grade da semana</h2>
                <span>Horário de Fortaleza (UTC-3)</span>
              </div>

              <div className="timetable-wrap">
                <div
                  className="timetable"
                  style={{
                    gridTemplateColumns: `repeat(${visibleDays.length}, minmax(140px, 1fr))`,
                  }}
                >
                  {visibleDays.map((day) => {
                    const dayItems = parsed.courses
                      .flatMap((course) =>
                        course.slots
                          .filter((slot) => slot.weekday === day)
                          .map((slot) => ({ course, slot }))
                      )
                      .sort((a, b) => a.slot.startTime.localeCompare(b.slot.startTime));

                    return (
                      <div key={day} className="timetable-day">
                        <div className="timetable-day-header">
                          <span>{WEEKDAY_SHORT[day]}</span>
                          <span className="mono">{dayItems.length}</span>
                        </div>
                        <div className="timetable-day-body">
                          {dayItems.length === 0 ? (
                            <span className="timetable-empty">Livre</span>
                          ) : (
                            dayItems.map(({ course, slot }) => (
                              <article
                                key={`${course.code}-${day}-${slot.startTime}`}
                                className={`slot-card slot-color-${course.colorIndex}`}
                              >
                                <span className="slot-time">
                                  {slot.startTime}–{slot.endTime}
                                </span>
                                <span className="slot-name">{course.name}</span>
                                <span className="slot-meta mono">{course.code}</span>
                                {course.location && (
                                  <span className="slot-meta">{course.location}</span>
                                )}
                                {course.blocoUrl && course.blockNumber && (
                                  <a
                                    href={course.blocoUrl}
                                    target="_blank"
                                    rel="noreferrer"
                                    className="slot-link"
                                  >
                                    <MapPin size={12} aria-hidden="true" />
                                    Bloco {course.blockNumber}
                                  </a>
                                )}
                              </article>
                            ))
                          )}
                        </div>
                      </div>
                    );
                  })}
                </div>
              </div>
            </section>

            <section aria-label="Disciplinas identificadas">
              <div className="section-heading">
                <h2>Disciplinas identificadas</h2>
                <span>Extraídas localmente do seu PDF</span>
              </div>

              <div className="course-grid">
                {parsed.courses.map((course) => (
                  <article
                    key={`${course.code}-${course.scheduleRaw}`}
                    className={`course-card slot-color-${course.colorIndex}`}
                  >
                    <div className="course-card-top">
                      <span className="course-code">
                        {course.code}
                        {course.classCode ? ` · T${course.classCode}` : ''}
                      </span>
                    </div>
                    <h3 className="course-name">{course.name}</h3>
                    {course.professor && (
                      <div className="course-detail">
                        <span>{course.professor}</span>
                      </div>
                    )}
                    <div className="course-detail">
                      <Calendar size={14} aria-hidden="true" />
                      <span className="mono" style={{ fontSize: '0.78rem' }}>
                        {course.scheduleRaw}
                      </span>
                    </div>
                    {course.location && (
                      <div className="course-detail">
                        <MapPin size={14} aria-hidden="true" />
                        <span>{course.location}</span>
                      </div>
                    )}
                    {course.blocoUrl && course.blockNumber && (
                      <div>
                        <a
                          href={course.blocoUrl}
                          target="_blank"
                          rel="noreferrer"
                          className="slot-link"
                        >
                          Ver bloco {course.blockNumber} no mapa
                          <ExternalLink size={12} aria-hidden="true" />
                        </a>
                      </div>
                    )}
                  </article>
                ))}
              </div>
            </section>
          </>
        )}

        <section className="apk-callout" aria-label="Em breve: APK Android">
          <div className="apk-callout-copy">
            <h2>
              <Smartphone size={18} aria-hidden="true" />
              Em breve: APK Android (opcional)
            </h2>
            <p>
              Para quem quiser painel de faltas em dias de aula, calculadora UFC (média 7,0 / AF 5,0),
              widgets na tela inicial (<strong>Próxima Aula</strong> e <strong>Semáforo</strong>) e alertas
              locais — conectando direto do celular no <code className="mono">si3.ufc.br</code>, sem passar senha
              em servidor nenhum e com código aberto auditável.
            </p>
          </div>
          <span className="badge">Fase 2 · Código aberto</span>
        </section>

        <footer className="tool-footer">
          <span>
            Fonte oficial:{' '}
            <a
              href="https://www.ufc.br/calendario-universitario"
              target="_blank"
              rel="noreferrer"
            >
              Calendário Universitário da UFC
            </a>
          </span>
          <div className="tool-footer-links">
            <span>Roda 100% no navegador · Zero senha no servidor</span>
            <a href={REPO_URL} target="_blank" rel="noreferrer">
              Auditar código no GitHub
            </a>
          </div>
        </footer>
      </main>
    </>
  );
}
