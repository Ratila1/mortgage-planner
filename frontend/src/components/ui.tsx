import type { ButtonHTMLAttributes, CSSProperties, InputHTMLAttributes, ReactNode, Ref } from 'react';
import { useState, useRef, useEffect, useLayoutEffect, useCallback, useId } from 'react';

const cx = (...parts: Array<string | false | null | undefined>) => parts.filter(Boolean).join(' ');
export { cx };

type ButtonVariant = 'primary' | 'secondary' | 'ghost' | 'danger';

const buttonStyles: Record<ButtonVariant, string> = {
  primary: 'bg-money-solid text-white hover:bg-money-solid-2 shadow-sm',
  secondary: 'bg-card text-ink border border-line hover:border-ink-3',
  ghost: 'text-ink-2 hover:bg-paper-2 hover:text-ink',
  danger: 'bg-stamp-solid text-white hover:brightness-95',
};

export function Button({
  variant = 'primary',
  size = 'md',
  loading = false,
  className,
  children,
  disabled,
  ...rest
}: ButtonHTMLAttributes<HTMLButtonElement> & {
  variant?: ButtonVariant;
  size?: 'sm' | 'md' | 'lg';
  loading?: boolean;
  ref?: Ref<HTMLButtonElement>;
}) {
  return (
    <button
      {...rest}
      disabled={disabled || loading}
      className={cx(
        'inline-flex items-center justify-center gap-2 rounded-xl font-semibold transition',
        'disabled:cursor-not-allowed disabled:opacity-50 active:translate-y-px',
        size === 'sm' && 'px-3 py-1.5 text-sm',
        size === 'md' && 'px-4 py-2.5 text-sm',
        size === 'lg' && 'px-6 py-3.5 text-base',
        buttonStyles[variant],
        className,
      )}
    >
      {loading && <Spinner className="h-4 w-4" />}
      {children}
    </button>
  );
}

export function Spinner({ className = 'h-5 w-5' }: { className?: string }) {
  return (
    <span
      role="status"
      aria-label="Загрузка"
      className={cx('inline-block animate-spin rounded-full border-2 border-current border-t-transparent', className)}
    />
  );
}

export function Card({ className, children, style }: { className?: string; children: ReactNode; style?: CSSProperties }) {
  return <section className={cx('card p-5 sm:p-6', className)} style={style}>{children}</section>;
}

/**
 * Панель фильтров: ровная сетка с подписями над каждым полем.
 * Ширина колонок задаётся сеткой, а не самими контролами — поэтому
 * фильтры не «скачут» при изменении размера окна.
 */
export function FilterPanel({ children, columns = 5 }: { children: ReactNode; columns?: 3 | 4 | 5 }) {
  const cols =
    columns === 3 ? 'sm:grid-cols-2 lg:grid-cols-3' :
    columns === 4 ? 'sm:grid-cols-2 lg:grid-cols-4' :
    'sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-5';
  return (
    <div className={cx('mb-4 grid gap-3 rounded-xl border border-line/70 bg-paper-2/40 p-3', cols)}>
      {children}
    </div>
  );
}

export function Field({
  label,
  hint,
  error,
  children,
  htmlFor,
}: {
  label: ReactNode;
  hint?: ReactNode;
  error?: string | null;
  children: ReactNode;
  htmlFor?: string;
}) {
  return (
    <div className="space-y-1.5">
      <label htmlFor={htmlFor} className="flex items-baseline justify-between gap-3 text-sm font-medium text-ink-2">
        <span>{label}</span>
        {hint && <span className="text-xs font-normal text-ink-3">{hint}</span>}
      </label>
      {children}
      {error && <p className="text-xs text-stamp">{error}</p>}
    </div>
  );
}

export function TextInput({
  suffix,
  className,
  ...rest
}: InputHTMLAttributes<HTMLInputElement> & { suffix?: ReactNode }) {
  return (
    <div
      className={cx(
        'flex items-center rounded-xl border border-line bg-field transition',
        'focus-within:border-money focus-within:ring-2 focus-within:ring-money/15',
        className,
      )}
    >
      {/* 2 × 9px + 24px строки + 2px рамки обёртки = 44px, как у Select. */}
      <input
        {...rest}
        className="min-w-0 flex-1 bg-transparent px-3.5 py-[9px] text-ink outline-none placeholder:text-ink-3"
      />
      {suffix && <span className="pr-3.5 text-sm text-ink-3">{suffix}</span>}
    </div>
  );
}

export function Segmented<T extends string>({
  value,
  options,
  onChange,
  label,
}: {
  value: T;
  options: Array<{ value: T; label: ReactNode; hint?: string }>;
  onChange: (value: T) => void;
  label: string;
}) {
  const trackRef = useRef<HTMLDivElement>(null);
  const [pill, setPill] = useState<{ left: number; top: number; width: number; height: number } | null>(null);
  const activeIndex = options.findIndex((o) => o.value === value);

  // Индикатор скользит к активной кнопке; размеры меряем по DOM, а не на глаз.
  // Обе оси: на узких экранах трек складывается в колонку.
  const measure = useCallback(() => {
    const button = trackRef.current?.querySelectorAll<HTMLElement>('[role="radio"]')[activeIndex];
    if (button) {
      setPill({ left: button.offsetLeft, top: button.offsetTop, width: button.offsetWidth, height: button.offsetHeight });
    }
  }, [activeIndex]);

  useLayoutEffect(measure, [measure]);
  useEffect(() => {
    const track = trackRef.current;
    if (!track) return;
    const observer = new ResizeObserver(measure);
    observer.observe(track);
    return () => observer.disconnect();
  }, [measure]);

  return (
    <div
      ref={trackRef}
      role="radiogroup"
      aria-label={label}
      className="relative flex flex-col items-stretch gap-1 rounded-xl bg-paper-2 p-1 sm:grid sm:auto-cols-fr sm:grid-flow-col"
    >
      {pill && (
        <span
          aria-hidden="true"
          className="absolute left-0 top-0 rounded-lg bg-card shadow-sm transition-[translate,width,height] duration-200 ease-out"
          style={{ width: pill.width, height: pill.height, translate: `${pill.left}px ${pill.top}px` }}
        />
      )}
      {options.map((option) => {
        const selected = value === option.value;
        return (
          <button
            key={option.value}
            type="button"
            role="radio"
            aria-checked={selected}
            title={option.hint}
            onClick={() => onChange(option.value)}
            className={cx(
              'relative z-10 min-w-0 rounded-lg px-3 py-2 text-sm font-medium transition-colors',
              selected ? 'text-ink font-semibold' : 'text-ink-2 hover:text-ink',
            )}
          >
            {option.label}
          </button>
        );
      })}
    </div>
  );
}

export function Pagination({
  page,
  total,
  pageSize,
  onChange,
}: {
  page: number;
  total: number;
  pageSize: number;
  onChange: (page: number) => void;
}) {
  const totalPages = Math.max(1, Math.ceil(total / pageSize));
  if (total <= 0) return null;
  const hasPrev = page > 0;
  const hasNext = page < totalPages - 1;
  return (
    <div className="mt-4 flex flex-wrap items-center justify-between gap-3">
      <p className="text-sm text-ink-2">
        Всего: <span className="font-semibold text-ink">{total}</span>
      </p>
      <div className="flex items-center gap-2">
        <Button size="sm" variant="secondary" disabled={!hasPrev} onClick={() => onChange(page - 1)}>
          ← Предыдущая
        </Button>
        <span className="text-sm text-ink-2">Страница {page + 1} из {totalPages}</span>
        <Button size="sm" variant="secondary" disabled={!hasNext} onClick={() => onChange(page + 1)}>
          Следующая →
        </Button>
      </div>
    </div>
  );
}

export function Select<T extends string>({
  value,
  options,
  onChange,
  label,
  className,
}: {
  value: T;
  options: Array<{ value: T; label: ReactNode }>;
  onChange: (value: T) => void;
  label?: string;
  className?: string;
}) {
  const id = useId();
  return (
    // Ширина задаётся сеткой родителя; className добавляется, а не заменяет w-full,
    // чтобы привычные mt-*/basis-* не сбрасывали ширину поля.
    <div className={cx('w-full', className)}>
      {label && <label htmlFor={id} className="mb-1.5 block text-sm font-medium text-ink-2">{label}</label>}
      <div className="relative">
        <select
          id={id}
          value={value}
          onChange={(e) => onChange(e.target.value as T)}
          className="ui-select w-full rounded-xl border border-line bg-field pl-3.5 pr-10 text-ink outline-none focus:border-money focus:ring-2 focus:ring-money/15 transition"
        >
          {options.map((option) => (
            <option key={option.value} value={option.value}>{option.label}</option>
          ))}
        </select>
        <svg className="absolute right-3 top-1/2 -translate-y-1/2 h-4 w-4 text-ink-3 pointer-events-none" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
          <polyline points="6 9 12 15 18 9" />
        </svg>
      </div>
    </div>
  );
}

export function Badge({
  tone = 'neutral',
  children,
}: {
  tone?: 'neutral' | 'money' | 'stamp' | 'gold';
  children: ReactNode;
}) {
  const tones = {
    neutral: 'bg-paper-2 text-ink-2',
    money: 'bg-money-soft text-money-2',
    stamp: 'bg-stamp-soft text-stamp',
    gold: 'bg-gold-soft text-gold-ink',
  };
  return (
    <span className={cx('inline-flex max-w-full items-center gap-1 rounded-full px-2.5 py-0.5 text-xs font-semibold', tones[tone])}>
      {/* min-w-0 + truncate: длинный статус ужимается вместе с ячейкой, а не распирает таблицу. */}
      <span className="min-w-0 truncate">{children}</span>
    </span>
  );
}

/** Печать — фирменный элемент. */
export function Stamp({ children, tone = 'stamp', className }: { children: ReactNode; tone?: 'stamp' | 'money'; className?: string }) {
  return (
    <span
      aria-hidden="true"
      className={cx(
        'stamp-in pointer-events-none inline-block select-none rounded-md border-[3px] px-2.5 py-1',
        'font-display text-[11px] font-extrabold uppercase leading-tight tracking-widest opacity-80',
        tone === 'stamp' ? 'border-stamp text-stamp' : 'border-money text-money',
        className,
      )}
    >
      {children}
    </span>
  );
}

export function Alert({ tone = 'stamp', children, className }: { tone?: 'stamp' | 'money' | 'gold'; children: ReactNode; className?: string }) {
  const tones = {
    stamp: 'border-stamp/30 bg-stamp-soft text-stamp',
    money: 'border-money/30 bg-money-soft text-money-2',
    gold: 'border-gold/40 bg-gold-soft text-gold-ink',
  };
  return <div role="alert" className={cx('rounded-xl border px-4 py-3 text-sm', tones[tone], className)}>{children}</div>;
}

export function EmptyState({ title, text, action, emoji = '🧾' }: { title: string; text: ReactNode; action?: ReactNode; emoji?: string }) {
  return (
    <div className="flex flex-col items-center rounded-[var(--radius-card)] border-2 border-dashed border-line px-6 py-14 text-center">
      <div className="mb-4 text-4xl" aria-hidden="true">{emoji}</div>
      <h3 className="font-display text-lg font-bold">{title}</h3>
      <p className="mt-2 max-w-md text-sm text-ink-2">{text}</p>
      {action && <div className="mt-6">{action}</div>}
    </div>
  );
}

export function PageTitle({ eyebrow, title, children }: { eyebrow?: string; title: ReactNode; children?: ReactNode }) {
  return (
    <header className="mb-8 flex flex-wrap items-end justify-between gap-4">
      <div>
        {eyebrow && <p className="eyebrow mb-2">{eyebrow}</p>}
        <h1 className="font-display text-3xl font-bold tracking-tight sm:text-4xl">{title}</h1>
      </div>
      {children}
    </header>
  );
}

export function FileInput({
  value,
  onChange,
  onClear,
  className,
  accept,
  ...rest
}: InputHTMLAttributes<HTMLInputElement> & { value?: string; onClear?: () => void; accept?: string }) {
  const [fileName, setFileName] = useState(value);
  const inputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    setFileName(value);
  }, [value]);

  const handleChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (file) {
      setFileName(file.name);
      onChange?.(e);
    }
  };

  const handleClear = () => {
    setFileName('');
    if (inputRef.current) inputRef.current.value = '';
    onClear?.();
  };

  return (
    <div className={cx('relative flex items-center gap-3 rounded-xl border border-line bg-field transition', className)}>
      <label
        htmlFor={rest.id}
        className="flex-1 cursor-pointer px-3.5 py-2.5 text-ink-2"
      >
        {fileName ? (
          <span className="flex items-center gap-2 min-w-0">
            <svg viewBox="0 0 24 24" className="h-5 w-5 flex-shrink-0 text-ink-3" fill="none" stroke="currentColor" strokeWidth="1.8" aria-hidden="true">
              <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" />
              <polyline points="14 2 14 8 20 8" />
              <line x1="16" y1="13" x2="8" y2="13" />
              <line x1="16" y1="17" x2="8" y2="17" />
              <line x1="10" y1="9" x2="10" y2="9.01" />
            </svg>
            <span className="truncate">{fileName}</span>
          </span>
        ) : (
          <span className="text-ink-3">Файл не выбран</span>
        )}
        <input
          ref={inputRef}
          type="file"
          id={rest.id}
          accept={accept}
          className="absolute inset-0 w-full h-full opacity-0 cursor-pointer"
          aria-label={fileName ? `Выбран файл: ${fileName}` : 'Выбрать файл'}
          onChange={handleChange}
          {...rest}
        />
      </label>
      {fileName && onClear && (
        <button
          type="button"
          className="flex-shrink-0 rounded-lg px-2.5 py-1.5 text-xs font-medium text-ink-3 hover:bg-paper-2 hover:text-ink transition"
          onClick={handleClear}
          aria-label={`Убрать файл ${fileName}`}
        >
          Убрать
        </button>
      )}
    </div>
  );
}

/** Скелетон загрузки: блоки «страницы под грузом» вместо вечных спиннеров. */
export function Skeleton({ className }: { className?: string }) {
  return <div aria-hidden="true" className={cx('skeleton', className)} />;
}

/**
 * Число, докручивающееся от предыдущего значения к новому (rAF, ~0.5 c).
 * При prefers-reduced-motion значение ставится сразу, без анимации.
 */
export function AnimatedNumber({
  value,
  format,
  className,
}: {
  value: number;
  format: (n: number) => string;
  className?: string;
}) {
  const [display, setDisplay] = useState(value);
  const shownRef = useRef(value); // что реально видно сейчас — старт следующей анимации

  useEffect(() => {
    const from = shownRef.current;
    const to = value;
    if (from === to) return;
    if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
      shownRef.current = to;
      setDisplay(to);
      return;
    }
    let raf = 0;
    const startedAt = performance.now();
    const duration = 500;
    const tick = (now: number) => {
      const t = Math.min(1, (now - startedAt) / duration);
      const eased = 1 - Math.pow(1 - t, 3);
      const next = from + (to - from) * eased;
      shownRef.current = next;
      setDisplay(next);
      if (t < 1) raf = requestAnimationFrame(tick);
      else shownRef.current = to;
    };
    raf = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(raf); // прервано — next from останется на видимом значении
  }, [value]);

  return <span className={cx('num tabular-nums', className)}>{format(display)}</span>;
}

/**
 * Модальное подтверждение вместо нативного confirm(): карточка на токенах темы,
 * оверлей, Esc/клик мимо — отмена. Автофокус на «Отмене»: опасное действие
 * не должно срабатывать по случайному Enter. Скролл страницы блокируется.
 */
export function ConfirmDialog({
  open,
  title,
  children,
  confirmLabel = 'Подтвердить',
  cancelLabel = 'Отмена',
  danger = false,
  busy = false,
  onConfirm,
  onCancel,
}: {
  open: boolean;
  title: string;
  children: ReactNode;
  confirmLabel?: string;
  cancelLabel?: string;
  danger?: boolean;
  busy?: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}) {
  const cancelRef = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    if (!open) return;
    cancelRef.current?.focus();
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onCancel();
    };
    document.addEventListener('keydown', onKey);
    const prevOverflow = document.documentElement.style.overflow;
    document.documentElement.style.overflow = 'hidden';
    return () => {
      document.removeEventListener('keydown', onKey);
      document.documentElement.style.overflow = prevOverflow;
    };
  }, [open, onCancel]);

  if (!open) return null;

  return (
    <div
      className="overlay-in fixed inset-0 z-50 grid place-items-center bg-ink/55 p-4 backdrop-blur-[2px]"
      onMouseDown={(e) => {
        if (e.target === e.currentTarget) onCancel();
      }}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="confirm-dialog-title"
        className="dialog-in card w-full max-w-sm p-6"
      >
        <h2 id="confirm-dialog-title" className="font-display text-lg font-bold">{title}</h2>
        <div className="mt-2 text-sm text-ink-2">{children}</div>
        <div className="mt-6 flex flex-wrap justify-end gap-2">
          <Button ref={cancelRef} type="button" variant="secondary" disabled={busy} onClick={onCancel}>
            {cancelLabel}
          </Button>
          <Button type="button" variant={danger ? 'danger' : 'primary'} loading={busy} onClick={onConfirm}>
            {confirmLabel}
          </Button>
        </div>
      </div>
    </div>
  );
}
