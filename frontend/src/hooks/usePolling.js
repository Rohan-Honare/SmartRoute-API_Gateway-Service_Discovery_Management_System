import { useEffect, useRef } from 'react'

/** Calls `callback` every `intervalMs` while `enabled` is true (pauses while the tab is hidden). */
export default function usePolling(callback, intervalMs = 10000, enabled = true) {
  const saved = useRef(callback)
  useEffect(() => {
    saved.current = callback
  }, [callback])

  useEffect(() => {
    if (!enabled) return undefined
    const id = setInterval(() => {
      if (typeof document !== 'undefined' && document.hidden) return
      saved.current()
    }, intervalMs)
    return () => clearInterval(id)
  }, [intervalMs, enabled])
}
