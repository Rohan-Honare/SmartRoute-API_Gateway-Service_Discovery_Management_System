import client from './client'
import { cleanParams } from '../utils/formatters'

export const usersApi = {
  me: () => client.get('/api/users/me').then((r) => r.data),
  updateMe: (payload) => client.put('/api/users/me', payload).then((r) => r.data),
  changePassword: (payload) => client.put('/api/users/me/password', payload).then((r) => r.data),
  list: (params) => client.get('/api/users', { params: cleanParams(params) }).then((r) => r.data),
  get: (id) => client.get(`/api/users/${id}`).then((r) => r.data),
  setRoles: (id, roles) => client.put(`/api/users/${id}/roles`, { roles }).then((r) => r.data),
  setStatus: (id, enabled) => client.put(`/api/users/${id}/status`, { enabled }).then((r) => r.data),
  remove: (id) => client.delete(`/api/users/${id}`).then((r) => r.data),
  roles: () => client.get('/api/roles').then((r) => r.data),
}
