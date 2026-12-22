import { useCallback, useEffect, useRef, useState } from 'react'

/**
 * Runs `fn` whenever `deps` change and exposes { data, loading, error, reload, lastUpdated }.
 * `reload({ silent: true })` refreshes without flipping back to the loading state
 * (used for polling). Out-of-date responses are ignored.
 */
export default function useAsync(fn, deps = [], { enabled = true } = {}) {
  const [state, setState] = useState({ data: null, loading: enabled, error: null, lastUpdated: null })
  const fnRef = useRef(fn)
  const seq = useRef(0)

  useEffect(() => {
    fnRef.current = fn
  })

  const run = useCallback(async ({ silent = false } = {}) => {
    const id = ++seq.current
    if (!silent) setState((s) => ({ ...s, loading: true, error: null }))
    try {
      const data = await fnRef.current({ silent })
      if (id !== seq.current) return
      setState({ data, loading: false, error: null, lastUpdated: new Date() })
    } catch (error) {
      if (id !== seq.current) return
      // keep the old data visible during a failed background refresh
      setState((s) => ({ ...s, loading: false, error: silent && s.data ? null : error }))
    }
  }, [])

  useEffect(() => {
    if (!enabled) {
      setState((s) => ({ ...s, loading: false }))
      return undefined
    }
    run()
    return () => {
      seq.current += 1
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [enabled, run, ...deps])

  const reload = useCallback((opts) => run(opts), [run])
  const setData = useCallback((updater) => {
    setState((s) => ({ ...s, data: typeof updater === 'function' ? updater(s.data) : updater }))
  }, [])

  return { ...state, reload, setData }
}
