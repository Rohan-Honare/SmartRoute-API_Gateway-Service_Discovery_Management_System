// Maps status strings to semantic tones: success | warning | danger | info | neutral
const TONES = {
  UP: 'success',
  SUCCESS: 'success',
  PAID: 'success',
  DELIVERED: 'success',
  ACTIVE: 'success',
  ENABLED: 'success',
  DEGRADED: 'warning',
  CREATED: 'info',
  SHIPPED: 'info',
  STARTING: 'warning',
  PAYMENT_FAILED: 'danger',
  FAILED: 'danger',
  DOWN: 'danger',
  UNREACHABLE: 'danger',
  CANCELLED: 'neutral',
  OFFLINE: 'neutral',
  UNKNOWN: 'neutral',
  OUT_OF_SERVICE: 'warning',
  DISABLED: 'danger',
  INACTIVE: 'neutral',
  ADMIN: 'info',
  USER: 'neutral',
}

export function statusTone(status) {
  if (!status) return 'neutral'
  return TONES[String(status).toUpperCase()] || 'neutral'
}

export function httpStatusTone(code) {
  const n = Number(code)
  if (n >= 500) return 'danger'
  if (n >= 400) return 'warning'
  if (n >= 300) return 'info'
  if (n >= 200) return 'success'
  return 'neutral'
}

export const TONE_BADGE = {
  success: 'bg-success-soft text-success',
  warning: 'bg-warning-soft text-warning',
  danger: 'bg-danger-soft text-danger',
  info: 'bg-info-soft text-info',
  neutral: 'bg-neutral-soft text-neutral',
}

export const TONE_DOT = {
  success: 'bg-success text-success',
  warning: 'bg-warning text-warning',
  danger: 'bg-danger text-danger',
  info: 'bg-info text-info',
  neutral: 'bg-dot-neutral text-dot-neutral',
}

export const TONE_TEXT = {
  success: 'text-success',
  warning: 'text-warning',
  danger: 'text-danger',
  info: 'text-info',
  neutral: 'text-muted',
}

export const ORDER_STATUSES = ['CREATED', 'PAID', 'PAYMENT_FAILED', 'SHIPPED', 'DELIVERED', 'CANCELLED']
export const PAYMENT_STATUSES = ['SUCCESS', 'FAILED']
export const PAYMENT_METHODS = ['CARD', 'UPI', 'NET_BANKING', 'WALLET']

// Admin-allowed next statuses according to the order state machine (limited to SHIPPED, DELIVERED, CANCELLED)
export function nextAdminStatuses(status) {
  switch (status) {
    case 'CREATED':
    case 'PAYMENT_FAILED':
      return ['CANCELLED']
    case 'PAID':
      return ['SHIPPED']
    case 'SHIPPED':
      return ['DELIVERED']
    default:
      return []
  }
}
