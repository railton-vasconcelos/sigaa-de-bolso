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
const APK_VERSION = 'v0.1.4';
const APK_SIZE_LABEL = '10,4 MB';
const RELEASES_URL = `${REPO_URL}/releases/latest`;
const APK_DIRECT_DOWNLOAD_URL = `${REPO_URL}/releases/download/android-${APK_VERSION}/sigaa-de-bolso-${APK_VERSION}.apk`;
const SECURITY_DOC_URL = `${REPO_URL}/blob/main/SECURITY.md`;
const CARD_IMAGE_URL = `${import.meta.env.BASE_URL}sigaa-de-bolso-card.webp`;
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
  const [apkModalOpen, setApkModalOpen] = useState(false);

  useEffect(() => {
    if (!privacyOpen && !apkModalOpen) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setPrivacyOpen(false);
        setApkModalOpen(false);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [privacyOpen, apkModalOpen]);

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
            <span className="badge badge-warn">
              <AlertCircle size={14} aria-hidden="true" />
              Projeto independente · Não oficial
            </span>
          </div>
          <p className="tool-subtitle">
            Sem vínculo com a UFC, STI ou UFRN. Use aqui na Web enviando apenas o PDF do Atestado de Matrícula
            (sem senha) para sincronizar aulas no Google Agenda, baixar <code className="mono">.ics</code> ou
            gerar o papel de parede — ou instale o APK Android para acompanhar faltas, notas e widgets.
          </p>
        </header>

        <section className="mode-chooser" aria-label="Escolha como usar o SIGAA de Bolso">
          <article className="mode-card">
            <div className="mode-card-head">
              <span className="badge badge-ok">Web · Sem senha</span>
              <span className="mode-card-meta mono">Navegador</span>
            </div>
            <h2>Aqui na página, com o PDF</h2>
            <p>
              Envie o PDF do Atestado de Matrícula logo abaixo e saia com Google Agenda (sem feriados e recessos
              da UFC + link do bloco), arquivo <code className="mono">.ics</code> ou papel de parede PNG da semana.
              Nada é instalado e nenhum arquivo sai do seu aparelho.
            </p>
            <div className="mode-card-foot">
              <a href="#pdf-dropzone-section" className="mode-card-link mono">
                Enviar PDF logo abaixo ↓
              </a>
            </div>
          </article>

          <article className="mode-card is-apk">
            <div className="mode-card-head">
              <span className="badge badge-accent">Android · Completo</span>
              <span className="mode-card-meta mono">{APK_VERSION} · {APK_SIZE_LABEL}</span>
            </div>
            <h2>
              <Smartphone size={17} aria-hidden="true" />
              Quer mais completo? APK Android
            </h2>
            <p>
              Conecta direto do celular no <code className="mono">si3.ufc.br</code> (zero servidor nosso) para
              mostrar turmas, faltas em horas e dias (regra UFC 25%), notas com simulador (média 7,0 / AF 5,0),
              participantes, alertas locais e widgets nativos na tela inicial.
            </p>
            <div className="mode-card-foot">
              <button
                type="button"
                className="btn btn-primary"
                onClick={() => setApkModalOpen(true)}
              >
                <Download size={16} aria-hidden="true" />
                Baixar APK Android ({APK_VERSION})
              </button>
            </div>
          </article>
        </section>

        <div id="pdf-dropzone-section">
          <PdfDropzone
            status={status}
            error={error}
            fileName={fileName}
            onSelectFile={importPdf}
            onReset={handleReset}
          />
        </div>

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
          <div className="apk-callout-media">
            <img
              src={CARD_IMAGE_URL}
              alt="Ilustração editorial minimalista da grade semanal do SIGAA de Bolso com cartão lateral de widget"
              loading="lazy"
            />
          </div>
          <div className="apk-callout-copy">
            <h2>
              <Smartphone size={18} aria-hidden="true" />
              APK Android ({APK_VERSION}) · Código aberto
            </h2>
            <p>
              Painel de faltas em horas/dias, simulador UFC (média 7,0 / AF 5,0), widgets nativos na tela
              inicial (<strong>card configurável por cadeira</strong> e <strong>semáforo do semestre</strong>)
              e alertas locais — conectando direto do celular no <code className="mono">si3.ufc.br</code>, sem
              servidor intermediário e com checksum <code className="mono">SHA256SUMS.txt</code>.
            </p>
            <div className="apk-callout-actions">
              <button
                type="button"
                className="btn btn-primary"
                onClick={() => setApkModalOpen(true)}
              >
                <Download size={16} aria-hidden="true" />
                Ver termos e baixar APK ({APK_VERSION})
              </button>
              <a
                href={REPO_URL}
                target="_blank"
                rel="noreferrer"
                className="btn btn-secondary"
              >
                Auditar código-fonte
                <ExternalLink size={14} aria-hidden="true" />
              </a>
            </div>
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

      {apkModalOpen && (
        <div
          className="modal-backdrop"
          role="presentation"
          onClick={(e) => {
            if (e.target === e.currentTarget) setApkModalOpen(false);
          }}
        >
          <div
            className="modal-dialog"
            role="dialog"
            aria-modal="true"
            aria-labelledby="apk-modal-title"
          >
            <div className="modal-header">
              <div className="modal-title-wrap is-accent">
                <Smartphone size={18} aria-hidden="true" />
                <h2 id="apk-modal-title">APK Android ({APK_VERSION}) · Como funciona e Termos</h2>
              </div>
              <button
                type="button"
                className="btn btn-ghost modal-close"
                aria-label="Fechar detalhes e termos do APK"
                onClick={() => setApkModalOpen(false)}
              >
                <X size={18} aria-hidden="true" />
              </button>
            </div>

            <div className="modal-body">
              <div className="privacy-block">
                <h3>1. Projeto independente (não oficial)</h3>
                <p>
                  O <strong>SIGAA de Bolso</strong> é um aplicativo gratuito, independente e{' '}
                  <strong>sem qualquer vínculo oficial com a UFC, STI ou UFRN</strong>. Ele apenas organiza
                  visualmente as páginas que o próprio <code className="mono">si3.ufc.br</code> entrega à
                  sessão do estudante — sem copiar código proprietário do SIGAA.
                </p>
              </div>

              <div className="privacy-block">
                <h3>2. O que é e como roda (zero servidor)</h3>
                <ul>
                  <li>
                    <strong>Conexão direta:</strong> seu celular conversa diretamente com{' '}
                    <code className="mono">https://si3.ufc.br/sigaa/</code> (HTTPS obrigatório,{' '}
                    <code className="mono">cleartextTrafficPermitted="false"</code>). Não existe servidor
                    nosso, proxy nem banco na nuvem.
                  </li>
                  <li>
                    <strong>Cofre local no aparelho:</strong> suas credenciais ficam criptografadas apenas
                    no seu celular com Google Tink (<code className="mono">AES-256-GCM</code>) no Android
                    Keystore, com <code className="mono">allowBackup="false"</code> (não sobe para backup).
                  </li>
                  <li>
                    <strong>Recursos extras:</strong> faltas em horas e dias (limite UFC 25%), notas e
                    simulador (média 7,0 / AF 5,0), participantes da turma, alertas locais, exportação{' '}
                    <code className="mono">.ics</code> e widgets nativos (<strong>Cadeira UFC</strong> e{' '}
                    <strong>Semáforo do Semestre</strong>), com sincronização respeitosa a cada 6–12h.
                  </li>
                </ul>
              </div>

              <div className="privacy-block">
                <h3>3. Como constatar que seus dados não são coletados</h3>
                <ul>
                  <li>
                    O código-fonte é aberto (licença MIT) no GitHub, sem analytics, anúncios ou SDKs de
                    telemetria.
                  </li>
                  <li>
                    Todos os domínios acessados pelo app estão documentados em{' '}
                    <a href={SECURITY_DOC_URL} target="_blank" rel="noreferrer">
                      SECURITY.md
                    </a>
                    .
                  </li>
                  <li>
                    O APK é compilado publicamente pelo GitHub Actions e acompanha o arquivo{' '}
                    <code className="mono">SHA256SUMS.txt</code> na release para você conferir o hash de
                    integridade antes de instalar.
                  </li>
                </ul>
              </div>

              <div className="privacy-block">
                <h3>4. Como instalar no Android (3 passos)</h3>
                <ol className="modal-steps">
                  <li>
                    Toque em <strong>Baixar APK agora</strong> abaixo (arquivo{' '}
                    <code className="mono">sigaa-de-bolso-{APK_VERSION}.apk</code>, {APK_SIZE_LABEL}).
                  </li>
                  <li>
                    Ao abrir o arquivo baixado, autorize <em>&ldquo;Instalar apps desconhecidos&rdquo;</em>{' '}
                    para o navegador ou gerenciador de arquivos.
                  </li>
                  <li>
                    Abra o app e entre com sua conta do SIGAA (ou use o navegador isolado integrado caso o
                    sistema peça CAPTCHA).
                  </li>
                </ol>
              </div>

              <div className="privacy-block">
                <h3>5. Termos de uso rápidos</h3>
                <p>
                  Ferramenta auxiliar gratuita e sem garantias formais: para prazos, matrículas, notas e
                  frequências oficiais, confirme sempre diretamente no portal{' '}
                  <code className="mono">si3.ufc.br</code>. Você é o único responsável pelo uso das suas
                  credenciais no dispositivo; mudanças no HTML ou segurança do SIGAA podem exigir uma nova
                  versão do app.
                </p>
              </div>

              <div className="modal-actions">
                <a
                  href={APK_DIRECT_DOWNLOAD_URL}
                  className="btn btn-primary"
                >
                  <Download size={16} aria-hidden="true" />
                  Baixar APK agora ({APK_VERSION} · {APK_SIZE_LABEL})
                </a>
                <a
                  href={RELEASES_URL}
                  target="_blank"
                  rel="noreferrer"
                  className="btn btn-secondary"
                >
                  Release &amp; SHA256SUMS.txt
                  <ExternalLink size={14} aria-hidden="true" />
                </a>
              </div>

              <p className="modal-footnote">
                Quer conferir tudo antes? Leia o{' '}
                <a href={SECURITY_DOC_URL} target="_blank" rel="noreferrer">
                  SECURITY.md
                </a>{' '}
                ou inspecione o{' '}
                <a href={REPO_URL} target="_blank" rel="noreferrer">
                  repositório completo no GitHub
                </a>
                .
              </p>
            </div>
          </div>
        </div>
      )}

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
