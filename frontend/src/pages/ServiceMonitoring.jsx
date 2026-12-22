import { useState } from 'react'
import { Activity, Timer } from 'lucide-react'
import PageHeader from '../components/PageHeader'
import RefreshControl from '../components/RefreshControl'
import StatusDot from '../components/StatusDot'
import StatusBadge from '../components/StatusBadge'
import ErrorState from '../components/ErrorState'
import EmptyState from '../components/EmptyState'
import { Skeleton } from '../components/Spinner'
import useAsync from '../hooks/useAsync'
import usePolling from '../hooks/usePolling'
import { monitoringApi } from '../api/monitoringApi'
import { formatDuration, formatRelative } from '../utils/formatters'
import { statusTone, TONE_TEXT } from '../utils/status'

function responseTone(ms) {
  if (ms === null || ms === undefined) return 'neutral'
  if (ms < 200) return 'success'
  if (ms < 1000) return 'warning'
  return 'danger'
}

function InstanceCard({ instance }) {
  const components = Object.entries(instance.healthComponents || {})
  return (
    <div className="rounded-lg border border-line bg-surface-2/50 p-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="min-w-0">
          <p className="truncate font-mono text-xs font-medium text-fg">{instance.instanceId}</p>
          <p className="font-mono text-xs text-muted">
            {instance.host}:{instance.port}
          </p>
        </div>
        <StatusDot status={instance.healthStatus} live />
      </div>
      <dl className="mt-3 grid grid-cols-2 gap-2 text-xs">
        <div>
          <dt className="text-muted">Eureka status</dt>
          <dd className="mt-0.5">
            <StatusBadge status={instance.status} />
          </dd>
        </div>
        <div>
          <dt className="text-muted">Health probe</dt>
          <dd className={`mt-0.5 flex items-center gap-1 font-medium ${TONE_TEXT[responseTone(instance.healthResponseMs)]}`}>
            <Timer size={12} aria-hidden="true" />
            {formatDuration(instance.healthResponseMs)}
          </dd>
        </div>
        <div className="col-span-2">
          <dt className="text-muted">Last renewal</dt>
          <dd className="mt-0.5 text-fg">{formatRelative(instance.lastRenewalAt)}</dd>
        </div>
      </dl>
      {components.length > 0 && (
        <div className="mt-3 flex flex-wrap gap-1.5">
          {components.map(([name, st]) => (
            <span key={name} className="inline-flex items-center gap-1.5 rounded-md border border-line bg-surface px-2 py-1 text-xs">
              <StatusDot status={st} showLabel={false} />
              <span className="text-fg">{name}</span>
            </span>
          ))}
        </div>
      )}
    </div>
  )
}

function ServiceCard({ service }) {
  const tone = statusTone(service.status)
  const border = { success: 'border-line', warning: 'border-warning/50', danger: 'border-danger/50', neutral: 'border-line', info: 'border-line' }[tone]
  return (
    <section className={`rounded-xl border bg-surface p-4 ${border}`}>
      <div className="mb-3 flex items-start justify-between gap-2">
        <div className="min-w-0">
          <h2 className="truncate text-base font-semibold text-fg">{service.serviceId}</h2>
          <p className="text-xs text-muted">
            {service.upCount} of {service.instanceCount} instances up
          </p>
        </div>
        <StatusBadge status={service.status} />
      </div>
      {service.instances.length === 0 ? (
        <p className="rounded-lg bg-surface-2/60 px-3 py-4 text-center text-sm text-muted">
          No running instances. {service.lastSeen ? `Last seen ${formatRelative(service.lastSeen)}.` : 'Never seen.'}
        </p>
      ) : (
        <div className="space-y-3">
          {service.instances.map((i) => (
            <InstanceCard key={i.instanceId} instance={i} />
          ))}
        </div>
      )}
    </section>
  )
}

export default function ServiceMonitoring() {
  const [auto, setAuto] = useState(true)
  const { data, loading, error, reload, lastUpdated } = useAsync(({ silent }) => monitoringApi.services(silent), [])
  usePolling(() => reload({ silent: true }), 10000, auto)

  return (
    <div>
      <PageHeader
        title="Service monitoring"
        description="Live health of every service and instance, probed by the gateway."
        actions={<RefreshControl auto={auto} onToggle={() => setAuto((a) => !a)} onRefresh={() => reload()} lastUpdated={lastUpdated} refreshing={loading && Boolean(data)} />}
      />

      {data && !data.eurekaReachable && (
        <p role="alert" className="mb-4 rounded-lg bg-warning-soft px-4 py-3 text-sm text-warning">
          The Eureka discovery server is not reachable. Expected services are shown as offline.
        </p>
      )}

      {loading && !data ? (
        <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
          {Array.from({ length: 6 }).map((_, i) => (
            <Skeleton key={i} className="h-56" />
          ))}
        </div>
      ) : error && !data ? (
        <ErrorState error={error} onRetry={() => reload()} />
      ) : data.services.length === 0 ? (
        <EmptyState icon={Activity} title="No services" description="No services are registered or expected." />
      ) : (
        <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
          {data.services.map((s) => (
            <ServiceCard key={s.serviceId} service={s} />
          ))}
        </div>
      )}
    </div>
  )
}
