import { useEffect, useId } from 'react'
import { X } from 'lucide-react'

const WIDTHS = {
  sm: 'max-w-md',
  md: 'max-w-xl',
  lg: 'max-w-3xl',
  xl: 'max-w-5xl',
}

/**
 * Centered dialog, or a right-hand drawer when `drawer` is true.
 * Closes on Escape and on backdrop click.
 */
export default function Modal({ open, onClose, title, description, children, footer, size = 'md', drawer = false, closeDisabled = false }) {
  const titleId = useId()

  useEffect(() => {
    if (!open) return undefined
    const onKey = (e) => {
      if (e.key === 'Escape' && !closeDisabled) onClose?.()
    }
    document.addEventListener('keydown', onKey)
    const prev = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    return () => {
      document.removeEventListener('keydown', onKey)
      document.body.style.overflow = prev
    }
  }, [open, onClose, closeDisabled])

  if (!open) return null

  const panel = drawer
    ? `sr-slide-in ml-auto h-full w-full ${WIDTHS[size]} rounded-none sm:rounded-l-2xl`
    : `sr-fade-in m-auto max-h-[92vh] w-full ${WIDTHS[size]} rounded-2xl`

  return (
    <div className="fixed inset-0 z-50 flex" role="dialog" aria-modal="true" aria-labelledby={titleId}>
      <div
        className="absolute inset-0 bg-[#020a16]/60 backdrop-blur-[1px]"
        onClick={() => !closeDisabled && onClose?.()}
        aria-hidden="true"
      />
      <div className={`relative mx-4 flex flex-col border border-line bg-surface shadow-2xl sm:mx-auto ${drawer ? 'mx-0 sm:mx-0' : ''} ${panel}`}>
        <div className="flex items-start justify-between gap-4 border-b border-line px-5 py-4">
          <div className="min-w-0">
            <h2 id={titleId} className="truncate text-base font-semibold text-fg">
              {title}
            </h2>
            {description && <p className="mt-0.5 text-sm text-muted">{description}</p>}
          </div>
          <button
            type="button"
            onClick={onClose}
            disabled={closeDisabled}
            aria-label="Close dialog"
            className="rounded-lg p-1.5 text-muted hover:bg-surface-2 hover:text-fg disabled:opacity-50"
          >
            <X size={18} />
          </button>
        </div>
        <div className="min-h-0 flex-1 overflow-y-auto px-5 py-4">{children}</div>
        {footer && <div className="flex flex-wrap items-center justify-end gap-2 border-t border-line px-5 py-3">{footer}</div>}
      </div>
    </div>
  )
}
