import { useState } from 'react'
import {
  Area,
  AreaChart,
  CartesianGrid,
  Legend,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import { Activity, AlertTriangle, Clock, Gauge, Network, ServerCog } from 'lucide-react'
import PageHeader from '../components/PageHeader'
import StatCard from '../components/StatCard'
import ChartCard from '../components/ChartCard'
import RefreshControl from '../components/RefreshControl'
import Segmented from '../components/Segmented'
import DataTable from '../components/DataTable'
import StatusPie from '../components/StatusPie'
import ErrorState from '../components/ErrorState'
import useAsync from '../hooks/useAsync'
import usePolling from '../hooks/usePolling'
import useChartTheme from '../hooks/useChartTheme'
import { monitoringApi } from '../api/monitoringApi'
import { formatBucket, formatDuration, formatNumber, formatPercent } from '../utils/formatters'

const RANGES = {
  '1h': { hours: 1, interval: 5, label: '1h' },
  '6h': { hours: 6, interval: 15, label: '6h' },
  '24h': { hours: 24, interval: 60, label: '24h' },
  '7d': { hours: 168, interval: 360, label: '7d' },
}
const RANGE_OPTIONS = Object.entries(RANGES).map(([value, r]) => ({ value, label: r.label }))

const ENDPOINT_SORT = [
  { value: 'requests', label: 'Most requests' },
  { value: 'slowest', label: 'Slowest' },
]

export default function GatewayMonitoring() {
  const chart = useChartTheme()
  const [range, setRange] = useState('24h')
  const [sort, setSort] = useState('requests')
  const [auto, setAuto] = useState(true)
  const { hours, interval } = RANGES[range]

  const summary = useAsync(({ silent }) => monitoringApi.summary(hours, silent), [hours])
  const traffic = useAsync(({ silent }) => monitoringApi.traffic(hours, interval, silent), [hours, interval])
  const codes = useAsync(({ silent }) => monitoringApi.statusCodes(hours, silent), [hours])
  const top = useAsync(({ silent }) => monitoringApi.topEndpoints(hours, 10, sort, silent), [hours, sort])

  const reloadAll = (silent) => {
    summary.reload({ silent })
    traffic.reload({ silent })
    codes.reload({ silent })
    top.reload({ silent })
  }
  usePolling(() => reloadAll(true), 10000, auto)

  const s = summary.data
  const trafficData = (traffic.data || []).map((d) => ({ ...d, label: formatBucket(d.bucket, interval) }))
  const errorTone = s ? (s.errorRate >= 5 ? 'danger' : s.errorRate >= 1 ? 'warning' : 'success') : 'neutral'
  const codeTotal = (codes.data || []).reduce((sum, c) => sum + c.count, 0)

  const columns = [
    { key: 'method', header: 'Method', render: (r) => <span className="font-mono text-xs font-semibold text-accent">{r.method}</span> },
    { key: 'endpoint', header: 'Endpoint', render: (r) => <span className="font-mono text-xs">{r.endpoint}</span> },
    { key: 'requests', header: 'Requests', render: (r) => formatNumber(r.requests) },
    { key: 'errors', header: 'Errors', render: (r) => <span className={r.errors > 0 ? 'text-danger' : ''}>{formatNumber(r.errors)}</span> },
    { key: 'avg', header: 'Avg response', render: (r) => formatDuration(Math.round(r.avgResponseMs * 10) / 10) },
  ]

  return (
    <div>
      <PageHeader
        title="API gateway"
        description="Traffic, errors and latency for requests passing through the gateway."
        actions={
          <>
            <Segmented ariaLabel="Time range" value={range} onChange={setRange} options={RANGE_OPTIONS} />
            <RefreshControl
              auto={auto}
              onToggle={() => setAuto((a) => !a)}
              onRefresh={() => reloadAll(false)}
              lastUpdated={summary.lastUpdated}
              refreshing={summary.loading && Boolean(s)}
            />
          </>
        }
      />

      {summary.error && !s ? (
        <div className="mb-6">
          <ErrorState error={summary.error} onRetry={() => summary.reload()} compact title="Unable to load the summary" />
        </div>
      ) : (
        <div className="mb-6 grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-3 2xl:grid-cols-6">
          <StatCard label="Requests" icon={Activity} loading={summary.loading && !s} value={formatNumber(s?.totalRequests)} hint={`Last ${range}`} />
          <StatCard label="Error rate" icon={AlertTriangle} tone={errorTone} loading={summary.loading && !s} value={formatPercent(s?.errorRate)} hint={`${formatNumber(s?.errorRequests)} failed requests`} />
          <StatCard label="Avg response" icon={Clock} loading={summary.loading && !s} value={formatDuration(s ? Math.round(s.avgResponseMs * 10) / 10 : undefined)} hint="Mean latency" />
          <StatCard label="p95 response" icon={Gauge} loading={summary.loading && !s} value={formatDuration(s?.p95ResponseMs)} hint={`Max ${formatDuration(s?.maxResponseMs)}`} />
          <StatCard label="Services up" icon={ServerCog} tone={s && s.services.up === s.services.total ? 'success' : s ? 'warning' : 'neutral'} loading={summary.loading && !s} value={s ? `${s.services.up} / ${s.services.total}` : '-'} hint="Of all known services" />
          <StatCard label="Instances up" icon={Network} tone={s && s.instances.up === s.instances.total ? 'success' : s ? 'warning' : 'neutral'} loading={summary.loading && !s} value={s ? `${s.instances.up} / ${s.instances.total}` : '-'} hint="Registered instances" />
        </div>
      )}

      <div className="mb-6 grid gap-6 xl:grid-cols-3">
        <ChartCard
          className="xl:col-span-2"
          title="Traffic"
          subtitle={`Requests and errors per ${interval >= 60 ? `${interval / 60} hour${interval > 60 ? 's' : ''}` : `${interval} minutes`}`}
          loading={traffic.loading && !traffic.data}
          error={!traffic.data ? traffic.error : null}
          onRetry={() => traffic.reload()}
          empty={trafficData.length === 0}
          height={300}
        >
          <ResponsiveContainer width="100%" height="100%">
            <AreaChart data={trafficData} margin={{ top: 8, right: 8, left: -12, bottom: 0 }}>
              <defs>
                <linearGradient id="gwReq" x1="0" y1="0" x2="0" y2="1">
                  <stop offset="5%" stopColor={chart.primary} stopOpacity={0.35} />
                  <stop offset="95%" stopColor={chart.primary} stopOpacity={0.02} />
                </linearGradient>
              </defs>
              <CartesianGrid stroke={chart.grid} strokeDasharray="3 3" vertical={false} />
              <XAxis dataKey="label" tick={chart.axisTick} tickLine={false} axisLine={{ stroke: chart.grid }} minTickGap={28} />
              <YAxis tick={chart.axisTick} tickLine={false} axisLine={false} allowDecimals={false} />
              <Tooltip {...chart.tooltip} />
              <Legend wrapperStyle={chart.legendStyle} />
              <Area type="monotone" dataKey="requests" name="Requests" stroke={chart.primary} strokeWidth={2} fill="url(#gwReq)" />
              <Area type="monotone" dataKey="errors" name="Errors" stroke={chart.error} strokeWidth={2} fill={chart.error} fillOpacity={0.12} />
            </AreaChart>
          </ResponsiveContainer>
        </ChartCard>

        <ChartCard
          title="Status codes"
          subtitle={`${formatNumber(codeTotal)} responses`}
          loading={codes.loading && !codes.data}
          error={!codes.data ? codes.error : null}
          onRetry={() => codes.reload()}
          empty={codeTotal === 0}
          height={300}
        >
          <StatusPie data={codes.data} />
        </ChartCard>
      </div>

      <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
        <h2 className="text-sm font-semibold text-fg">Top endpoints</h2>
        <Segmented ariaLabel="Sort endpoints" value={sort} onChange={setSort} options={ENDPOINT_SORT} />
      </div>
      <DataTable
        columns={columns}
        rows={top.data || []}
        rowKey={(r) => `${r.method} ${r.endpoint}`}
        loading={top.loading && !top.data}
        error={top.error && !top.data ? top.error : null}
        onRetry={() => top.reload()}
        emptyTitle="No traffic yet"
        emptyDescription="No requests were recorded in this time range."
        dense
      />
    </div>
  )
}
