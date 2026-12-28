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
  MapPin,
  ShieldCheck,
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

type PageTab = 'web' | 'apk';
type ApkModalTab = 'resumo' | 'instalar' | 'termos';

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

  const [activeTab, setActiveTab] = useState<PageTab>(() =>
    window.location.hash === '#apk' ? 'apk' : 'web'
  );
  const [syncState, setSyncState] = useState<SyncState>({ kind: 'idle' });
  const [pngFeedback, setPngFeedback] = useState<string | null>(null);
  const [reminderMinutes, setReminderMinutes] = useState<ReminderMinutes>(15);
  const [privacyOpen, setPrivacyOpen] = useState(false);
  const [apkModalOpen, setApkModalOpen] = useState(false);
  const [apkModalTab, setApkModalTab] = useState<ApkModalTab>('resumo');

  useEffect(() => {
    const onHashChange = () => {
      if (window.location.hash === '#apk') {
        setActiveTab('apk');
      } else if (window.location.hash === '#web') {
        setActiveTab('web');
      }
    };
    window.addEventListener('hashchange', onHashChange);
    return () => window.removeEventListener('hashchange', onHashChange);
  }, []);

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

  const handleSwitchTab = (tab: PageTab) => {
    setActiveTab(tab);
    window.history.replaceState(null, '', tab === 'apk' ? '#apk' : window.location.pathname);
  };

  const handleOpenApkModal = (tab: ApkModalTab = 'resumo') => {
    setApkModalTab(tab);
    setApkModalOpen(true);
  };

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
          <a href={HUB_URL} className="topbar-back" aria-label="Voltar para facilita.dev">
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
          <h1 className="tool-title">SIGAA de Bolso</h1>
          <p className="tool-subtitle">
            Ferramenta independente e não oficial (sem vínculo com a UFC, STI ou UFRN). Use no
            navegador só com o PDF ou baixe o app Android para acompanhar faltas, notas e widgets.
          </p>
        </header>

        <div className="mode-tabs" role="tablist" aria-label="Modo de uso do SIGAA de Bolso">
          <button
            type="button"
            role="tab"
            id="tab-web"
            aria-selected={activeTab === 'web'}
            aria-controls="panel-web"
            className={`mode-tab${activeTab === 'web' ? ' is-active' : ''}`}
            onClick={() => handleSwitchTab('web')}
          >
            Na Web (só PDF)
          </button>
          <button
            type="button"
            role="tab"
            id="tab-apk"
            aria-selected={activeTab === 'apk'}
            aria-controls="panel-apk"
            className={`mode-tab${activeTab === 'apk' ? ' is-active' : ''}`}
            onClick={() => handleSwitchTab('apk')}
          >
            App Android (APK)
          </button>
        </div>

        {activeTab === 'web' ? (
          <div
            id="panel-web"
            role="tabpanel"
            aria-labelledby="tab-web"
            className="tab-panel"
          >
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
                        <span className="badge">Campus {parsed.city}</span>
                      )}
                      {parsed.startDate && parsed.endDate && (
                        <span className="badge badge-ok">Datas lidas do Atestado</span>
                      )}
                      <span className="badge tabular-nums">
                        {parsed.courses.length} disciplinas · {events.length} encontros
                      </span>
                      <span className="badge tabular-nums">
                        {enabledExclusionsCount}
                        {enabledExclusionsCount !== activeExclusions.length
                          ? ` de ${activeExclusions.length}`
                          : ''}{' '}
                        feriados cortados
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
                          onChange={(e) =>
                            setReminderMinutes(Number(e.target.value) as ReminderMinutes)
                          }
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
                        Agenda <strong>{syncState.result.calendarName}</strong> atualizada na sua
                        conta Google (+{syncState.result.created} criadas,{' '}
                        {syncState.result.updated} atualizadas, {syncState.result.deleted}{' '}
                        removidas).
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
                      <ul
                        className="holidays-list"
                        aria-label="Feriados e recessos cortados automaticamente"
                      >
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

            {status !== 'ready' && (
              <aside className="bridge-strip" aria-label="App Android opcional">
                <p>
                  Quer mais funções? Faltas em dias, simulador de notas e widgets na tela inicial.
                </p>
                <button
                  type="button"
                  className="btn btn-secondary"
                  onClick={() => handleSwitchTab('apk')}
                >
                  Conhecer o app Android
                </button>
              </aside>
            )}
          </div>
        ) : (
          <div
            id="panel-apk"
            role="tabpanel"
            aria-labelledby="tab-apk"
            className="tab-panel"
          >
            <section className="apk-panel" aria-label="Sobre o aplicativo Android">
              <div className="apk-media">
                <img
                  src={CARD_IMAGE_URL}
                  alt="Grade semanal do SIGAA de Bolso com cartão lateral de widget"
                  loading="eager"
                />
              </div>

              <div className="apk-copy">
                <h2>O SIGAA no bolso, sem servidor</h2>
                <p>
                  Aplicativo Android gratuito que conversa diretamente do seu celular com o{' '}
                  <code className="mono">si3.ufc.br</code>, sem proxy e sem guardar senha em lugar
                  nenhum fora do aparelho.
                </p>
                <div className="apk-cta-row">
                  <button
                    type="button"
                    className="btn btn-primary"
                    onClick={() => handleOpenApkModal('resumo')}
                  >
                    <Download size={16} aria-hidden="true" />
                    Baixar APK Android ({APK_VERSION})
                  </button>
                  <span className="apk-meta mono">{APK_SIZE_LABEL} · Android 8+ · MIT</span>
                </div>
              </div>
            </section>

            <section className="apk-facts" aria-label="Detalhes do aplicativo Android">
              <div className="apk-fact-row">
                <h3>O que vem no app</h3>
                <p>
                  Turmas, horários, faltas em horas e dias (regra UFC 25%), simulador de notas
                  (média 7,0 e AF 5,0), participantes, alertas locais e widgets na tela inicial
                  (1 card por cadeira e semáforo do semestre).
                </p>
              </div>
              <div className="apk-fact-row">
                <h3>Como funciona sem vazar seus dados</h3>
                <p>
                  O celular acessa direto <code className="mono">https://si3.ufc.br/sigaa/</code>.
                  Não existe servidor nosso, conta ou telemetria; as credenciais ficam cifradas no
                  Android Keystore com <code className="mono">allowBackup="false"</code>.
                </p>
              </div>
              <div className="apk-fact-row">
                <h3>Como constatar por conta própria</h3>
                <p>
                  Código-fonte aberto no{' '}
                  <a href={REPO_URL} target="_blank" rel="noreferrer">
                    GitHub
                  </a>{' '}
                  (com todos os domínios listados em{' '}
                  <a href={SECURITY_DOC_URL} target="_blank" rel="noreferrer">
                    SECURITY.md
                  </a>
                  ) e APK compilado publicamente no GitHub Actions acompanhado de{' '}
                  <a href={RELEASES_URL} target="_blank" rel="noreferrer">
                    SHA256SUMS.txt
                  </a>
                  .
                </p>
              </div>
            </section>
          </div>
        )}

        <footer className="tool-footer">
          <span>
            Fonte oficial:{' '}
            <a
              href="https://www.ufc.br/calendario-universitario"
              target="_blank"
              rel="noreferrer"
            >
              Calendário UFC
            </a>
          </span>
          <div className="tool-footer-links">
            <button
              type="button"
              className="footer-link-btn"
              onClick={() => setPrivacyOpen(true)}
            >
              Privacidade e auditoria
            </button>
            <a href={REPO_URL} target="_blank" rel="noreferrer">
              GitHub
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
              <div className="modal-header-copy">
                <h2 id="apk-modal-title">SIGAA de Bolso ({APK_VERSION})</h2>
                <p className="modal-subtitle">Não oficial · Zero servidor</p>
              </div>
              <button
                type="button"
                className="btn btn-ghost modal-close"
                aria-label="Fechar janela de download"
                onClick={() => setApkModalOpen(false)}
              >
                <X size={18} aria-hidden="true" />
              </button>
            </div>

            <div className="modal-tabs" role="tablist" aria-label="Informações do APK">
              <button
                type="button"
                role="tab"
                aria-selected={apkModalTab === 'resumo'}
                className={`modal-tab${apkModalTab === 'resumo' ? ' is-active' : ''}`}
                onClick={() => setApkModalTab('resumo')}
              >
                Resumo
              </button>
              <button
                type="button"
                role="tab"
                aria-selected={apkModalTab === 'instalar'}
                className={`modal-tab${apkModalTab === 'instalar' ? ' is-active' : ''}`}
                onClick={() => setApkModalTab('instalar')}
              >
                Instalar
              </button>
              <button
                type="button"
                role="tab"
                aria-selected={apkModalTab === 'termos'}
                className={`modal-tab${apkModalTab === 'termos' ? ' is-active' : ''}`}
                onClick={() => setApkModalTab('termos')}
              >
                Termos
              </button>
            </div>

            <div className="modal-body">
              {apkModalTab === 'resumo' && (
                <div className="modal-section">
                  <p>
                    Aplicativo Android gratuito, independente e{' '}
                    <strong>sem vínculo oficial com a UFC, STI ou UFRN</strong>. Ele apenas organiza
                    as páginas que o próprio <code className="mono">si3.ufc.br</code> entrega para a
                    sua sessão.
                  </p>
                  <ul>
                    <li>
                      <strong>Conexão direta:</strong> seu celular conversa direto com{' '}
                      <code className="mono">https://si3.ufc.br/sigaa/</code> (HTTPS obrigatório).
                      Nenhum dado passa por servidor nosso.
                    </li>
                    <li>
                      <strong>Cofre local:</strong> usuário e senha ficam cifrados no Android
                      Keystore (Tink <code className="mono">AES-256-GCM</code>) com backup em nuvem
                      desativado (<code className="mono">allowBackup="false"</code>).
                    </li>
                    <li>
                      <strong>Zero telemetria:</strong> sem anúncios, sem rastreamento e com
                      sincronização respeitosa a cada 6–12h.
                    </li>
                  </ul>
                </div>
              )}

              {apkModalTab === 'instalar' && (
                <div className="modal-section">
                  <ol className="modal-steps">
                    <li>
                      Toque em <strong>Baixar APK agora</strong> abaixo (
                      <code className="mono">sigaa-de-bolso-{APK_VERSION}.apk</code>,{' '}
                      {APK_SIZE_LABEL}).
                    </li>
                    <li>
                      Ao abrir o arquivo baixado, permita{' '}
                      <em>&ldquo;Instalar apps desconhecidos&rdquo;</em> para o navegador ou
                      gerenciador de arquivos.
                    </li>
                    <li>
                      Abra o app e entre com sua conta do SIGAA (ou use o navegador isolado
                      integrado caso o sistema exiba CAPTCHA).
                    </li>
                  </ol>
                </div>
              )}

              {apkModalTab === 'termos' && (
                <div className="modal-section">
                  <p>
                    Ferramenta auxiliar gratuita, sob licença MIT. Para prazos, matrículas, notas e
                    frequências oficiais, confirme sempre diretamente no{' '}
                    <code className="mono">si3.ufc.br</code>.
                  </p>
                  <ul>
                    <li>
                      Você é o único responsável pelo uso das suas credenciais no aparelho.
                    </li>
                    <li>
                      Mudanças no HTML ou na segurança do SIGAA podem exigir uma atualização do app.
                    </li>
                    <li>
                      Confira os domínios permitidos em{' '}
                      <a href={SECURITY_DOC_URL} target="_blank" rel="noreferrer">
                        SECURITY.md
                      </a>
                      , o código no{' '}
                      <a href={REPO_URL} target="_blank" rel="noreferrer">
                        GitHub
                      </a>{' '}
                      e o hash em <code className="mono">SHA256SUMS.txt</code> na release.
                    </li>
                  </ul>
                </div>
              )}
            </div>

            <div className="modal-footer">
              <a href={APK_DIRECT_DOWNLOAD_URL} className="btn btn-primary">
                <Download size={16} aria-hidden="true" />
                Baixar APK agora ({APK_VERSION} · {APK_SIZE_LABEL})
              </a>
              <a
                href={RELEASES_URL}
                target="_blank"
                rel="noreferrer"
                className="btn btn-secondary"
              >
                Release e SHA256SUMS.txt
                <ExternalLink size={14} aria-hidden="true" />
              </a>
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
              <div className="modal-header-copy">
                <h2 id="privacy-modal-title">
                  <ShieldCheck size={17} aria-hidden="true" />
                  Privacidade e auditoria
                </h2>
                <p className="modal-subtitle">Como os dados funcionam na Web</p>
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
              <div className="modal-section">
                <h3>1. Garantias no navegador</h3>
                <ul>
                  <li>
                    <strong>Zero upload de PDF:</strong> ao selecionar o Atestado, nenhuma
                    requisição envia seu arquivo para servidores próprios.
                  </li>
                  <li>
                    <strong>Zero telemetria:</strong> apenas o tema visual (
                    <code className="mono">facilita-theme-mode</code>) fica salvo no{' '}
                    <code className="mono">localStorage</code>.
                  </li>
                </ul>
              </div>

              <div className="modal-section">
                <h3>2. Acesso à API do Google Agenda</h3>
                <p>
                  Ao clicar em <strong>Sincronizar com Google Agenda</strong>, o app solicita apenas
                  o escopo restrito abaixo (não lê sua agenda pessoal) e você pode revogar em{' '}
                  <a href={GOOGLE_PERMISSIONS_URL} target="_blank" rel="noreferrer">
                    myaccount.google.com/permissions
                  </a>
                  :
                </p>
                <p className="privacy-scope mono">{GOOGLE_CALENDAR_SCOPE}</p>
              </div>

              <div className="modal-section">
                <h3>3. Como auditar</h3>
                <p>
                  Abra <code className="mono">F12 → Network</code> com <em>Preserve log</em> ao
                  enviar o PDF e confira a lista de domínios em{' '}
                  <a href={SECURITY_DOC_URL} target="_blank" rel="noreferrer">
                    SECURITY.md
                  </a>
                  .
                </p>
              </div>
            </div>
          </div>
        </div>
      )}
    </>
  );
}
