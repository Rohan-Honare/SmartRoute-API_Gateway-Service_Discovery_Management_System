const inrFormatter = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
})

const numberFormatter = new Intl.NumberFormat('en-IN')

function toDate(value) {
  if (!value) return null
  const d = value instanceof Date ? value : new Date(value)
  return Number.isNaN(d.getTime()) ? null : d
}

export function formatMoney(value) {
  if (value === null || value === undefined || value === '') return '-'
  const n = Number(value)
  return Number.isNaN(n) ? '-' : inrFormatter.format(n)
}

export function formatNumber(value) {
  if (value === null || value === undefined || value === '') return '-'
  const n = Number(value)
  return Number.isNaN(n) ? '-' : numberFormatter.format(n)
}

export function formatPercent(value, digits = 2) {
  if (value === null || value === undefined || value === '') return '-'
  const n = Number(value)
  return Number.isNaN(n) ? '-' : `${n.toFixed(digits).replace(/\.?0+$/, '')}%`
}

export function formatDateTime(value) {
  const d = toDate(value)
  if (!d) return '-'
  return d.toLocaleString('en-IN', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  })
}

export function formatDate(value) {
  const d = toDate(value)
  if (!d) return '-'
  return d.toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' })
}

export function formatTime(value) {
  const d = toDate(value)
  if (!d) return '-'
  return d.toLocaleTimeString('en-IN', { hour: '2-digit', minute: '2-digit', second: '2-digit' })
}

export function formatBucket(value, intervalMinutes) {
  const d = toDate(value)
  if (!d) return ''
  if (intervalMinutes >= 1440) {
    return d.toLocaleDateString('en-IN', { day: '2-digit', month: 'short' })
  }
  if (intervalMinutes >= 360) {
    return d.toLocaleString('en-IN', { day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit' })
  }
  return d.toLocaleTimeString('en-IN', { hour: '2-digit', minute: '2-digit' })
}

export function formatRelative(value) {
  const d = toDate(value)
  if (!d) return '-'
  const diff = Math.round((Date.now() - d.getTime()) / 1000)
  if (diff < 0) return 'just now'
  if (diff < 5) return 'just now'
  if (diff < 60) return `${diff}s ago`
  if (diff < 3600) return `${Math.floor(diff / 60)}m ago`
  if (diff < 86400) return `${Math.floor(diff / 3600)}h ago`
  return `${Math.floor(diff / 86400)}d ago`
}

export function formatDuration(ms) {
  if (ms === null || ms === undefined || ms === '') return '-'
  const n = Number(ms)
  if (Number.isNaN(n)) return '-'
  if (n < 1000) return `${Math.round(n * 10) / 10} ms`
  if (n < 60000) return `${(n / 1000).toFixed(2)} s`
  const minutes = Math.floor(n / 60000)
  const seconds = Math.round((n % 60000) / 1000)
  return `${minutes}m ${seconds}s`
}

export function formatSeconds(seconds) {
  if (seconds === null || seconds === undefined) return '-'
  return `${seconds}s`
}

export function titleCase(value) {
  if (!value) return ''
  return String(value)
    .toLowerCase()
    .split('_')
    .map((w) => w.charAt(0).toUpperCase() + w.slice(1))
    .join(' ')
}

export function newIdempotencyKey() {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID()
  }
  return `${Date.now().toString(16)}-${Math.random().toString(16).slice(2)}-${Math.random().toString(16).slice(2)}`
}

export function cleanParams(params) {
  const out = {}
  Object.entries(params || {}).forEach(([k, v]) => {
    if (v !== '' && v !== null && v !== undefined) out[k] = v
  })
  return out
}
