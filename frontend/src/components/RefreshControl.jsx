import { Pause, Play, RefreshCw } from 'lucide-react'
import Button from './Button'
import { formatTime } from '../utils/formatters'

/** Auto-refresh toggle, manual refresh button and "last updated" text for monitoring pages. */
export default function RefreshControl({ auto, onToggle, onRefresh, lastUpdated, intervalSeconds = 10, refreshing = false }) {
  return (
    <div className="flex flex-wrap items-center gap-2">
      <span className="text-xs text-muted" aria-live="polite">
        Updated {lastUpdated ? formatTime(lastUpdated) : '-'}
        {auto ? ` (every ${intervalSeconds}s)` : ' (paused)'}
      </span>
      <Button variant="secondary" size="sm" icon={auto ? Pause : Play} onClick={onToggle} aria-pressed={auto}>
        {auto ? 'Pause' : 'Resume'}
      </Button>
      <Button variant="secondary" size="sm" icon={RefreshCw} onClick={onRefresh} loading={refreshing}>
        Refresh
      </Button>
    </div>
  )
}
