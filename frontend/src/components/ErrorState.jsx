import { AlertCircle, RefreshCw } from 'lucide-react'
import Button from './Button'
import { getErrorMessage } from '../utils/errors'

export default function ErrorState({ error, message, onRetry, title = 'Unable to load data', compact = false }) {
  const text = message || getErrorMessage(error)
  return (
    <div
      role="alert"
      className={`flex flex-col items-center justify-center rounded-xl border border-danger/30 bg-danger-soft/40 text-center ${
        compact ? 'p-5' : 'p-10'
      }`}
    >
      <AlertCircle className="mb-3 text-danger" size={compact ? 24 : 32} aria-hidden="true" />
      <h3 className="text-base font-semibold text-fg">{title}</h3>
      <p className="mt-1 max-w-md text-sm text-muted">{text}</p>
      {onRetry && (
        <Button variant="secondary" size="sm" icon={RefreshCw} onClick={onRetry} className="mt-4">
          Retry
        </Button>
      )}
    </div>
  )
}
