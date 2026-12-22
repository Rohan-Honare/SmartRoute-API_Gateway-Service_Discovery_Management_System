import { ChevronLeft, ChevronRight } from 'lucide-react'
import { formatNumber } from '../utils/formatters'

export default function Pagination({ page, size, totalElements, totalPages, onPageChange, onSizeChange, sizes = [10, 20, 50] }) {
  if (totalElements === undefined || totalElements === null) return null
  const from = totalElements === 0 ? 0 : page * size + 1
  const to = Math.min((page + 1) * size, totalElements)
  const last = Math.max(totalPages - 1, 0)
  const btn =
    'inline-flex h-8 w-8 items-center justify-center rounded-lg border border-line bg-surface text-fg transition-colors hover:bg-surface-2 disabled:cursor-not-allowed disabled:opacity-40'

  return (
    <div className="flex flex-col items-center justify-between gap-3 border-t border-line px-4 py-3 text-sm text-muted sm:flex-row">
      <p>
        Showing <span className="font-medium text-fg">{formatNumber(from)}</span>-
        <span className="font-medium text-fg">{formatNumber(to)}</span> of{' '}
        <span className="font-medium text-fg">{formatNumber(totalElements)}</span>
      </p>
      <div className="flex items-center gap-3">
        {onSizeChange && (
          <label className="flex items-center gap-2">
            <span className="hidden sm:inline">Rows</span>
            <select
              aria-label="Rows per page"
              value={size}
              onChange={(e) => onSizeChange(Number(e.target.value))}
              className="h-8 rounded-lg border border-line bg-surface px-2 text-sm text-fg"
            >
              {sizes.map((s) => (
                <option key={s} value={s}>
                  {s}
                </option>
              ))}
            </select>
          </label>
        )}
        <div className="flex items-center gap-1.5">
          <button type="button" className={btn} onClick={() => onPageChange(page - 1)} disabled={page <= 0} aria-label="Previous page">
            <ChevronLeft size={16} />
          </button>
          <span className="min-w-[5.5rem] text-center">
            Page <span className="font-medium text-fg">{page + 1}</span> of {Math.max(totalPages, 1)}
          </span>
          <button type="button" className={btn} onClick={() => onPageChange(page + 1)} disabled={page >= last} aria-label="Next page">
            <ChevronRight size={16} />
          </button>
        </div>
      </div>
    </div>
  )
}
