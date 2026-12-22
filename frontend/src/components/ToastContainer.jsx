import { AlertCircle, CheckCircle2, Info, X } from 'lucide-react'
import { useToast } from '../context/ToastContext'

const STYLES = {
  success: { icon: CheckCircle2, cls: 'text-success' },
  error: { icon: AlertCircle, cls: 'text-danger' },
  info: { icon: Info, cls: 'text-info' },
}

export default function ToastContainer() {
  const { toasts, dismiss } = useToast()
  return (
    <div
      className="pointer-events-none fixed inset-x-4 bottom-4 z-[60] flex flex-col items-end gap-2 sm:inset-x-auto sm:right-4"
      aria-live="polite"
    >
      {toasts.map((t) => {
        const s = STYLES[t.type] || STYLES.info
        const Icon = s.icon
        return (
          <div
            key={t.id}
            role="status"
            className="sr-fade-in pointer-events-auto flex w-full max-w-sm items-start gap-3 rounded-xl border border-line bg-surface p-3 shadow-lg"
          >
            <Icon size={18} className={`mt-0.5 shrink-0 ${s.cls}`} aria-hidden="true" />
            <p className="min-w-0 flex-1 break-words text-sm text-fg">{t.message}</p>
            <button
              type="button"
              onClick={() => dismiss(t.id)}
              aria-label="Dismiss notification"
              className="rounded p-0.5 text-muted hover:text-fg"
            >
              <X size={14} />
            </button>
          </div>
        )
      })}
    </div>
  )
}
