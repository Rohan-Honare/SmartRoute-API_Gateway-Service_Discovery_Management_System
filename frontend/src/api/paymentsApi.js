import client from './client'
import { cleanParams } from '../utils/formatters'

export const paymentsApi = {
  // Returns the full axios response so callers can distinguish 201 (new) from 200 (idempotent replay).
  create: (payload, idempotencyKey) =>
    client.post('/api/payments', payload, {
      headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {},
    }),
  my: (params) => client.get('/api/payments/my', { params: cleanParams(params) }).then((r) => r.data),
  list: (params) => client.get('/api/payments', { params: cleanParams(params) }).then((r) => r.data),
  get: (id) => client.get(`/api/payments/${id}`).then((r) => r.data),
  byOrder: (orderId) => client.get(`/api/payments/order/${orderId}`).then((r) => r.data),
}
