import { useMemo, useState } from 'react'
import { ExternalLink, Network } from 'lucide-react'
import PageHeader from '../components/PageHeader'
import DataTable from '../components/DataTable'
import SearchInput from '../components/SearchInput'
import Select from '../components/Select'
import StatusBadge from '../components/StatusBadge'
import StatusDot from '../components/StatusDot'
import RefreshControl from '../components/RefreshControl'
import Button from '../components/Button'
import useAsync from '../hooks/useAsync'
import usePolling from '../hooks/usePolling'
import { monitoringApi } from '../api/monitoringApi'
import { formatDateTime, formatRelative, formatSeconds } from '../utils/formatters'

const EUREKA_URL = (import.meta.env.VITE_EUREKA_DASHBOARD_URL || 'http://localhost:8761').replace(/\/+$/, '')

const STATUS_OPTIONS = [
  { value: '', label: 'All statuses' },
  { value: 'UP', label: 'Up' },
  { value: 'DEGRADED', label: 'Degraded' },
  { value: 'DOWN', label: 'Down' },
  { value: 'OFFLINE', label: 'Offline' },
]

function InstanceTable({ instances }) {
  if (!instances || instances.length === 0) {
    return <p className="text-sm text-muted">No instances are registered for this service.</p>
  }
  return (
    <div className="overflow-x-auto rounded-lg border border-line bg-surface">
      <table className="w-full min-w-[820px] text-left text-sm">
        <thead>
          <tr className="border-b border-line text-xs uppercase tracking-wide text-muted">
            <th className="px-3 py-2 font-semibold">Instance ID</th>
            <th className="px-3 py-2 font-semibold">Host:port</th>
            <th className="px-3 py-2 font-semibold">Eureka status</th>
            <th className="px-3 py-2 font-semibold">Health</th>
            <th className="px-3 py-2 font-semibold">Lease</th>
            <th className="px-3 py-2 font-semibold">Registered</th>
            <th className="px-3 py-2 font-semibold">Last renewal</th>
          </tr>
        </thead>
        <tbody className="divide-y divide-line">
          {instances.map((i) => (
            <tr key={i.instanceId}>
              <td className="px-3 py-2 font-mono text-xs text-fg">{i.instanceId}</td>
              <td className="px-3 py-2 font-mono text-xs text-fg">
                {i.homePageUrl ? (
                  <a href={i.homePageUrl} target="_blank" rel="noreferrer" className="text-accent hover:underline">
                    {i.host}:{i.port}
                  </a>
                ) : (
                  `${i.host}:${i.port}`
                )}
              </td>
              <td className="px-3 py-2">
                <StatusBadge status={i.status} />
              </td>
              <td className="px-3 py-2">
                <StatusDot status={i.healthStatus} />
              </td>
              <td className="px-3 py-2 text-xs text-muted">
                renew every {formatSeconds(i.renewalIntervalSeconds)}, expires after {formatSeconds(i.leaseDurationSeconds)}
              </td>
              <td className="px-3 py-2 text-xs text-fg">{formatDateTime(i.registeredAt)}</td>
              <td className="px-3 py-2 text-xs text-fg">
                {formatDateTime(i.lastRenewalAt)}
                <span className="block text-muted">{formatRelative(i.lastRenewalAt)}</span>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}

export default function ServiceRegistry() {
  const [search, setSearch] = useState('')
  const [status, setStatus] = useState('')
  const [auto, setAuto] = useState(true)
  const { data, loading, error, reload, lastUpdated } = useAsync(({ silent }) => monitoringApi.services(silent), [])

  usePolling(() => reload({ silent: true }), 10000, auto)

  const rows = useMemo(() => {
    const q = search.trim().toLowerCase()
    return (data?.services || []).filter((s) => {
      if (status && s.status !== status) return false
      if (!q) return true
      return (
        s.serviceId.toLowerCase().includes(q) ||
        (s.instances || []).some((i) => i.instanceId.toLowerCase().includes(q) || `${i.host}:${i.port}`.includes(q))
      )
    })
  }, [data, search, status])

  const columns = [
    { key: 'serviceId', header: 'Service', render: (s) => <span className="font-medium text-fg">{s.serviceId}</span> },
    { key: 'status', header: 'Status', render: (s) => <StatusDot status={s.status} live /> },
    {
      key: 'instances',
      header: 'Instances',
      render: (s) => (
        <span className="text-sm">
          {s.upCount} up / {s.instanceCount} registered
        </span>
      ),
    },
    {
      key: 'lastSeen',
      header: 'Last seen',
      render: (s) => (
        <span className="text-sm text-muted" title={formatDateTime(s.lastSeen)}>
          {s.lastSeen ? formatRelative(s.lastSeen) : 'Never'}
        </span>
      ),
    },
  ]

  return (
    <div>
      <PageHeader
        title="Service registry"
        description="Services and instances registered with Eureka."
        actions={
          <>
            <RefreshControl auto={auto} onToggle={() => setAuto((a) => !a)} onRefresh={() => reload()} lastUpdated={lastUpdated} refreshing={loading && Boolean(data)} />
            <a href={EUREKA_URL} target="_blank" rel="noreferrer">
              <Button variant="secondary" size="sm" icon={ExternalLink} tabIndex={-1}>
                Eureka dashboard
              </Button>
            </a>
          </>
        }
      />

      {data && !data.eurekaReachable && (
        <p role="alert" className="mb-4 rounded-lg bg-warning-soft px-4 py-3 text-sm text-warning">
          The Eureka discovery server is not reachable. Expected services are shown as offline.
        </p>
      )}

      <div className="mb-4 grid gap-3 sm:grid-cols-[1fr_200px]">
        <SearchInput value={search} onChange={setSearch} placeholder="Search services or instances" />
        <Select ariaLabel="Filter by status" value={status} onChange={setStatus} options={STATUS_OPTIONS} />
      </div>

      <DataTable
        columns={columns}
        rows={rows}
        rowKey="serviceId"
        loading={loading && !data}
        error={error && !data ? error : null}
        onRetry={() => reload()}
        renderExpanded={(s) => <InstanceTable instances={s.instances} />}
        emptyIcon={Network}
        emptyTitle="No services found"
        emptyDescription="No registered services match your filters."
      />
    </div>
  )
}
