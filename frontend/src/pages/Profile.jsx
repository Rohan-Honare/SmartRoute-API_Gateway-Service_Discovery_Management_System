import { useEffect, useState } from 'react'
import { KeyRound, Monitor, Moon, Save, Sun } from 'lucide-react'
import PageHeader from '../components/PageHeader'
import Card from '../components/Card'
import Button from '../components/Button'
import { TextInput } from '../components/FormField'
import StatusBadge from '../components/StatusBadge'
import ErrorState from '../components/ErrorState'
import { PageSkeleton } from '../components/Spinner'
import { usersApi } from '../api/usersApi'
import { useAuth } from '../context/AuthContext'
import { useTheme } from '../context/ThemeContext'
import { useToast } from '../context/ToastContext'
import useAsync from '../hooks/useAsync'
import { formatDateTime } from '../utils/formatters'
import { getFieldErrors } from '../utils/errors'

const THEMES = [
  { value: 'light', label: 'Light', icon: Sun },
  { value: 'dark', label: 'Dark', icon: Moon },
  { value: 'system', label: 'System', icon: Monitor },
]

export default function Profile() {
  const { updateUser } = useAuth()
  const { preference, setPreference } = useTheme()
  const toast = useToast()
  const { data: me, loading, error, reload } = useAsync(() => usersApi.me(), [])

  const [profile, setProfile] = useState({ fullName: '', phone: '' })
  const [profileErrors, setProfileErrors] = useState({})
  const [savingProfile, setSavingProfile] = useState(false)

  const [pw, setPw] = useState({ currentPassword: '', newPassword: '', confirm: '' })
  const [pwErrors, setPwErrors] = useState({})
  const [savingPw, setSavingPw] = useState(false)

  useEffect(() => {
    if (me) setProfile({ fullName: me.fullName || '', phone: me.phone || '' })
  }, [me])

  if (loading && !me) return <PageSkeleton />
  if (error && !me) return <ErrorState error={error} onRetry={reload} />

  const saveProfile = async (e) => {
    e.preventDefault()
    const v = {}
    const name = profile.fullName.trim()
    if (name.length < 2 || name.length > 100) v.fullName = 'Full name must be 2 to 100 characters'
    if (profile.phone.length > 20) v.phone = 'Phone must be at most 20 characters'
    setProfileErrors(v)
    if (Object.keys(v).length) return
    setSavingProfile(true)
    try {
      const updated = await usersApi.updateMe({ fullName: name, phone: profile.phone.trim() || null })
      updateUser(updated)
      toast.success('Profile updated.')
      reload({ silent: true })
    } catch (err) {
      setProfileErrors(getFieldErrors(err))
      toast.apiError(err, 'Could not update the profile.')
    } finally {
      setSavingProfile(false)
    }
  }

  const savePassword = async (e) => {
    e.preventDefault()
    const v = {}
    if (!pw.currentPassword) v.currentPassword = 'Current password is required'
    if (pw.newPassword.length < 8 || pw.newPassword.length > 72) v.newPassword = 'Password must be 8 to 72 characters'
    else if (!/[A-Za-z]/.test(pw.newPassword) || !/\d/.test(pw.newPassword)) v.newPassword = 'Password needs at least one letter and one digit'
    if (pw.confirm !== pw.newPassword) v.confirm = 'Passwords do not match'
    setPwErrors(v)
    if (Object.keys(v).length) return
    setSavingPw(true)
    try {
      await usersApi.changePassword({ currentPassword: pw.currentPassword, newPassword: pw.newPassword })
      toast.success('Password changed.')
      setPw({ currentPassword: '', newPassword: '', confirm: '' })
      setPwErrors({})
    } catch (err) {
      setPwErrors(getFieldErrors(err))
      toast.apiError(err, 'Could not change the password.')
    } finally {
      setSavingPw(false)
    }
  }

  return (
    <div>
      <PageHeader title="Profile and settings" description="Manage your account details, password and appearance." />
      <div className="grid gap-6 lg:grid-cols-2">
        <Card title="Account" description="Your name and phone number are editable.">
          <dl className="mb-5 grid grid-cols-1 gap-3 text-sm sm:grid-cols-2">
            <div>
              <dt className="text-muted">Email</dt>
              <dd className="break-all font-medium text-fg">{me.email}</dd>
            </div>
            <div>
              <dt className="text-muted">Roles</dt>
              <dd className="mt-0.5 flex flex-wrap gap-1.5">
                {(me.roles || []).map((r) => (
                  <StatusBadge key={r} status={r} label={r} />
                ))}
              </dd>
            </div>
            <div>
              <dt className="text-muted">Member since</dt>
              <dd className="font-medium text-fg">{formatDateTime(me.createdAt)}</dd>
            </div>
            <div>
              <dt className="text-muted">Last sign in</dt>
              <dd className="font-medium text-fg">{formatDateTime(me.lastLoginAt)}</dd>
            </div>
          </dl>
          <form onSubmit={saveProfile} noValidate className="space-y-4">
            <TextInput
              label="Full name"
              required
              value={profile.fullName}
              onChange={(e) => setProfile((p) => ({ ...p, fullName: e.target.value }))}
              error={profileErrors.fullName}
            />
            <TextInput
              label="Phone"
              type="tel"
              value={profile.phone}
              onChange={(e) => setProfile((p) => ({ ...p, phone: e.target.value }))}
              error={profileErrors.phone}
            />
            <Button type="submit" icon={Save} loading={savingProfile}>
              Save changes
            </Button>
          </form>
        </Card>

        <div className="space-y-6">
          <Card title="Change password">
            <form onSubmit={savePassword} noValidate className="space-y-4">
              <TextInput
                label="Current password"
                type="password"
                autoComplete="current-password"
                value={pw.currentPassword}
                onChange={(e) => setPw((p) => ({ ...p, currentPassword: e.target.value }))}
                error={pwErrors.currentPassword}
              />
              <TextInput
                label="New password"
                type="password"
                autoComplete="new-password"
                value={pw.newPassword}
                onChange={(e) => setPw((p) => ({ ...p, newPassword: e.target.value }))}
                error={pwErrors.newPassword}
                hint="8 to 72 characters with at least one letter and one digit"
              />
              <TextInput
                label="Confirm new password"
                type="password"
                autoComplete="new-password"
                value={pw.confirm}
                onChange={(e) => setPw((p) => ({ ...p, confirm: e.target.value }))}
                error={pwErrors.confirm}
              />
              <Button type="submit" icon={KeyRound} loading={savingPw}>
                Update password
              </Button>
            </form>
          </Card>

          <Card title="Appearance" description="Choose how SmartRoute looks on this device.">
            <div className="grid grid-cols-3 gap-2" role="radiogroup" aria-label="Theme">
              {THEMES.map(({ value, label, icon: Icon }) => {
                const active = preference === value
                return (
                  <button
                    key={value}
                    type="button"
                    role="radio"
                    aria-checked={active}
                    onClick={() => setPreference(value)}
                    className={`flex flex-col items-center gap-2 rounded-xl border px-3 py-4 text-sm font-medium transition-colors ${
                      active ? 'border-accent bg-info-soft text-fg' : 'border-line text-muted hover:bg-surface-2 hover:text-fg'
                    }`}
                  >
                    <Icon size={20} aria-hidden="true" />
                    {label}
                  </button>
                )
              })}
            </div>
          </Card>
        </div>
      </div>
    </div>
  )
}
