import { Loader2 } from 'lucide-react'

export function Spinner({ size = 20, className = '', label }) {
  return (
    <span className={`inline-flex items-center gap-2 text-muted ${className}`} role="status">
      <Loader2 size={size} className="animate-spin" aria-hidden="true" />
      {label ? <span className="text-sm">{label}</span> : <span className="sr-only">Loading</span>}
    </span>
  )
}

export function Skeleton({ className = '', style }) {
  return <div style={style} className={`animate-pulse rounded-md bg-surface-2 ${className}`} aria-hidden="true" />
}

export function CardSkeleton({ lines = 3 }) {
  return (
    <div className="rounded-xl border border-line bg-surface p-5">
      <Skeleton className="mb-4 h-4 w-1/3" />
      {Array.from({ length: lines }).map((_, i) => (
        <Skeleton key={i} className={`mb-2 h-3 ${i === lines - 1 ? 'w-2/3' : 'w-full'}`} />
      ))}
    </div>
  )
}

export function PageSkeleton() {
  return (
    <div className="space-y-6" aria-busy="true">
      <Skeleton className="h-8 w-56" />
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
        {Array.from({ length: 4 }).map((_, i) => (
          <Skeleton key={i} className="h-28" />
        ))}
      </div>
      <Skeleton className="h-72" />
    </div>
  )
}

export default Spinner
