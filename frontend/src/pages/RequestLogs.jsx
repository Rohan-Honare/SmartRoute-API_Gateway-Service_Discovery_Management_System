import { useEffect, useState } from 'react'
import { FileText } from 'lucide-react'
import PageHeader from '../components/PageHeader'
import DataTable from '../components/DataTable'
import SearchInput from '../components/SearchInput'
import Select from '../components/Select'
import RefreshControl from '../components/RefreshControl'
import { HttpStatusBadge } from '../components/StatusBadge'
import Modal from '../components/Modal'
import useAsync from '../hooks/useAsync'
import useDebounce from '../hooks/useDebounce'
import usePolling from '../hooks/usePolling'
import { monitoringApi } from '../api/monitoringApi'
import { formatDateTime, formatDuration, formatTime } from '../utils/formatters'

const METHODS = [
  { value: '', label: 'All methods' },
  ...['GET', 'POST', 'PUT', 'PATCH', 'DELETE'].map((m) => ({ value: m, label: m })),
]
const GROUPS = [
  { value: '', label: 'All statuses' },
  { value: '2xx', label: '2xx Success' },
  { value: '3xx', label: '3xx Redirect' },
  { value: '4xx', label: '4xx Client error' },
  { value: '5xx', label: '5xx Server error' },
]
const WINDOWS = [
  { value: '', label: 'All time' },
  { value: '15', label: 'Last 15 minutes' },
  { value: '60', label: 'Last hour' },
  { value: '360', label: 'Last 6 hours' },
  { value: '1440', label: 'Last 24 hours' },
  { value: '10080', label: 'Last 7 days' },
]

function Detail({ label, children }) {
  return (
    <div>
      <dt className="text-xs text-muted">{label}</dt>
      <dd className="mt-0.5 break-all text-sm text-fg">{children ?? '-'}</dd>
    </div>
  )
}

export default function RequestLogs() {
  const [method, setMethod] = useState('')
  const [statusGroup, setStatusGroup] = useState('')
  const [service, setService] = useState('')
  const [search, setSearch] = useState('')
  const [windowMin, setWindowMin] = useState('60')
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [auto, setAuto] = useState(true)
  const [selected, setSelected] = useState(null)
  const debouncedSearch = useDebounce(search)

  const servicesList = useAsync(() => monitoringApi.services(true), [])
  const serviceOptions = [
    { value: '', label: 'All services' },
    ...(servicesList.data?.services || []).map((s) => ({ value: s.serviceId, label: s.serviceId })),
  ]

  useEffect(() => {
    setPage(0)
  }, [method, statusGroup, service, debouncedSearch, windowMin, size])

  const { data, loading, error, reload, lastUpdated } = useAsync(
    ({ silent }) =>
      monitoringApi.logs(
        {
          page,
          size,
          method,
          statusGroup,
          service,
          search: debouncedSearch.trim(),
          from: windowMin ? new Date(Date.now() - Number(windowMin) * 60000).toISOString() : '',
        },
        silent,
      ),
    [page, size, method, statusGroup, service, debouncedSearch, windowMin],
  )

  usePolling(() => reload({ silent: true }), 10000, auto)

  const columns = [
    {
      key: 'timestamp',
      header: 'Time',
      render: (r) => (
        <span className="whitespace-nowrap text-xs" title={formatDateTime(r.timestamp)}>
          {formatTime(r.timestamp)}
        </span>
      ),
    },
    { key: 'method', header: 'Method', render: (r) => <span className="font-mono text-xs font-semibold text-accent">{r.method}</span> },
    { key: 'path', header: 'Path', render: (r) => <span className="block max-w-[260px] truncate font-mono text-xs" title={r.path}>{r.path}</span> },
    { key: 'status', header: 'Status', render: (r) => <HttpStatusBadge code={r.status} /> },
    { key: 'durationMs', header: 'Duration', render: (r) => <span className="whitespace-nowrap text-xs">{formatDuration(r.durationMs)}</span> },
    { key: 'service', header: 'Service', render: (r) => <span className="text-xs">{r.service || '-'}</span> },
    { key: 'instance', header: 'Instance', render: (r) => <span className="font-mono text-xs">{r.instance || '-'}</span> },
    { key: 'userId', header: 'User', render: (r) => <span className="text-xs text-muted">{r.userId || 'anonymous'}</span> },
  ]

  return (
    <div>
      <PageHeader
        title="Request logs"
        description="Every request handled by the gateway, newest first. The instance column shows load balancing."
        actions={<RefreshControl auto={auto} onToggle={() => setAuto((a) => !a)} onRefresh={() => reload()} lastUpdated={lastUpdated} refreshing={loading && Boolean(data)} />}
      />

      <div className="mb-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-6">
        <SearchInput className="sm:col-span-2" value={search} onChange={setSearch} placeholder="Search path, user or IP" />
        <Select ariaLabel="Filter by method" value={method} onChange={setMethod} options={METHODS} />
        <Select ariaLabel="Filter by status group" value={statusGroup} onChange={setStatusGroup} options={GROUPS} />
        <Select ariaLabel="Filter by service" value={service} onChange={setService} options={serviceOptions} />
        <Select ariaLabel="Time range" value={windowMin} onChange={setWindowMin} options={WINDOWS} />
      </div>

      <DataTable
        columns={columns}
        rows={data?.content || []}
        loading={loading && !data}
        error={error && !data ? error : null}
        onRetry={() => reload()}
        onRowClick={setSelected}
        emptyIcon={FileText}
        emptyTitle="No requests found"
        emptyDescription="No logged requests match your filters."
        dense
        pagination={
          data && {
            page: data.page,
            size: data.size,
            totalElements: data.totalElements,
            totalPages: data.totalPages,
            onPageChange: setPage,
            onSizeChange: setSize,
            sizes: [20, 50, 100],
          }
        }
      />

      <Modal open={Boolean(selected)} onClose={() => setSelected(null)} title="Request details" size="md">
        {selected && (
          <dl className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <Detail label="Time">{formatDateTime(selected.timestamp)}</Detail>
            <Detail label="Request ID">{selected.requestId}</Detail>
            <Detail label="Method">{selected.method}</Detail>
            <Detail label="Status"><HttpStatusBadge code={selected.status} /></Detail>
            <Detail label="Path">{selected.path}</Detail>
            <Detail label="Endpoint">{selected.endpoint}</Detail>
            <Detail label="Duration">{formatDuration(selected.durationMs)}</Detail>
            <Detail label="Service">{selected.service}</Detail>
            <Detail label="Instance">{selected.instance}</Detail>
            <Detail label="Client IP">{selected.clientIp}</Detail>
            <Detail label="User ID">{selected.userId || 'anonymous'}</Detail>
            <Detail label="Error message">{selected.errorMessage}</Detail>
          </dl>
        )}
      </Modal>
    </div>
  )
}
