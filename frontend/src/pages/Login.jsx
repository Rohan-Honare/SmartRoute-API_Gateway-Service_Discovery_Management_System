import { useState } from 'react'
import { Navigate, useLocation, useNavigate } from 'react-router-dom'
import { Waypoints } from 'lucide-react'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'
import { TextInput } from '../components/FormField'
import Button from '../components/Button'
import { getErrorMessage, getFieldErrors } from '../utils/errors'

const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

export default function Login() {
  const { isAuthenticated, login, register } = useAuth()
  const toast = useToast()
  const navigate = useNavigate()
  const location = useLocation()
  const [tab, setTab] = useState('login')
  const [form, setForm] = useState({ fullName: '', email: '', password: '', phone: '' })
  const [errors, setErrors] = useState({})
  const [formError, setFormError] = useState('')
  const [submitting, setSubmitting] = useState(false)

  if (isAuthenticated) {
    return <Navigate to={location.state?.from || '/'} replace />
  }

  const set = (key) => (e) => setForm((f) => ({ ...f, [key]: e.target.value }))

  const switchTab = (next) => {
    setTab(next)
    setErrors({})
    setFormError('')
  }

  const validate = () => {
    const e = {}
    if (tab === 'register') {
      const name = form.fullName.trim()
      if (name.length < 2 || name.length > 100) e.fullName = 'Full name must be 2 to 100 characters'
    }
    if (!EMAIL_RE.test(form.email.trim())) e.email = 'Enter a valid email address'
    if (tab === 'login') {
      if (!form.password) e.password = 'Password is required'
    } else {
      const p = form.password
      if (p.length < 8 || p.length > 72) e.password = 'Password must be 8 to 72 characters'
      else if (!/[A-Za-z]/.test(p) || !/\d/.test(p)) e.password = 'Password needs at least one letter and one digit'
      if (form.phone.length > 20) e.phone = 'Phone must be at most 20 characters'
    }
    return e
  }

  const submit = async (ev) => {
    ev.preventDefault()
    setFormError('')
    const v = validate()
    setErrors(v)
    if (Object.keys(v).length) return
    setSubmitting(true)
    try {
      if (tab === 'login') {
        await login(form.email.trim(), form.password)
      } else {
        await register({
          fullName: form.fullName.trim(),
          email: form.email.trim(),
          password: form.password,
          phone: form.phone.trim() || undefined,
        })
        toast.success('Account created. Welcome to SmartRoute.')
      }
      navigate(location.state?.from || '/', { replace: true })
    } catch (err) {
      const fields = getFieldErrors(err)
      setErrors(fields)
      if (err.toasted) {
        setFormError('')
      } else {
        setFormError(getErrorMessage(err, tab === 'login' ? 'Unable to sign in.' : 'Unable to create the account.'))
      }
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="flex min-h-full items-center justify-center bg-app px-4 py-10">
      <div className="w-full max-w-md">
        <div className="mb-6 flex flex-col items-center text-center">
          <span className="mb-3 flex h-12 w-12 items-center justify-center rounded-xl bg-brand text-brand-fg">
            <Waypoints size={26} aria-hidden="true" />
          </span>
          <h1 className="text-2xl font-semibold tracking-tight text-fg">SmartRoute</h1>
          <p className="mt-1 text-sm text-muted">API gateway and microservices control panel</p>
        </div>

        <div className="rounded-2xl border border-line bg-surface p-5 shadow-sm sm:p-7">
          <div role="tablist" className="mb-5 grid grid-cols-2 rounded-lg bg-surface-2 p-1">
            {[
              ['login', 'Sign in'],
              ['register', 'Register'],
            ].map(([key, label]) => (
              <button
                key={key}
                type="button"
                role="tab"
                aria-selected={tab === key}
                onClick={() => switchTab(key)}
                className={`rounded-md py-2 text-sm font-medium transition-colors ${
                  tab === key ? 'bg-surface text-fg shadow-sm' : 'text-muted hover:text-fg'
                }`}
              >
                {label}
              </button>
            ))}
          </div>

          <form onSubmit={submit} noValidate className="space-y-4">
            {tab === 'register' && (
              <TextInput
                label="Full name"
                required
                autoComplete="name"
                value={form.fullName}
                onChange={set('fullName')}
                error={errors.fullName}
              />
            )}
            <TextInput
              label="Email"
              type="email"
              required
              autoComplete="email"
              value={form.email}
              onChange={set('email')}
              error={errors.email}
            />
            <TextInput
              label="Password"
              type="password"
              required
              autoComplete={tab === 'login' ? 'current-password' : 'new-password'}
              value={form.password}
              onChange={set('password')}
              error={errors.password}
              hint={tab === 'register' ? '8 to 72 characters with at least one letter and one digit' : undefined}
            />
            {tab === 'register' && (
              <TextInput
                label="Phone (optional)"
                type="tel"
                autoComplete="tel"
                value={form.phone}
                onChange={set('phone')}
                error={errors.phone}
              />
            )}

            {formError && (
              <p role="alert" className="rounded-lg bg-danger-soft px-3 py-2 text-sm text-danger">
                {formError}
              </p>
            )}

            <Button type="submit" loading={submitting} className="w-full">
              {tab === 'login' ? 'Sign in' : 'Create account'}
            </Button>
          </form>
        </div>
      </div>
    </div>
  )
}
