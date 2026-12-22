import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react'
import { authApi } from '../api/authApi'
import {
  LOGOUT_EVENT,
  clearSession,
  readToken,
  readUser,
  storeSession,
  storeUser,
} from '../api/client'

const AuthContext = createContext(null)

export function AuthProvider({ children }) {
  const [token, setToken] = useState(() => readToken())
  const [user, setUser] = useState(() => (readToken() ? readUser() : null))

  useEffect(() => {
    const onLogout = () => {
      setToken(null)
      setUser(null)
    }
    window.addEventListener(LOGOUT_EVENT, onLogout)
    return () => window.removeEventListener(LOGOUT_EVENT, onLogout)
  }, [])

  const login = useCallback(async (email, password) => {
    const res = await authApi.login(email, password)
    storeSession(res.accessToken, res.user)
    setToken(res.accessToken)
    setUser(res.user)
    return res.user
  }, [])

  const register = useCallback(
    async (payload) => {
      await authApi.register(payload)
      return login(payload.email, payload.password)
    },
    [login],
  )

  const logout = useCallback(() => {
    clearSession()
    setToken(null)
    setUser(null)
  }, [])

  const updateUser = useCallback((next) => {
    storeUser(next)
    setUser(next)
  }, [])

  const value = useMemo(() => {
    const roles = user?.roles || []
    return {
      token,
      user,
      roles,
      isAuthenticated: Boolean(token && user),
      isAdmin: roles.includes('ADMIN'),
      hasAnyRole: (required) => !required || required.length === 0 || required.some((r) => roles.includes(r)),
      login,
      register,
      logout,
      updateUser,
    }
  }, [token, user, login, register, logout, updateUser])

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used within AuthProvider')
  return ctx
}
