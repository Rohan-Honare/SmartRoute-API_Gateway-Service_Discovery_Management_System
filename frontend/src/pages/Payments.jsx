import { useEffect, useState } from 'react'
import { CreditCard, Eye } from 'lucide-react'
import PageHeader from '../components/PageHeader'
import DataTable from '../components/DataTable'
import Select from '../components/Select'
import StatusBadge from '../components/StatusBadge'
import Modal from '../components/Modal'
import { IconButton } from '../components/Button'
import { TextInput } from '../components/FormField'
import { useAuth } from '../context/AuthContext'
import useAsync from '../hooks/useAsync'
import useDebounce from '../hooks/useDebounce'
import { paymentsApi } from '../api/paymentsApi'
import { formatDateTime, formatMoney, titleCase } from '../utils/formatters'
import { PAYMENT_STATUSES } from '../utils/status'

function Detail({ label, children }) {
  return (
    <div>
      <dt className="text-xs text-muted">{label}</dt>
      <dd className="mt-0.5 break-all text-sm text-fg">{children ?? '-'}</dd>
    </div>
  )
}

export default function Payments() {
  const { isAdmin } = useAuth()
  const [status, setStatus] = useState('')
  const [orderId, setOrderId] = useState('')
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [selected, setSelected] = useState(null)
  const debouncedOrder = useDebounce(orderId)

  useEffect(() => {
    setPage(0)
  }, [status, debouncedOrder, size])

  const { data, loading, error, reload } = useAsync(
    () =>
      isAdmin
        ? paymentsApi.list({ status, orderId: debouncedOrder.trim(), page, size, sort: 'createdAt,desc' })
        : paymentsApi.my({ status, page, size }),
    [isAdmin, status, debouncedOrder, page, size],
  )

  const columns = [
    { key: 'id', header: 'Payment', render: (p) => <span className="font-medium text-fg">#{p.id}</span> },
    { key: 'orderId', header: 'Order', render: (p) => <span>#{p.orderId}</span> },
    ...(isAdmin ? [{ key: 'userId', header: 'User', render: (p) => <span className="text-xs text-muted">{p.userId}</span> }] : []),
    { key: 'amount', header: 'Amount', render: (p) => <span className="whitespace-nowrap font-medium">{formatMoney(p.amount)}</span> },
    { key: 'method', header: 'Method', render: (p) => titleCase(p.method) },
    { key: 'status', header: 'Status', render: (p) => <StatusBadge status={p.status} /> },
    { key: 'createdAt', header: 'Date', render: (p) => <span className="whitespace-nowrap text-xs">{formatDateTime(p.createdAt)}</span> },
    {
      key: 'actions',
      header: '',
      render: (p) => <IconButton icon={Eye} label={`View payment ${p.id}`} onClick={() => setSelected(p)} />,
    },
  ]

  return (
    <div>
      <PageHeader
        title={isAdmin ? 'Payments' : 'My payments'}
        description={isAdmin ? 'All simulated payments.' : 'Payments made for your orders.'}
      />

      <div className={`mb-4 grid gap-3 ${isAdmin ? 'sm:grid-cols-2 lg:grid-cols-[220px_220px]' : 'sm:grid-cols-[220px]'}`}>
        <Select
          ariaLabel="Filter by status"
          value={status}
          onChange={setStatus}
          options={[{ value: '', label: 'All statuses' }, ...PAYMENT_STATUSES.map((s) => ({ value: s, label: titleCase(s) }))]}
        />
        {isAdmin && (
          <TextInput aria-label="Filter by order ID" type="number" min="1" placeholder="Order ID" value={orderId} onChange={(e) => setOrderId(e.target.value)} />
        )}
      </div>

      <DataTable
        columns={columns}
        rows={data?.content || []}
        loading={loading && !data}
        error={error && !data ? error : null}
        onRetry={() => reload()}
        onRowClick={setSelected}
        emptyIcon={CreditCard}
        emptyTitle="No payments found"
        emptyDescription="Payments appear here after an order is paid."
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

      <Modal open={Boolean(selected)} onClose={() => setSelected(null)} title={selected ? `Payment #${selected.id}` : 'Payment'} size="md">
        {selected && (
          <dl className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <Detail label="Status"><StatusBadge status={selected.status} /></Detail>
            <Detail label="Amount">{formatMoney(selected.amount)} {selected.currency}</Detail>
            <Detail label="Order">#{selected.orderId}</Detail>
            <Detail label="User ID">{selected.userId}</Detail>
            <Detail label="Method">{titleCase(selected.method)}</Detail>
            <Detail label="Date">{formatDateTime(selected.createdAt)}</Detail>
            <Detail label="Transaction reference"><span className="font-mono text-xs">{selected.transactionReference}</span></Detail>
            <Detail label="Idempotency key"><span className="font-mono text-xs">{selected.idempotencyKey}</span></Detail>
            {selected.failureReason && <Detail label="Failure reason">{selected.failureReason}</Detail>}
          </dl>
        )}
      </Modal>
    </div>
  )
}
