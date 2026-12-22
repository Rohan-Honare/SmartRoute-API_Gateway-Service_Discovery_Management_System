import { useState } from 'react'
import { Link } from 'react-router-dom'
import {
  Area,
  AreaChart,
  Bar,
  BarChart,
  CartesianGrid,
  Legend,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import { Activity, AlertTriangle, CheckCircle2, Clock, Gauge, Network, ServerCog, ShoppingCart, CreditCard } from 'lucide-react'
import { useAuth } from '../context/AuthContext'
import PageHeader from '../components/PageHeader'
import StatCard from '../components/StatCard'
import ChartCard from '../components/ChartCard'
import Card from '../components/Card'
import RefreshControl from '../components/RefreshControl'
import StatusDot from '../components/StatusDot'
import StatusBadge from '../components/StatusBadge'
import EmptyState from '../components/EmptyState'
import ErrorState from '../components/ErrorState'
import { Skeleton } from '../components/Spinner'
import useAsync from '../hooks/useAsync'
import usePolling from '../hooks/usePolling'
import useChartTheme from '../hooks/useChartTheme'
import { monitoringApi } from '../api/monitoringApi'
import { ordersApi } from '../api/ordersApi'
import { paymentsApi } from '../api/paymentsApi'
import { formatBucket, formatDateTime, formatDuration, formatMoney, formatNumber, formatPercent, formatRelative } from '../utils/formatters'

function AdminDashboard() {
  const chart = useChartTheme()
  const [auto, setAuto] = useState(true)

  const summary = useAsync(({ silent }) => monitoringApi.summary(24, silent), [])
  const traffic = useAsync(({ silent }) => monitoringApi.traffic(24, 60, silent), [])
  const stats = useAsync(({ silent }) => monitoringApi.serviceStats(24, silent), [])
  const services = useAsync(({ silent }) => monitoringApi.services(silent), [])

  const refreshAll = (silent) => {
    summary.reload({ silent })
    traffic.reload({ silent })
    stats.reload({ silent })
    services.reload({ silent })
  }
  usePolling(() => refreshAll(true), 10000, auto)

  const s = summary.data
  const lastUpdated = summary.lastUpdated || services.lastUpdated
  const errorTone = s ? (s.errorRate >= 5 ? 'danger' : s.errorRate >= 1 ? 'warning' : 'success') : 'neutral'
  const trafficData = (traffic.data || []).map((d) => ({ ...d, label: formatBucket(d.bucket, 60) }))

  return (
    <div>
      <PageHeader
        title="Dashboard"
        description="Gateway traffic and service health for the last 24 hours."
        actions={
          <RefreshControl
            auto={auto}
            onToggle={() => setAuto((a) => !a)}
            onRefresh={() => refreshAll(false)}
            lastUpdated={lastUpdated}
            refreshing={summary.loading || services.loading}
          />
        }
      />

      {summary.error && !s ? (
        <div className="mb-6">
          <ErrorState error={summary.error} onRetry={() => summary.reload()} title="Unable to load the summary" compact />
        </div>
      ) : (
        <div className="mb-6 grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-3 2xl:grid-cols-6">
          <StatCard label="Total requests" icon={Activity} loading={summary.loading && !s} value={formatNumber(s?.totalRequests)} hint={`${formatNumber(s?.errorRequests)} with errors`} />
          <StatCard label="Error rate" icon={AlertTriangle} tone={errorTone} loading={summary.loading && !s} value={formatPercent(s?.errorRate)} hint="Status 400 and above" />
          <StatCard label="Avg response" icon={Clock} loading={summary.loading && !s} value={formatDuration(s?.avgResponseMs !== undefined ? Math.round(s.avgResponseMs * 10) / 10 : undefined)} hint={`Max ${formatDuration(s?.maxResponseMs)}`} />
          <StatCard label="p95 response" icon={Gauge} loading={summary.loading && !s} value={formatDuration(s?.p95ResponseMs)} hint="95th percentile" />
          <StatCard
            label="Services up"
            icon={ServerCog}
            tone={s && s.services.up === s.services.total ? 'success' : s ? 'warning' : 'neutral'}
            loading={summary.loading && !s}
            value={s ? `${s.services.up} / ${s.services.total}` : '-'}
            hint={s ? `${s.services.degraded} degraded, ${s.services.down} down, ${s.services.offline} offline` : ''}
          />
          <StatCard
            label="Instances up"
            icon={Network}
            tone={s && s.instances.up === s.instances.total ? 'success' : s ? 'warning' : 'neutral'}
            loading={summary.loading && !s}
            value={s ? `${s.instances.up} / ${s.instances.total}` : '-'}
            hint="Registered with Eureka"
          />
        </div>
      )}

      <div className="mb-6 grid gap-6 xl:grid-cols-3">
        <ChartCard
          className="xl:col-span-2"
          title="Traffic"
          subtitle="Requests and errors per hour"
          loading={traffic.loading && !traffic.data}
          error={!traffic.data ? traffic.error : null}
          onRetry={() => traffic.reload()}
          empty={trafficData.length === 0}
        >
          <ResponsiveContainer width="100%" height="100%">
            <AreaChart data={trafficData} margin={{ top: 8, right: 8, left: -12, bottom: 0 }}>
              <defs>
                <linearGradient id="gReq" x1="0" y1="0" x2="0" y2="1">
                  <stop offset="5%" stopColor={chart.primary} stopOpacity={0.35} />
                  <stop offset="95%" stopColor={chart.primary} stopOpacity={0.02} />
                </linearGradient>
              </defs>
              <CartesianGrid stroke={chart.grid} strokeDasharray="3 3" vertical={false} />
              <XAxis dataKey="label" tick={chart.axisTick} tickLine={false} axisLine={{ stroke: chart.grid }} minTickGap={24} />
              <YAxis tick={chart.axisTick} tickLine={false} axisLine={false} allowDecimals={false} />
              <Tooltip {...chart.tooltip} />
              <Legend wrapperStyle={chart.legendStyle} />
              <Area type="monotone" dataKey="requests" name="Requests" stroke={chart.primary} strokeWidth={2} fill="url(#gReq)" />
              <Area type="monotone" dataKey="errors" name="Errors" stroke={chart.error} strokeWidth={2} fill={chart.error} fillOpacity={0.12} />
            </AreaChart>
          </ResponsiveContainer>
        </ChartCard>

        <Card
          title="Service status"
          actions={
            <Link to="/monitoring" className="text-xs font-medium text-accent hover:underline">
              View health
            </Link>
          }
        >
          {services.loading && !services.data ? (
            <div className="space-y-3">
              {Array.from({ length: 5 }).map((_, i) => (
                <Skeleton key={i} className="h-8 w-full" />
              ))}
            </div>
          ) : services.error && !services.data ? (
            <ErrorState error={services.error} onRetry={() => services.reload()} compact />
          ) : (services.data?.services || []).length === 0 ? (
            <EmptyState title="No services" description="No services are registered yet." />
          ) : (
            <>
              {services.data && !services.data.eurekaReachable && (
                <p className="mb-3 rounded-lg bg-warning-soft px-3 py-2 text-xs text-warning">Eureka is not reachable.</p>
              )}
              <ul className="divide-y divide-line">
                {services.data.services.map((svc) => (
                  <li key={svc.serviceId} className="flex items-center justify-between gap-3 py-2.5">
                    <div className="min-w-0">
                      <p className="truncate text-sm font-medium text-fg">{svc.serviceId}</p>
                      <p className="text-xs text-muted">
                        {svc.upCount} / {svc.instanceCount} instances up
                      </p>
                    </div>
                    <StatusDot status={svc.status} live />
                  </li>
                ))}
              </ul>
            </>
          )}
        </Card>
      </div>

      <ChartCard
        title="Requests per service"
        subtitle="Total requests and errors in the last 24 hours"
        loading={stats.loading && !stats.data}
        error={!stats.data ? stats.error : null}
        onRetry={() => stats.reload()}
        empty={(stats.data || []).length === 0}
      >
        <ResponsiveContainer width="100%" height="100%">
          <BarChart data={stats.data || []} margin={{ top: 8, right: 8, left: -12, bottom: 0 }}>
            <CartesianGrid stroke={chart.grid} strokeDasharray="3 3" vertical={false} />
            <XAxis dataKey="service" tick={chart.axisTick} tickLine={false} axisLine={{ stroke: chart.grid }} />
            <YAxis tick={chart.axisTick} tickLine={false} axisLine={false} allowDecimals={false} />
            <Tooltip {...chart.tooltip} />
            <Legend wrapperStyle={chart.legendStyle} />
            <Bar dataKey="requests" name="Requests" fill={chart.primary} radius={[4, 4, 0, 0]} />
            <Bar dataKey="errors" name="Errors" fill={chart.error} radius={[4, 4, 0, 0]} />
          </BarChart>
        </ResponsiveContainer>
      </ChartCard>
    </div>
  )
}

function UserDashboard() {
  const { user } = useAuth()
  const orders = useAsync(() => ordersApi.my({ page: 0, size: 5 }), [])
  const payments = useAsync(() => paymentsApi.my({ page: 0, size: 5 }), [])

  return (
    <div>
      <PageHeader title={`Welcome, ${user?.fullName || ''}`} description="A summary of your recent activity." />

      <div className="mb-6 grid grid-cols-1 gap-4 sm:grid-cols-2">
        <StatCard
          label="Your orders"
          icon={ShoppingCart}
          loading={orders.loading && !orders.data}
          value={formatNumber(orders.data?.totalElements ?? 0)}
          hint="All orders placed with your account"
        />
        <StatCard
          label="Your payments"
          icon={CreditCard}
          loading={payments.loading && !payments.data}
          value={formatNumber(payments.data?.totalElements ?? 0)}
          hint="Payments made for your orders"
        />
      </div>

      <div className="grid gap-6 lg:grid-cols-2">
        <Card
          title="Recent orders"
          actions={
            <Link to="/orders" className="text-xs font-medium text-accent hover:underline">
              View all
            </Link>
          }
        >
          {orders.loading && !orders.data ? (
            <Skeleton className="h-40 w-full" />
          ) : orders.error ? (
            <ErrorState error={orders.error} onRetry={() => orders.reload()} compact />
          ) : orders.data.content.length === 0 ? (
            <EmptyState icon={ShoppingCart} title="No orders yet" description="Browse the catalogue and place your first order." />
          ) : (
            <ul className="divide-y divide-line">
              {orders.data.content.map((o) => (
                <li key={o.id} className="flex items-center justify-between gap-3 py-3">
                  <div className="min-w-0">
                    <p className="text-sm font-medium text-fg">Order #{o.id}</p>
                    <p className="text-xs text-muted">
                      {formatDateTime(o.createdAt)} ({formatRelative(o.createdAt)})
                    </p>
                  </div>
                  <div className="flex shrink-0 flex-col items-end gap-1">
                    <span className="text-sm font-medium text-fg">{formatMoney(o.totalAmount)}</span>
                    <StatusBadge status={o.status} />
                  </div>
                </li>
              ))}
            </ul>
          )}
        </Card>

        <Card
          title="Recent payments"
          actions={
            <Link to="/payments" className="text-xs font-medium text-accent hover:underline">
              View all
            </Link>
          }
        >
          {payments.loading && !payments.data ? (
            <Skeleton className="h-40 w-full" />
          ) : payments.error ? (
            <ErrorState error={payments.error} onRetry={() => payments.reload()} compact />
          ) : payments.data.content.length === 0 ? (
            <EmptyState icon={CheckCircle2} title="No payments yet" description="Payments appear here after you pay for an order." />
          ) : (
            <ul className="divide-y divide-line">
              {payments.data.content.map((p) => (
                <li key={p.id} className="flex items-center justify-between gap-3 py-3">
                  <div className="min-w-0">
                    <p className="text-sm font-medium text-fg">
                      Order #{p.orderId} via {p.method}
                    </p>
                    <p className="text-xs text-muted">{formatDateTime(p.createdAt)}</p>
                  </div>
                  <div className="flex shrink-0 flex-col items-end gap-1">
                    <span className="text-sm font-medium text-fg">{formatMoney(p.amount)}</span>
                    <StatusBadge status={p.status} />
                  </div>
                </li>
              ))}
            </ul>
          )}
        </Card>
      </div>
    </div>
  )
}

export default function Dashboard() {
  const { isAdmin } = useAuth()
  return isAdmin ? <AdminDashboard /> : <UserDashboard />
}
