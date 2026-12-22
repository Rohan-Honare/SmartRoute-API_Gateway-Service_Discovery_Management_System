import axios from 'axios'

export const TOKEN_KEY = 'smartroute.token'
export const USER_KEY = 'smartroute.user'
export const LOGOUT_EVENT = 'smartroute:logout'
export const TOAST_EVENT = 'smartroute:toast'

export const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080').replace(/\/+$/, '')

export function readToken() {
  try {
    return localStorage.getItem(TOKEN_KEY)
  } catch {
    return null
  }
}

export function readUser() {
  try {
    const raw = localStorage.getItem(USER_KEY)
    return raw ? JSON.parse(raw) : null
  } catch {
    return null
  }
}

export function storeSession(token, user) {
  try {
    localStorage.setItem(TOKEN_KEY, token)
    localStorage.setItem(USER_KEY, JSON.stringify(user))
  } catch {
    // storage unavailable: session lives only for this page load
  }
}

export function storeUser(user) {
  try {
    localStorage.setItem(USER_KEY, JSON.stringify(user))
  } catch {
    // ignore
  }
}

export function clearSession() {
  try {
    localStorage.removeItem(TOKEN_KEY)
    localStorage.removeItem(USER_KEY)
  } catch {
    // ignore
  }
}

function emitToast(type, message) {
  window.dispatchEvent(new CustomEvent(TOAST_EVENT, { detail: { type, message } }))
}

const client = axios.create({
  baseURL: API_BASE_URL,
  timeout: 15000,
  headers: { Accept: 'application/json' },
})

client.interceptors.request.use((config) => {
  const token = readToken()
  if (token) {
    config.headers = config.headers || {}
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

const AUTH_PATHS = ['/api/auth/login', '/api/auth/register']

client.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error.response?.status
    const config = error.config || {}
    const url = config.url || ''
    const isAuthRequest = AUTH_PATHS.some((p) => url.includes(p))

    if (status === 401 && !isAuthRequest) {
      // Session is invalid or expired: clear it. AuthContext reacts to the event and
      // ProtectedRoute redirects to /login (the login page itself is public, so no loop).
      const hadSession = Boolean(readToken())
      clearSession()
      if (hadSession) {
        window.dispatchEvent(new Event(LOGOUT_EVENT))
        emitToast('error', 'Your session has expired. Please sign in again.')
      }
      error.toasted = true
    } else if (!config.silent) {
      if (status === 429) {
        emitToast('error', 'Too many requests. Please wait a moment.')
        error.toasted = true
      } else if (status === 503) {
        const msg = error.response?.data?.message || 'Service temporarily unavailable.'
        emitToast('error', msg)
        error.toasted = true
      }
    }
    return Promise.reject(error)
  },
)

export default client
