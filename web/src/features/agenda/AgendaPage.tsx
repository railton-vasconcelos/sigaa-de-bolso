import { useEffect, useState } from 'react';
import {
  AlertCircle,
  ArrowLeft,
  Calendar,
  Check,
  CheckCircle2,
  Download,
  ExternalLink,
  Image as ImageIcon,
  Loader2,
  Lock,
  MapPin,
  ShieldCheck,
  Smartphone,
  X,
} from 'lucide-react';
import { FacilitaLogo, ThemeToggle } from '../../components/BrandMark';
import type { ThemeMode } from '../../lib/theme';
import { PdfDropzone } from './components/PdfDropzone';
import { useAgendaImport } from './hooks/useAgendaImport';
import {
  GOOGLE_CALENDAR_SCOPE,
  requestGoogleAccessToken,
  syncEventsToGoogleCalendar,
  type CalendarSyncResult,
} from './lib/google-calendar';
import { renderScheduleWallpaperDataUrl } from './lib/grade-png';
import { buildIcsContent } from './lib/ics';
import { WEEKDAY_SHORT, type ReminderMinutes, type Weekday } from './lib/types';

interface AgendaPageProps {
  mode: ThemeMode;
  onToggleMode: () => void;
}

const HUB_URL = import.meta.env.VITE_HUB_URL || 'https://facilita.dev';
const GOOGLE_CLIENT_ID = import.meta.env.VITE_GOOGLE_CLIENT_ID || '';
const REPO_URL = 'https://github.com/railton-vasconcelos/sigaa-de-bolso';
const RELEASES_URL = `${REPO_URL}/releases/latest`;
const GOOGLE_PERMISSIONS_URL = 'https://myaccount.google.com/permissions';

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

function formatExclusionDateRange(startDate: string, endDate: string): string {
  if (startDate === endDate) {
    return formatShortDateBr(startDate);
  }
  return `${formatShortDateBr(startDate)}–${formatShortDateBr(endDate)}`;
}

export function AgendaPage({ mode, onToggleMode }: AgendaPageProps) {
  const {
    status,
    error,
    fileName,
    parsed,
    semester,
    events,
    activeExclusions,
    disabledExclusionIds,
    enabledExclusionsCount,
    toggleExclusion,
    importPdf,
    updateDateRange,
    reset,
  } = useAgendaImport();

  const [syncState, setSyncState] = useState<SyncState>({ kind: 'idle' });
  const [pngFeedback, setPngFeedback] = useState<string | null>(null);
  const [reminderMinutes, setReminderMinutes] = useState<ReminderMinutes>(15);
  const [privacyOpen, setPrivacyOpen] = useState(false);

  useEffect(() => {
    if (!privacyOpen) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setPrivacyOpen(false);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [privacyOpen]);

  const hasSaturday = parsed?.courses.some((c) => c.slots.some((s) => s.weekday === 7)) ?? false;
  const visibleDays: Weekday[] = hasSaturday ? [2, 3, 4, 5, 6, 7] : [2, 3, 4, 5, 6];

  const handleDownloadIcs = () => {
    if (!semester || events.length === 0) return;
    const ics = buildIcsContent(events, semester, { reminderMinutes });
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
      const result = await syncEventsToGoogleCalendar(accessToken, semester, events, {
        reminderMinutes,
      });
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
            <button
              type="button"
              className="btn btn-ghost"
              onClick={() => setPrivacyOpen(true)}
            >
              <ShieldCheck size={16} aria-hidden="true" />
              <span>Privacidade e Auditoria</span>
            </button>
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
                  {parsed.city && (
                    <span className="badge">
                      Campus {parsed.city}
                    </span>
                  )}
                  {parsed.startDate && parsed.endDate && (
                    <span className="badge badge-ok">
                      Datas lidas do Atestado
                    </span>
                  )}
                  <span className="badge tabular-nums">
                    {parsed.courses.length} disciplinas · {events.length} encontros semanais
                  </span>
                  <span className="badge tabular-nums">
                    {enabledExclusionsCount}
                    {enabledExclusionsCount !== activeExclusions.length
                      ? ` de ${activeExclusions.length}`
                      : ''}{' '}
                    feriados/recessos cortados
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
                  <div className="field">
                    <label htmlFor="reminder-minutes">Lembrete padrão</label>
                    <select
                      id="reminder-minutes"
                      value={reminderMinutes}
                      onChange={(e) => setReminderMinutes(Number(e.target.value) as ReminderMinutes)}
                    >
                      <option value={0}>Sem aviso</option>
                      <option value={15}>15 min antes</option>
                      <option value={30}>30 min antes</option>
                    </select>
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

              {activeExclusions.length > 0 && (
                <div className="holidays-block">
                  <p className="holidays-hint">
                    Feriados e recessos na janela (desmarque se houver aula ou reposição):
                  </p>
                  <ul className="holidays-list" aria-label="Feriados e recessos cortados automaticamente">
                    {activeExclusions.map((item) => {
                      const isEnabled = !disabledExclusionIds.has(item.id);
                      return (
                        <li key={item.id}>
                          <button
                            type="button"
                            className={`holiday-chip tabular-nums ${isEnabled ? 'is-active' : 'is-disabled'}`}
                            aria-pressed={isEnabled}
                            onClick={() => toggleExclusion(item.id)}
                          >
                            {isEnabled ? (
                              <Check size={13} aria-hidden="true" />
                            ) : (
                              <X size={13} aria-hidden="true" />
                            )}
                            <span className="mono">
                              {formatExclusionDateRange(item.startDate, item.endDate)}
                            </span>
                            <span className="holiday-chip-name">{item.name}</span>
                          </button>
                        </li>
                      );
                    })}
                  </ul>
                </div>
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

        <section className="apk-callout" aria-label="APK Android (opcional)">
          <div className="apk-callout-copy">
            <h2>
              <Smartphone size={18} aria-hidden="true" />
              APK Android (opcional)
            </h2>
            <p>
              Painel de faltas em horas/dias, simulador UFC (média 7,0 / AF 5,0), widgets nativos na tela
              inicial (<strong>card configurável por cadeira</strong> e <strong>semáforo do semestre</strong>)
              e alertas locais — conectando direto do celular no <code className="mono">si3.ufc.br</code>, com
              código aberto e checksum <code className="mono">SHA256SUMS.txt</code>.
            </p>
          </div>
          <div className="apk-callout-actions">
            <a
              href={RELEASES_URL}
              target="_blank"
              rel="noreferrer"
              className="btn btn-primary"
            >
              <Download size={16} aria-hidden="true" />
              Baixar APK (GitHub Releases)
              <ExternalLink size={14} aria-hidden="true" />
            </a>
          </div>
        </section>

        <section
          id="privacidade"
          className="panel privacy-section"
          aria-labelledby="privacy-section-title"
        >
          <div className="privacy-section-header">
            <div>
              <h2 id="privacy-section-title" className="privacy-title">
                <Lock size={17} aria-hidden="true" />
                Privacidade &amp; Auditoria
              </h2>
              <p className="privacy-subtitle">
                Política pública de uso de dados do SIGAA de Bolso (<code className="mono">facilita.dev/agenda</code>).
              </p>
            </div>
            <button
              type="button"
              className="btn btn-secondary"
              onClick={() => setPrivacyOpen(true)}
            >
              Ver checklist de auditoria
            </button>
          </div>

          <div className="privacy-grid">
            <article className="privacy-item">
              <h3>PDF processado 100% no dispositivo</h3>
              <p>
                Seu Atestado de Matrícula é lido em memória pelo <code className="mono">pdfjs-dist</code>.
                Nenhum arquivo, nome, matrícula, docente ou horário é enviado para servidores próprios.
              </p>
            </article>
            <article className="privacy-item">
              <h3>Escopo mínimo no Google Agenda</h3>
              <p>
                Ao sincronizar, solicitamos apenas{' '}
                <code className="mono">calendar.app.created</code> com escolha explícita de conta. O app
                só cria e atualiza a agenda dedicada <code className="mono">UFC — semestre</code> e nunca
                lê sua agenda pessoal.
              </p>
            </article>
            <article className="privacy-item">
              <h3>Zero telemetria e revogação fácil</h3>
              <p>
                Não usamos analytics nem cookies de rastreamento; apenas o tema visual fica no{' '}
                <code className="mono">localStorage</code>. Você pode revogar o acesso em{' '}
                <a href={GOOGLE_PERMISSIONS_URL} target="_blank" rel="noreferrer">
                  Permissões da Conta Google
                </a>
                .
              </p>
            </article>
          </div>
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
            <button
              type="button"
              className="footer-link-btn"
              onClick={() => setPrivacyOpen(true)}
            >
              Privacidade &amp; Auditoria
            </button>
            <a href={REPO_URL} target="_blank" rel="noreferrer">
              Auditar código no GitHub
            </a>
          </div>
        </footer>
      </main>

      {privacyOpen && (
        <div
          className="modal-backdrop"
          role="presentation"
          onClick={(e) => {
            if (e.target === e.currentTarget) setPrivacyOpen(false);
          }}
        >
          <div
            className="modal-dialog"
            role="dialog"
            aria-modal="true"
            aria-labelledby="privacy-modal-title"
          >
            <div className="modal-header">
              <div className="modal-title-wrap">
                <ShieldCheck size={18} aria-hidden="true" />
                <h2 id="privacy-modal-title">Privacidade &amp; Auditoria Técnica</h2>
              </div>
              <button
                type="button"
                className="btn btn-ghost modal-close"
                aria-label="Fechar janela de privacidade"
                onClick={() => setPrivacyOpen(false)}
              >
                <X size={18} aria-hidden="true" />
              </button>
            </div>

            <div className="modal-body">
              <div className="privacy-block">
                <h3>1. Garantias verificáveis no navegador</h3>
                <ul>
                  <li>
                    <strong>Zero upload de PDF:</strong> ao selecionar o Atestado de Matrícula, nenhuma
                    requisição <code className="mono">POST</code> ou <code className="mono">PUT</code> sai
                    do navegador. Exportar <code className="mono">.ics</code> e PNG funciona inclusive offline.
                  </li>
                  <li>
                    <strong>Zero backend e zero telemetria:</strong> não há servidor próprio, banco de dados,
                    Google Analytics, Sentry ou pixels de rastreamento.
                  </li>
                  <li>
                    <strong>Armazenamento local mínimo:</strong> somente a preferência de tema (
                    <code className="mono">facilita-theme-mode</code>) é salva no{' '}
                    <code className="mono">localStorage</code>.
                  </li>
                </ul>
              </div>

              <div className="privacy-block">
                <h3>2. Acesso à API do Google Agenda</h3>
                <p>
                  Somente quando você clica em <strong>Sincronizar com Google Agenda</strong>, o navegador
                  carrega <code className="mono">accounts.google.com/gsi/client</code> e pede autorização
                  restrita ao escopo:
                </p>
                <p className="privacy-scope mono">{GOOGLE_CALENDAR_SCOPE}</p>
                <p>
                  Esse escopo impede leitura ou edição da sua agenda principal ou de terceiros — apenas a
                  agenda criada pelo app (<code className="mono">UFC — &lt;semestre&gt;</code>) pode ser
                  gerenciada, e você pode revogar o acesso a qualquer momento em{' '}
                  <a href={GOOGLE_PERMISSIONS_URL} target="_blank" rel="noreferrer">
                    myaccount.google.com/permissions
                  </a>
                  .
                </p>
              </div>

              <div className="privacy-block">
                <h3>3. Como auditar em 2 minutos</h3>
                <ul>
                  <li>
                    Abra o DevTools (<code className="mono">F12 → Network</code>), marque{' '}
                    <em>Preserve log</em> e envie o PDF: confirme que zero requisições de rede transportam
                    seu arquivo.
                  </li>
                  <li>
                    Inspecione o código-fonte público e a lista completa de domínios permitidos no{' '}
                    <a href={REPO_URL} target="_blank" rel="noreferrer">
                      repositório oficial no GitHub
                    </a>
                    .
                  </li>
                </ul>
              </div>
            </div>
          </div>
        </div>
      )}
    </>
  );
}
