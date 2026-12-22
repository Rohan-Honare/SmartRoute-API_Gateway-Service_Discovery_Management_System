import client from './client'
import { cleanParams } from '../utils/formatters'

const BASE = '/api/admin/monitoring'

// `silent` suppresses the global 429/503 toasts so that background polling does not spam the user.
const get = (path, params, silent) =>
  client.get(`${BASE}${path}`, { params: cleanParams(params), silent: Boolean(silent) }).then((r) => r.data)

export const monitoringApi = {
  services: (silent) => get('/services', {}, silent),
  summary: (hours = 24, silent) => get('/summary', { hours }, silent),
  traffic: (hours = 24, intervalMinutes = 60, silent) => get('/traffic', { hours, intervalMinutes }, silent),
  serviceStats: (hours = 24, silent) => get('/service-stats', { hours }, silent),
  statusCodes: (hours = 24, silent) => get('/status-codes', { hours }, silent),
  topEndpoints: (hours = 24, limit = 10, sort = 'requests', silent) =>
    get('/top-endpoints', { hours, limit, sort }, silent),
  logs: (params, silent) => get('/logs', params, silent),
}
