import client from './client'
import { cleanParams } from '../utils/formatters'

export const ordersApi = {
  create: (payload) => client.post('/api/orders', payload).then((r) => r.data),
  my: (params) => client.get('/api/orders/my', { params: cleanParams(params) }).then((r) => r.data),
  list: (params) => client.get('/api/orders', { params: cleanParams(params) }).then((r) => r.data),
  get: (id) => client.get(`/api/orders/${id}`).then((r) => r.data),
  cancel: (id) => client.put(`/api/orders/${id}/cancel`).then((r) => r.data),
  updateStatus: (id, status) => client.put(`/api/orders/${id}/status`, { status }).then((r) => r.data),
}
