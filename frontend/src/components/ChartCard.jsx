import { Skeleton } from './Spinner'
import ErrorState from './ErrorState'
import EmptyState from './EmptyState'
import { BarChart3 } from 'lucide-react'

export default function ChartCard({
  title,
  subtitle,
  actions,
  loading = false,
  error,
  onRetry,
  empty = false,
  emptyText = 'No data for this period yet.',
  height = 280,
  children,
  className = '',
}) {
  return (
    <section className={`rounded-xl border border-line bg-surface p-4 sm:p-5 ${className}`}>
      <div className="mb-4 flex flex-wrap items-start justify-between gap-2">
        <div className="min-w-0">
          <h2 className="text-sm font-semibold text-fg">{title}</h2>
          {subtitle && <p className="mt-0.5 text-xs text-muted">{subtitle}</p>}
        </div>
        {actions}
      </div>
      {loading ? (
        <Skeleton style={{ height }} className="w-full" />
      ) : error ? (
        <ErrorState error={error} onRetry={onRetry} compact />
      ) : empty ? (
        <EmptyState icon={BarChart3} title="No data" description={emptyText} />
      ) : (
        <div style={{ height }} className="w-full min-w-0">
          {children}
        </div>
      )}
    </section>
  )
}
