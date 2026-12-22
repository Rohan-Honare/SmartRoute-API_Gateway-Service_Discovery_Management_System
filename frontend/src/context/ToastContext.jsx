import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react'
import { TOAST_EVENT } from '../api/client'
import { getErrorMessage } from '../utils/errors'

const ToastContext = createContext(null)

export function ToastProvider({ children }) {
  const [toasts, setToasts] = useState([])
  const idRef = useRef(0)

  const dismiss = useCallback((id) => {
    setToasts((prev) => prev.filter((t) => t.id !== id))
  }, [])

  const push = useCallback(
    (type, message, duration = 4500) => {
      idRef.current += 1
      const id = idRef.current
      setToasts((prev) => {
        // avoid stacking identical consecutive messages
        if (prev.some((t) => t.message === message && t.type === type)) return prev
        return [...prev.slice(-3), { id, type, message }]
      })
      if (duration > 0) setTimeout(() => dismiss(id), duration)
      return id
    },
    [dismiss],
  )

  useEffect(() => {
    const handler = (e) => {
      const { type, message } = e.detail || {}
      if (message) push(type || 'info', message)
    }
    window.addEventListener(TOAST_EVENT, handler)
    return () => window.removeEventListener(TOAST_EVENT, handler)
  }, [push])

  const api = useMemo(
    () => ({
      success: (m) => push('success', m),
      error: (m) => push('error', m, 6500),
      info: (m) => push('info', m),
      // Shows an API error unless the Axios interceptor already toasted it (429, 503, 401).
      apiError: (err, fallback) => {
        if (err?.toasted) return
        push('error', getErrorMessage(err, fallback), 6500)
      },
      dismiss,
    }),
    [push, dismiss],
  )

  return <ToastContext.Provider value={{ toasts, ...api }}>{children}</ToastContext.Provider>
}

export function useToast() {
  const ctx = useContext(ToastContext)
  if (!ctx) throw new Error('useToast must be used within ToastProvider')
  return ctx
}
