import { Skeleton } from './Spinner'
import { TONE_TEXT } from '../utils/status'

export default function StatCard({ label, value, hint, icon: Icon, tone = 'neutral', loading = false }) {
  return (
    <div className="rounded-xl border border-line bg-surface p-4 sm:p-5">
      <div className="flex items-start justify-between gap-3">
        <p className="text-sm font-medium text-muted">{label}</p>
        {Icon && (
          <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-surface-2 text-accent">
            <Icon size={18} aria-hidden="true" />
          </span>
        )}
      </div>
      {loading ? (
        <>
          <Skeleton className="mt-3 h-8 w-24" />
          <Skeleton className="mt-2 h-3 w-32" />
        </>
      ) : (
        <>
          <p className={`mt-2 text-2xl font-semibold tracking-tight sm:text-3xl ${tone === 'neutral' ? 'text-fg' : TONE_TEXT[tone]}`}>
            {value}
          </p>
          {hint && <p className="mt-1 text-xs text-muted">{hint}</p>}
        </>
      )}
    </div>
  )
}
