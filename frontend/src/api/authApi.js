import client from './client'

export const authApi = {
  login: (email, password) =>
    client.post('/api/auth/login', { email, password }).then((r) => r.data),
  register: (payload) => client.post('/api/auth/register', payload).then((r) => r.data),
}
