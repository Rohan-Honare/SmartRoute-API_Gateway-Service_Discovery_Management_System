import { Fragment, useState } from 'react'
import { ChevronDown, ChevronRight } from 'lucide-react'
import { Skeleton } from './Spinner'
import EmptyState from './EmptyState'
import ErrorState from './ErrorState'
import Pagination from './Pagination'

/**
 * columns: [{ key, header, render?(row), className?, headerClassName? }]
 * pagination: { page, size, totalElements, totalPages, onPageChange, onSizeChange? }
 * renderExpanded(row) adds an expand toggle column and an expandable detail row.
 */
export default function DataTable({
  columns,
  rows,
  rowKey = 'id',
  loading = false,
  error,
  onRetry,
  pagination,
  onRowClick,
  renderExpanded,
  emptyTitle = 'No results',
  emptyDescription = 'Try adjusting your search or filters.',
  emptyAction,
  emptyIcon,
  skeletonRows = 6,
  dense = false,
}) {
  const [expanded, setExpanded] = useState(() => new Set())
  const getKey = (row, i) => (typeof rowKey === 'function' ? rowKey(row) : row[rowKey] ?? i)
  const colSpan = columns.length + (renderExpanded ? 1 : 0)
  const cellPad = dense ? 'px-4 py-2' : 'px-4 py-3'

  const toggle = (key) =>
    setExpanded((prev) => {
      const next = new Set(prev)
      if (next.has(key)) next.delete(key)
      else next.add(key)
      return next
    })

  if (error && !loading) {
    return <ErrorState error={error} onRetry={onRetry} />
  }

  const showEmpty = !loading && (!rows || rows.length === 0)

  return (
    <div className="overflow-hidden rounded-xl border border-line bg-surface">
      <div className="overflow-x-auto">
        <table className="w-full min-w-[640px] border-collapse text-left text-sm">
          <thead>
            <tr className="border-b border-line bg-surface-2/60">
              {renderExpanded && <th className="w-10 px-2" aria-label="Expand" />}
              {columns.map((c) => (
                <th
                  key={c.key}
                  scope="col"
                  className={`whitespace-nowrap px-4 py-2.5 text-xs font-semibold uppercase tracking-wide text-muted ${c.headerClassName || ''}`}
                >
                  {c.header}
                </th>
              ))}
            </tr>
          </thead>
          <tbody className="divide-y divide-line">
            {loading &&
              Array.from({ length: skeletonRows }).map((_, i) => (
                <tr key={`sk-${i}`}>
                  {renderExpanded && <td className="px-2" />}
                  {columns.map((c) => (
                    <td key={c.key} className={cellPad}>
                      <Skeleton className="h-4 w-full max-w-[160px]" />
                    </td>
                  ))}
                </tr>
              ))}
            {!loading &&
              rows?.map((row, i) => {
                const key = getKey(row, i)
                const isOpen = expanded.has(key)
                return (
                  <Fragment key={key}>
                    <tr
                      className={`transition-colors hover:bg-surface-2/50 ${onRowClick ? 'cursor-pointer' : ''}`}
                      onClick={onRowClick ? () => onRowClick(row) : undefined}
                    >
                      {renderExpanded && (
                        <td className="w-10 px-2 text-center">
                          <button
                            type="button"
                            aria-label={isOpen ? 'Collapse row' : 'Expand row'}
                            aria-expanded={isOpen}
                            onClick={(e) => {
                              e.stopPropagation()
                              toggle(key)
                            }}
                            className="rounded p-1 text-muted hover:bg-surface-2 hover:text-fg"
                          >
                            {isOpen ? <ChevronDown size={16} /> : <ChevronRight size={16} />}
                          </button>
                        </td>
                      )}
                      {columns.map((c) => (
                        <td key={c.key} className={`${cellPad} align-middle text-fg ${c.className || ''}`}>
                          {c.render ? c.render(row) : row[c.key] ?? '-'}
                        </td>
                      ))}
                    </tr>
                    {renderExpanded && isOpen && (
                      <tr className="bg-surface-2/40">
                        <td colSpan={colSpan} className="px-4 py-4">
                          {renderExpanded(row)}
                        </td>
                      </tr>
                    )}
                  </Fragment>
                )
              })}
          </tbody>
        </table>
      </div>
      {showEmpty && <EmptyState icon={emptyIcon} title={emptyTitle} description={emptyDescription} action={emptyAction} />}
      {pagination && !showEmpty && <Pagination {...pagination} />}
    </div>
  )
}
