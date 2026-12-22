import { useEffect, useState } from 'react'
import { Ban, CheckCircle2, ShieldCheck, Trash2, Users as UsersIcon } from 'lucide-react'
import PageHeader from '../components/PageHeader'
import DataTable from '../components/DataTable'
import SearchInput from '../components/SearchInput'
import Select from '../components/Select'
import StatusBadge from '../components/StatusBadge'
import Modal from '../components/Modal'
import ConfirmDialog from '../components/ConfirmDialog'
import Button, { IconButton } from '../components/Button'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'
import useAsync from '../hooks/useAsync'
import useDebounce from '../hooks/useDebounce'
import { usersApi } from '../api/usersApi'
import { formatDateTime } from '../utils/formatters'

const ENABLED_OPTIONS = [
  { value: '', label: 'All accounts' },
  { value: 'true', label: 'Enabled' },
  { value: 'false', label: 'Disabled' },
]

export default function Users() {
  const { user: me } = useAuth()
  const toast = useToast()
  const [search, setSearch] = useState('')
  const [role, setRole] = useState('')
  const [enabled, setEnabled] = useState('')
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const debounced = useDebounce(search)

  const [rolesTarget, setRolesTarget] = useState(null)
  const [selectedRoles, setSelectedRoles] = useState([])
  const [savingRoles, setSavingRoles] = useState(false)
  const [statusTarget, setStatusTarget] = useState(null)
  const [deleteTarget, setDeleteTarget] = useState(null)
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    setPage(0)
  }, [debounced, role, enabled, size])

  const roles = useAsync(() => usersApi.roles(), [])
  const { data, loading, error, reload } = useAsync(
    () => usersApi.list({ search: debounced.trim(), role, enabled, page, size, sort: 'id,asc' }),
    [debounced, role, enabled, page, size],
  )

  const roleOptions = [{ value: '', label: 'All roles' }, ...(roles.data || []).map((r) => ({ value: r, label: r }))]
  const isSelf = (u) => String(u.id) === String(me?.id)

  const openRoles = (u) => {
    setRolesTarget(u)
    setSelectedRoles(u.roles || [])
  }

  const toggleRole = (r) =>
    setSelectedRoles((prev) => (prev.includes(r) ? prev.filter((x) => x !== r) : [...prev, r]))

  const saveRoles = async () => {
    setSavingRoles(true)
    try {
      await usersApi.setRoles(rolesTarget.id, selectedRoles)
      toast.success(`Roles updated for ${rolesTarget.fullName}.`)
      setRolesTarget(null)
      reload({ silent: true })
    } catch (err) {
      toast.apiError(err, 'Could not update roles.')
    } finally {
      setSavingRoles(false)
    }
  }

  const confirmStatus = async () => {
    setBusy(true)
    try {
      await usersApi.setStatus(statusTarget.id, !statusTarget.enabled)
      toast.success(`${statusTarget.fullName} was ${statusTarget.enabled ? 'disabled' : 'enabled'}.`)
      setStatusTarget(null)
      reload({ silent: true })
    } catch (err) {
      toast.apiError(err, 'Could not change the account status.')
      setStatusTarget(null)
    } finally {
      setBusy(false)
    }
  }

  const confirmDelete = async () => {
    setBusy(true)
    try {
      await usersApi.remove(deleteTarget.id)
      toast.success(`${deleteTarget.fullName} was deleted.`)
      setDeleteTarget(null)
      reload({ silent: true })
    } catch (err) {
      toast.apiError(err, 'Could not delete the user.')
      setDeleteTarget(null)
    } finally {
      setBusy(false)
    }
  }

  const columns = [
    { key: 'id', header: 'ID', render: (u) => <span className="font-mono text-xs text-muted">{u.id}</span> },
    {
      key: 'fullName',
      header: 'User',
      render: (u) => (
        <div className="min-w-0">
          <p className="truncate font-medium text-fg">
            {u.fullName}
            {isSelf(u) && <span className="ml-2 text-xs font-normal text-muted">(you)</span>}
          </p>
          <p className="truncate text-xs text-muted">{u.email}</p>
        </div>
      ),
    },
    {
      key: 'roles',
      header: 'Roles',
      render: (u) => (
        <div className="flex flex-wrap gap-1">
          {(u.roles || []).map((r) => (
            <StatusBadge key={r} status={r} label={r} />
          ))}
        </div>
      ),
    },
    {
      key: 'enabled',
      header: 'Status',
      render: (u) => <StatusBadge tone={u.enabled ? 'success' : 'danger'} label={u.enabled ? 'Enabled' : 'Disabled'} />,
    },
    { key: 'lastLoginAt', header: 'Last login', render: (u) => <span className="whitespace-nowrap text-xs">{formatDateTime(u.lastLoginAt)}</span> },
    { key: 'createdAt', header: 'Created', render: (u) => <span className="whitespace-nowrap text-xs">{formatDateTime(u.createdAt)}</span> },
    {
      key: 'actions',
      header: 'Actions',
      render: (u) => (
        <div className="flex items-center gap-0.5">
          <IconButton icon={ShieldCheck} label="Edit roles" onClick={() => openRoles(u)} />
          <IconButton
            icon={u.enabled ? Ban : CheckCircle2}
            label={isSelf(u) ? 'You cannot change your own status' : u.enabled ? 'Disable account' : 'Enable account'}
            disabled={isSelf(u)}
            onClick={() => setStatusTarget(u)}
          />
          <IconButton
            icon={Trash2}
            label={isSelf(u) ? 'You cannot delete your own account' : 'Delete user'}
            danger
            disabled={isSelf(u)}
            onClick={() => setDeleteTarget(u)}
          />
        </div>
      ),
    },
  ]

  return (
    <div>
      <PageHeader title="Users" description="Manage accounts, roles and access." />

      <div className="mb-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-[1fr_180px_180px]">
        <SearchInput className="sm:col-span-2 lg:col-span-1" value={search} onChange={setSearch} placeholder="Search by name or email" />
        <Select ariaLabel="Filter by role" value={role} onChange={setRole} options={roleOptions} />
        <Select ariaLabel="Filter by account status" value={enabled} onChange={setEnabled} options={ENABLED_OPTIONS} />
      </div>

      <DataTable
        columns={columns}
        rows={data?.content || []}
        loading={loading && !data}
        error={error && !data ? error : null}
        onRetry={() => reload()}
        emptyIcon={UsersIcon}
        emptyTitle="No users found"
        pagination={
          data && {
            page: data.page,
            size: data.size,
            totalElements: data.totalElements,
            totalPages: data.totalPages,
            onPageChange: setPage,
            onSizeChange: setSize,
          }
        }
      />

      <Modal
        open={Boolean(rolesTarget)}
        onClose={() => setRolesTarget(null)}
        title="Edit roles"
        description={rolesTarget ? `${rolesTarget.fullName} (${rolesTarget.email})` : ''}
        size="sm"
        closeDisabled={savingRoles}
        footer={
          <>
            <Button variant="secondary" onClick={() => setRolesTarget(null)} disabled={savingRoles}>
              Cancel
            </Button>
            <Button onClick={saveRoles} loading={savingRoles} disabled={selectedRoles.length === 0}>
              Save roles
            </Button>
          </>
        }
      >
        <fieldset className="space-y-2">
          <legend className="sr-only">Roles</legend>
          {(roles.data || []).map((r) => (
            <label key={r} className="flex cursor-pointer items-center gap-3 rounded-lg border border-line px-3 py-2.5 hover:bg-surface-2">
              <input
                type="checkbox"
                checked={selectedRoles.includes(r)}
                onChange={() => toggleRole(r)}
                className="h-4 w-4 accent-[var(--accent)]"
              />
              <span className="text-sm font-medium text-fg">{r}</span>
            </label>
          ))}
          {roles.loading && <p className="text-sm text-muted">Loading roles...</p>}
          {roles.error && <p className="text-sm text-danger">Could not load roles.</p>}
          {selectedRoles.length === 0 && <p className="text-xs text-danger">At least one role is required.</p>}
        </fieldset>
      </Modal>

      <ConfirmDialog
        open={Boolean(statusTarget)}
        onClose={() => setStatusTarget(null)}
        onConfirm={confirmStatus}
        loading={busy}
        danger={Boolean(statusTarget?.enabled)}
        title={statusTarget?.enabled ? 'Disable account' : 'Enable account'}
        message={
          statusTarget?.enabled
            ? `${statusTarget?.fullName} will no longer be able to sign in.`
            : `${statusTarget?.fullName} will be able to sign in again.`
        }
        confirmLabel={statusTarget?.enabled ? 'Disable' : 'Enable'}
      />

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        onClose={() => setDeleteTarget(null)}
        onConfirm={confirmDelete}
        loading={busy}
        title="Delete user"
        message={`This permanently deletes ${deleteTarget?.fullName} (${deleteTarget?.email}). This action cannot be undone.`}
        confirmLabel="Delete"
      />
    </div>
  )
}
