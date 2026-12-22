import { TONE_BADGE, statusTone, httpStatusTone } from '../utils/status'
import { titleCase } from '../utils/formatters'

export default function StatusBadge({ status, tone, label, className = '' }) {
  const t = tone || statusTone(status)
  return (
    <span
      className={`inline-flex items-center whitespace-nowrap rounded-full px-2.5 py-0.5 text-xs font-medium ${TONE_BADGE[t]} ${className}`}
    >
      {label || titleCase(status) || 'Unknown'}
    </span>
  )
}

export function HttpStatusBadge({ code }) {
  return <StatusBadge tone={httpStatusTone(code)} label={String(code)} className="font-mono" />
}
