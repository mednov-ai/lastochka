import { useEffect, useId, useRef, useState } from 'react';

export function CopyField({
  label,
  action,
  value,
  copied = 'Скопировано',
}: {
  label: string;
  action: string;
  value: string;
  copied?: string;
}) {
  const id = useId();
  const input = useRef<HTMLInputElement>(null);
  const [feedback, setFeedback] = useState<'copied' | 'manual' | null>(null);
  useEffect(() => {
    if (feedback !== 'copied') return;
    const timer = window.setTimeout(() => setFeedback(null), 2200);
    return () => window.clearTimeout(timer);
  }, [feedback]);
  async function copy() {
    try {
      await navigator.clipboard.writeText(value);
      setFeedback('copied');
    } catch {
      input.current?.focus();
      input.current?.select();
      setFeedback('manual');
    }
  }
  return (
    <div className="vk-copy-field">
      <label htmlFor={id}>{label}</label>
      <div className="vk-copy-row">
        <input
          ref={input}
          id={id}
          name={id}
          readOnly
          value={value}
          spellCheck={false}
          autoComplete="off"
          onFocus={(event) => event.currentTarget.select()}
        />
        <button
          type="button"
          className="vk-copy-action"
          aria-label={action}
          title={feedback === 'copied' ? 'Скопировано' : action}
          onClick={() => void copy()}
        >
          <svg
            aria-hidden="true"
            width="18"
            height="18"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            strokeWidth="1.7"
            strokeLinecap="round"
            strokeLinejoin="round"
          >
            {feedback === 'copied' ? (
              <path d="m5 12 4 4L19 6" />
            ) : (
              <>
                <rect x="8" y="8" width="12" height="13" rx="2" />
                <path d="M15 8V5a2 2 0 0 0-2-2H5a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h3" />
              </>
            )}
          </svg>
        </button>
      </div>
      <span
        role="status"
        className={
          feedback === 'manual' || (feedback === 'copied' && copied !== 'Скопировано')
            ? 'vk-copy-hint'
            : 'visually-hidden'
        }
      >
        {feedback === 'copied'
          ? copied
          : feedback === 'manual'
            ? 'Значение выделено. Скопируйте его вручную.'
            : ''}
      </span>
    </div>
  );
}
