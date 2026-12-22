import { useState } from 'react'
import {
  Bar,
  BarChart,
  CartesianGrid,
  Legend,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import PageHeader from '../components/PageHeader'
import ChartCard from '../components/ChartCard'
import Segmented from '../components/Segmented'
import RefreshControl from '../components/RefreshControl'
import StatusPie from '../components/StatusPie'
import DataTable from '../components/DataTable'
import useAsync from '../hooks/useAsync'
import usePolling from '../hooks/usePolling'
import useChartTheme from '../hooks/useChartTheme'
import { monitoringApi } from '../api/monitoringApi'
import { formatDuration, formatNumber, formatPercent } from '../utils/formatters'

const RANGES = [
  { value: 1, label: '1h' },
  { value: 6, label: '6h' },
  { value: 24, label: '24h' },
  { value: 168, label: '7d' },
]

export default function Analytics() {
  const chart = useChartTheme()
  const [hours, setHours] = useState(24)
  const [auto, setAuto] = useState(false)

  const stats = useAsync(({ silent }) => monitoringApi.serviceStats(hours, silent), [hours])
  const codes = useAsync(({ silent }) => monitoringApi.statusCodes(hours, silent), [hours])
  const slow = useAsync(({ silent }) => monitoringApi.topEndpoints(hours, 10, 'slowest', silent), [hours])

  const reloadAll = (silent) => {
    stats.reload({ silent })
    codes.reload({ silent })
    slow.reload({ silent })
  }
  usePolling(() => reloadAll(true), 10000, auto)

  const statRows = (stats.data || []).map((s) => ({ ...s, avgResponseMs: Math.round(s.avgResponseMs * 10) / 10 }))
  const codeTotal = (codes.data || []).reduce((sum, c) => sum + c.count, 0)

  const slowColumns = [
    { key: 'method', header: 'Method', render: (r) => <span className="font-mono text-xs font-semibold text-accent">{r.method}</span> },
    { key: 'endpoint', header: 'Endpoint', render: (r) => <span className="font-mono text-xs">{r.endpoint}</span> },
    { key: 'avg', header: 'Avg response', render: (r) => <span className="font-medium">{formatDuration(Math.round(r.avgResponseMs * 10) / 10)}</span> },
    { key: 'requests', header: 'Requests', render: (r) => formatNumber(r.requests) },
    { key: 'errors', header: 'Errors', render: (r) => formatNumber(r.errors) },
  ]

  const xAxis = <XAxis dataKey="service" tick={chart.axisTick} tickLine={false} axisLine={{ stroke: chart.grid }} />

  return (
    <div>
      <PageHeader
        title="Analytics"
        description="Service level statistics derived from gateway request logs."
        actions={
          <>
            <Segmented ariaLabel="Time range" value={hours} onChange={setHours} options={RANGES} />
            <RefreshControl auto={auto} onToggle={() => setAuto((a) => !a)} onRefresh={() => reloadAll(false)} lastUpdated={stats.lastUpdated} refreshing={stats.loading && Boolean(stats.data)} />
          </>
        }
      />

      <div className="mb-6 grid gap-6 lg:grid-cols-2">
        <ChartCard
          title="Requests per service"
          subtitle="Total requests and errors"
          loading={stats.loading && !stats.data}
          error={!stats.data ? stats.error : null}
          onRetry={() => stats.reload()}
          empty={statRows.length === 0}
        >
          <ResponsiveContainer width="100%" height="100%">
            <BarChart data={statRows} margin={{ top: 8, right: 8, left: -12, bottom: 0 }}>
              <CartesianGrid stroke={chart.grid} strokeDasharray="3 3" vertical={false} />
              {xAxis}
              <YAxis tick={chart.axisTick} tickLine={false} axisLine={false} allowDecimals={false} />
              <Tooltip {...chart.tooltip} />
              <Legend wrapperStyle={chart.legendStyle} />
              <Bar dataKey="requests" name="Requests" fill={chart.primary} radius={[4, 4, 0, 0]} />
              <Bar dataKey="errors" name="Errors" fill={chart.error} radius={[4, 4, 0, 0]} />
            </BarChart>
          </ResponsiveContainer>
        </ChartCard>

        <ChartCard
          title="Status distribution"
          subtitle={`${formatNumber(codeTotal)} responses`}
          loading={codes.loading && !codes.data}
          error={!codes.data ? codes.error : null}
          onRetry={() => codes.reload()}
          empty={codeTotal === 0}
        >
          <StatusPie data={codes.data} />
        </ChartCard>

        <ChartCard
          title="Error rate per service"
          subtitle="Percentage of responses with status 400 or above"
          loading={stats.loading && !stats.data}
          error={!stats.data ? stats.error : null}
          onRetry={() => stats.reload()}
          empty={statRows.length === 0}
        >
          <ResponsiveContainer width="100%" height="100%">
            <BarChart data={statRows} margin={{ top: 8, right: 8, left: -12, bottom: 0 }}>
              <CartesianGrid stroke={chart.grid} strokeDasharray="3 3" vertical={false} />
              {xAxis}
              <YAxis tick={chart.axisTick} tickLine={false} axisLine={false} unit="%" />
              <Tooltip {...chart.tooltip} formatter={(v) => formatPercent(v)} />
              <Legend wrapperStyle={chart.legendStyle} />
              <Bar dataKey="errorRate" name="Error rate" fill={chart.warning} radius={[4, 4, 0, 0]} />
            </BarChart>
          </ResponsiveContainer>
        </ChartCard>

        <ChartCard
          title="Response time per service"
          subtitle="Average and maximum in milliseconds"
          loading={stats.loading && !stats.data}
          error={!stats.data ? stats.error : null}
          onRetry={() => stats.reload()}
          empty={statRows.length === 0}
        >
          <ResponsiveContainer width="100%" height="100%">
            <BarChart data={statRows} margin={{ top: 8, right: 8, left: -12, bottom: 0 }}>
              <CartesianGrid stroke={chart.grid} strokeDasharray="3 3" vertical={false} />
              {xAxis}
              <YAxis tick={chart.axisTick} tickLine={false} axisLine={false} unit=" ms" />
              <Tooltip {...chart.tooltip} formatter={(v) => formatDuration(v)} />
              <Legend wrapperStyle={chart.legendStyle} />
              <Bar dataKey="avgResponseMs" name="Average" fill={chart.secondary} radius={[4, 4, 0, 0]} />
              <Bar dataKey="maxResponseMs" name="Maximum" fill={chart.series[3]} radius={[4, 4, 0, 0]} />
            </BarChart>
          </ResponsiveContainer>
        </ChartCard>
      </div>

      <h2 className="mb-3 text-sm font-semibold text-fg">Slowest endpoints</h2>
      <DataTable
        columns={slowColumns}
        rows={slow.data || []}
        rowKey={(r) => `${r.method} ${r.endpoint}`}
        loading={slow.loading && !slow.data}
        error={slow.error && !slow.data ? slow.error : null}
        onRetry={() => slow.reload()}
        emptyTitle="No traffic yet"
        emptyDescription="No requests were recorded in this time range."
        dense
      />
    </div>
  )
}
