import { TONE_DOT, statusTone } from '../utils/status'
import { titleCase } from '../utils/formatters'

export default function StatusDot({ status, tone, label, live = false, showLabel = true, className = '' }) {
  const t = tone || statusTone(status)
  const text = label || titleCase(status) || 'Unknown'
  return (
    <span className={`inline-flex items-center gap-2 text-sm ${className}`}>
      <span
        className={`inline-block h-2.5 w-2.5 shrink-0 rounded-full ${TONE_DOT[t]} ${live && t === 'success' ? 'sr-dot-live' : ''}`}
        aria-hidden="true"
      />
      {showLabel ? <span className="text-fg">{text}</span> : <span className="sr-only">{text}</span>}
    </span>
  )
}
