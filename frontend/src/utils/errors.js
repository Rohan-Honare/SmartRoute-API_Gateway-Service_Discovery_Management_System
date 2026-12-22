/**
 * Extracts a human readable message from the contract error body
 * { timestamp, status, error, message, path, details }.
 */
export function getErrorMessage(err, fallback = 'Something went wrong. Please try again.') {
  if (!err) return fallback
  const data = err.response?.data
  if (data && typeof data === 'object') {
    if (data.details && typeof data.details === 'object') {
      const parts = Object.entries(data.details).map(([field, msg]) => `${field}: ${msg}`)
      if (parts.length) {
        return `${data.message || 'Validation failed'} (${parts.join('; ')})`
      }
    }
    if (data.message) return data.message
    if (data.error) return data.error
  }
  if (typeof data === 'string' && data.trim() && data.length < 300) return data
  if (err.code === 'ECONNABORTED') return 'The request timed out. Please try again.'
  if (err.request && !err.response) return 'Cannot reach the server. Check your connection and that the gateway is running.'
  return err.message || fallback
}

/** Returns a { field: message } map from a validation error body, or an empty object. */
export function getFieldErrors(err) {
  const details = err?.response?.data?.details
  if (details && typeof details === 'object') return details
  return {}
}

export function getStatus(err) {
  return err?.response?.status
}
