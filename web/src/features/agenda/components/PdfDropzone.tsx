import { useRef, useState, type ChangeEvent, type DragEvent } from 'react';
import { AlertCircle, FileText, Loader2, ShieldCheck, Upload } from 'lucide-react';
import type { ImportStatus } from '../hooks/useAgendaImport';

interface PdfDropzoneProps {
  status: ImportStatus;
  error: string | null;
  fileName: string | null;
  onSelectFile: (file: File) => void;
  onReset: () => void;
}

export function PdfDropzone({
  status,
  error,
  fileName,
  onSelectFile,
  onReset,
}: PdfDropzoneProps) {
  const inputRef = useRef<HTMLInputElement | null>(null);
  const [isDragging, setIsDragging] = useState(false);

  const openPicker = () => {
    inputRef.current?.click();
  };

  const handleFileChange = (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    if (file) {
      onSelectFile(file);
    }
    event.target.value = '';
  };

  const handleDragOver = (event: DragEvent<HTMLDivElement>) => {
    event.preventDefault();
    setIsDragging(true);
  };

  const handleDragLeave = () => {
    setIsDragging(false);
  };

  const handleDrop = (event: DragEvent<HTMLDivElement>) => {
    event.preventDefault();
    setIsDragging(false);
    const file = event.dataTransfer.files?.[0];
    if (file) {
      onSelectFile(file);
    }
  };

  if (status === 'ready' && fileName) {
    return (
      <div className="dropzone is-compact">
        <div className="dropzone-file-meta">
          <div className="dropzone-icon" aria-hidden="true">
            <FileText size={22} />
          </div>
          <div className="dropzone-copy">
            <span className="dropzone-filename">{fileName}</span>
            <span className="dropzone-privacy">
              <ShieldCheck size={14} aria-hidden="true" />
              Lido localmente no navegador — o PDF não sai do seu aparelho
            </span>
          </div>
        </div>

        <div className="topbar-actions">
          <input
            ref={inputRef}
            type="file"
            accept="application/pdf,.pdf"
            onChange={handleFileChange}
            className="sr-only"
            aria-label="Trocar PDF do Atestado de Matrícula"
          />
          <button type="button" className="btn btn-secondary" onClick={openPicker}>
            <Upload size={16} aria-hidden="true" />
            Trocar PDF
          </button>
          <button type="button" className="btn btn-ghost" onClick={onReset}>
            Limpar
          </button>
        </div>
      </div>
    );
  }

  const rootClass = `dropzone${isDragging ? ' is-dragging' : ''}${
    status === 'error' ? ' is-error' : ''
  }`;

  return (
    <div
      className={rootClass}
      onDragOver={handleDragOver}
      onDragLeave={handleDragLeave}
      onDrop={handleDrop}
    >
      <div className="dropzone-icon" aria-hidden="true">
        {status === 'loading' ? (
          <Loader2 size={24} className="spin" />
        ) : (
          <FileText size={24} />
        )}
      </div>

      <div className="dropzone-copy">
        <p className="dropzone-title">
          {status === 'loading'
            ? 'Lendo seu Atestado de Matrícula…'
            : 'Envie o PDF do Atestado de Matrícula'}
        </p>
        <p className="dropzone-hint">
          No SIGAA: Ensino → Emitir Atestado de Matrícula → salvar em PDF e soltar aqui.
        </p>
      </div>

      <input
        ref={inputRef}
        type="file"
        accept="application/pdf,.pdf"
        onChange={handleFileChange}
        className="sr-only"
        aria-label="Selecionar PDF do Atestado de Matrícula"
      />

      <button
        type="button"
        className="btn btn-primary"
        onClick={openPicker}
        disabled={status === 'loading'}
        aria-busy={status === 'loading'}
      >
        <Upload size={16} aria-hidden="true" />
        {status === 'loading' ? 'Processando PDF…' : 'Selecionar PDF do Atestado'}
      </button>

      <span className="dropzone-privacy">
        <ShieldCheck size={14} aria-hidden="true" />
        Processado no seu navegador — o arquivo nunca sai do aparelho
      </span>

      {status === 'error' && error && (
        <p className="dropzone-error" role="alert">
          <AlertCircle size={16} aria-hidden="true" />
          <span>{error}</span>
        </p>
      )}
    </div>
  );
}
