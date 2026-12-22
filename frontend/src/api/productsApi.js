import client from './client'
import { cleanParams } from '../utils/formatters'

export const productsApi = {
  list: (params) => client.get('/api/products', { params: cleanParams(params) }).then((r) => r.data),
  get: (id) => client.get(`/api/products/${id}`).then((r) => r.data),
  create: (payload) => client.post('/api/products', payload).then((r) => r.data),
  update: (id, payload) => client.put(`/api/products/${id}`, payload).then((r) => r.data),
  remove: (id) => client.delete(`/api/products/${id}`).then((r) => r.data),
  categories: () => client.get('/api/categories').then((r) => r.data),
  createCategory: (payload) => client.post('/api/categories', payload).then((r) => r.data),
  updateCategory: (id, payload) => client.put(`/api/categories/${id}`, payload).then((r) => r.data),
  removeCategory: (id) => client.delete(`/api/categories/${id}`).then((r) => r.data),
}
