import { useEffect, useMemo, useState } from 'react'
import { CreditCard, Eye, Minus, Plus, ShoppingCart, XCircle } from 'lucide-react'
import PageHeader from '../components/PageHeader'
import DataTable from '../components/DataTable'
import Select from '../components/Select'
import SearchInput from '../components/SearchInput'
import StatusBadge from '../components/StatusBadge'
import Modal from '../components/Modal'
import ConfirmDialog from '../components/ConfirmDialog'
import ErrorState from '../components/ErrorState'
import Button, { IconButton } from '../components/Button'
import { FormField, TextArea, TextInput } from '../components/FormField'
import { Skeleton } from '../components/Spinner'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'
import useAsync from '../hooks/useAsync'
import { ordersApi } from '../api/ordersApi'
import { productsApi } from '../api/productsApi'
import { paymentsApi } from '../api/paymentsApi'
import { formatDateTime, formatMoney, formatNumber, newIdempotencyKey, titleCase } from '../utils/formatters'
import { getFieldErrors } from '../utils/errors'
import { ORDER_STATUSES, PAYMENT_METHODS, nextAdminStatuses } from '../utils/status'

const CAN_PAY_OR_CANCEL = ['CREATED', 'PAYMENT_FAILED']

function NewOrderModal({ open, onClose, onCreated }) {
  const toast = useToast()
  const [search, setSearch] = useState('')
  const [quantities, setQuantities] = useState({})
  const [address, setAddress] = useState('')
  const [errors, setErrors] = useState({})
  const [saving, setSaving] = useState(false)

  const products = useAsync(() => productsApi.list({ page: 0, size: 100, sort: 'name,asc' }), [], { enabled: open })

  useEffect(() => {
    if (open) {
      setSearch('')
      setQuantities({})
      setAddress('')
      setErrors({})
    }
  }, [open])

  const list = useMemo(() => {
    const q = search.trim().toLowerCase()
    return (products.data?.content || []).filter((p) => !q || p.name.toLowerCase().includes(q) || p.sku.toLowerCase().includes(q))
  }, [products.data, search])

  const setQty = (p, value) => {
    const max = Math.min(100, p.stockQuantity)
    const n = Math.max(0, Math.min(max, Number.isNaN(value) ? 0 : value))
    setQuantities((prev) => {
      const next = { ...prev }
      if (n === 0) delete next[p.id]
      else next[p.id] = n
      return next
    })
  }

  const all = products.data?.content || []
  const selected = all.filter((p) => quantities[p.id])
  const total = selected.reduce((sum, p) => sum + Number(p.price) * quantities[p.id], 0)

  const submit = async () => {
    const v = {}
    if (selected.length === 0) v.items = 'Select at least one product'
    if (selected.length > 50) v.items = 'An order can contain at most 50 products'
    const addr = address.trim()
    if (addr.length < 5 || addr.length > 500) v.shippingAddress = 'Shipping address must be 5 to 500 characters'
    setErrors(v)
    if (Object.keys(v).length) return
    setSaving(true)
    try {
      const order = await ordersApi.create({
        items: selected.map((p) => ({ productId: p.id, quantity: quantities[p.id] })),
        shippingAddress: addr,
      })
      toast.success(`Order #${order.id} placed.`)
      onCreated(order)
    } catch (err) {
      setErrors({ ...getFieldErrors(err) })
      toast.apiError(err, 'Could not place the order.')
    } finally {
      setSaving(false)
    }
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      title="New order"
      description="Choose products from the catalogue and enter a shipping address."
      size="lg"
      closeDisabled={saving}
      footer={
        <>
          <span className="mr-auto text-sm text-muted">
            {selected.length} item{selected.length === 1 ? '' : 's'}: <span className="font-semibold text-fg">{formatMoney(total)}</span>
          </span>
          <Button variant="secondary" onClick={onClose} disabled={saving}>
            Cancel
          </Button>
          <Button onClick={submit} loading={saving}>
            Place order
          </Button>
        </>
      }
    >
      <div className="space-y-4">
        <SearchInput value={search} onChange={setSearch} placeholder="Search products" />
        {errors.items && <p className="text-sm text-danger" role="alert">{errors.items}</p>}
        {Object.keys(errors).filter((k) => k.startsWith('items')).length > 0 && !errors.items && (
          <p className="text-sm text-danger" role="alert">Check the quantities (1 to 100 per product).</p>
        )}

        {products.loading && !products.data ? (
          <div className="space-y-2">
            {Array.from({ length: 4 }).map((_, i) => (
              <Skeleton key={i} className="h-14 w-full" />
            ))}
          </div>
        ) : products.error && !products.data ? (
          <ErrorState error={products.error} onRetry={() => products.reload()} compact />
        ) : list.length === 0 ? (
          <p className="py-6 text-center text-sm text-muted">No products available.</p>
        ) : (
          <ul className="max-h-72 divide-y divide-line overflow-y-auto rounded-lg border border-line">
            {list.map((p) => {
              const qty = quantities[p.id] || 0
              const out = p.stockQuantity <= 0
              return (
                <li key={p.id} className={`flex items-center justify-between gap-3 px-3 py-2.5 ${qty ? 'bg-info-soft/50' : ''}`}>
                  <div className="min-w-0">
                    <p className="truncate text-sm font-medium text-fg">{p.name}</p>
                    <p className="text-xs text-muted">
                      {formatMoney(p.price)} - {out ? 'Out of stock' : `${formatNumber(p.stockQuantity)} in stock`}
                    </p>
                  </div>
                  <div className="flex shrink-0 items-center gap-1">
                    <IconButton icon={Minus} label={`Decrease ${p.name}`} disabled={qty === 0} onClick={() => setQty(p, qty - 1)} />
                    <input
                      type="number"
                      min="0"
                      max={Math.min(100, p.stockQuantity)}
                      value={qty}
                      disabled={out}
                      aria-label={`Quantity of ${p.name}`}
                      onChange={(e) => setQty(p, parseInt(e.target.value, 10))}
                      className="h-8 w-14 rounded-lg border border-line bg-surface px-1 text-center text-sm text-fg disabled:opacity-50"
                    />
                    <IconButton icon={Plus} label={`Increase ${p.name}`} disabled={out || qty >= Math.min(100, p.stockQuantity)} onClick={() => setQty(p, qty + 1)} />
                  </div>
                </li>
              )
            })}
          </ul>
        )}

        <TextArea
          label="Shipping address"
          required
          value={address}
          onChange={(e) => setAddress(e.target.value)}
          error={errors.shippingAddress}
        />
      </div>
    </Modal>
  )
}

function PayModal({ order, onClose, onPaid }) {
  const toast = useToast()
  const [method, setMethod] = useState('UPI')
  const [simulateFailure, setSimulateFailure] = useState(false)
  const [key, setKey] = useState(newIdempotencyKey)
  const [paying, setPaying] = useState(false)

  useEffect(() => {
    if (order) {
      setMethod('UPI')
      setSimulateFailure(false)
      setKey(newIdempotencyKey())
    }
  }, [order])

  const pay = async () => {
    setPaying(true)
    try {
      const res = await paymentsApi.create(
        { orderId: order.id, method, simulateOutcome: simulateFailure ? 'FAILURE' : 'SUCCESS', idempotencyKey: key },
        key,
      )
      const payment = res.data
      // a finished attempt (success or simulated failure) is consumed: the next attempt gets a new key
      setKey(newIdempotencyKey())
      if (payment.status === 'SUCCESS') toast.success(`Payment successful for order #${order.id}.`)
      else toast.error(`Payment failed for order #${order.id}: ${payment.failureReason || 'declined'}. You can try again.`)
      onPaid()
    } catch (err) {
      // keep the same key so that a retry of a network failure stays idempotent
      toast.apiError(err, 'Payment could not be processed.')
    } finally {
      setPaying(false)
    }
  }

  return (
    <Modal
      open={Boolean(order)}
      onClose={onClose}
      title={order ? `Pay for order #${order.id}` : 'Pay'}
      description="This is a simulated payment. No card details are collected."
      size="sm"
      closeDisabled={paying}
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={paying}>
            Cancel
          </Button>
          <Button icon={CreditCard} onClick={pay} loading={paying}>
            Pay {order ? formatMoney(order.totalAmount) : ''}
          </Button>
        </>
      }
    >
      {order && (
        <div className="space-y-4">
          <div className="rounded-lg bg-surface-2 px-3 py-2.5 text-sm">
            <div className="flex justify-between">
              <span className="text-muted">Amount</span>
              <span className="font-semibold text-fg">{formatMoney(order.totalAmount)}</span>
            </div>
            <div className="mt-1 flex justify-between">
              <span className="text-muted">Status</span>
              <StatusBadge status={order.status} />
            </div>
          </div>
          <Select
            label="Payment method"
            value={method}
            onChange={setMethod}
            options={PAYMENT_METHODS.map((m) => ({ value: m, label: titleCase(m) }))}
          />
          <label className="flex cursor-pointer items-start gap-3">
            <input
              type="checkbox"
              checked={simulateFailure}
              onChange={(e) => setSimulateFailure(e.target.checked)}
              className="mt-0.5 h-4 w-4 accent-[var(--accent)]"
            />
            <span className="text-sm text-fg">
              Simulate a failed payment
              <span className="block text-xs text-muted">The order moves to Payment failed and can be paid again.</span>
            </span>
          </label>
          <p className="break-all text-xs text-muted">
            Idempotency key: <span className="font-mono">{key}</span>
          </p>
        </div>
      )}
    </Modal>
  )
}

function OrderDetail({ orderId, rev, onClose, onChanged, canAct, canCancel, isAdmin, onPay, onCancel }) {
  const toast = useToast()
  const order = useAsync(() => ordersApi.get(orderId), [orderId, rev], { enabled: Boolean(orderId) })
  const payments = useAsync(() => paymentsApi.byOrder(orderId).catch(() => []), [orderId, rev], { enabled: Boolean(orderId) })
  const [newStatus, setNewStatus] = useState('')
  const [updating, setUpdating] = useState(false)
  const o = order.data

  const nextStatuses = o && isAdmin ? nextAdminStatuses(o.status) : []

  useEffect(() => {
    setNewStatus(nextStatuses[0] || '')
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [o?.status])

  const applyStatus = async () => {
    setUpdating(true)
    try {
      await ordersApi.updateStatus(o.id, newStatus)
      toast.success(`Order #${o.id} marked as ${titleCase(newStatus)}.`)
      order.reload({ silent: true })
      onChanged()
    } catch (err) {
      toast.apiError(err, 'Could not update the order status.')
    } finally {
      setUpdating(false)
    }
  }

  return (
    <Modal
      open={Boolean(orderId)}
      onClose={onClose}
      drawer
      size="md"
      title={`Order #${orderId ?? ''}`}
      footer={
        o && (
          <>
            {isAdmin && nextStatuses.length > 0 && (
              <div className="mr-auto flex items-center gap-2">
                <Select
                  ariaLabel="New status"
                  value={newStatus}
                  onChange={setNewStatus}
                  options={nextStatuses.map((s) => ({ value: s, label: titleCase(s) }))}
                  containerClassName="w-40"
                />
                <Button variant="secondary" onClick={applyStatus} loading={updating}>
                  Update status
                </Button>
              </div>
            )}
            {canCancel(o) && (
              <Button variant="secondary" icon={XCircle} onClick={() => onCancel(o)}>
                Cancel order
              </Button>
            )}
            {canAct(o) && (
              <Button icon={CreditCard} onClick={() => onPay(o)}>
                Pay
              </Button>
            )}
          </>
        )
      }
    >
      {order.loading && !o ? (
        <div className="space-y-3">
          <Skeleton className="h-6 w-1/2" />
          <Skeleton className="h-24 w-full" />
          <Skeleton className="h-32 w-full" />
        </div>
      ) : order.error && !o ? (
        <ErrorState error={order.error} onRetry={() => order.reload()} compact />
      ) : o ? (
        <div className="space-y-5">
          <dl className="grid grid-cols-2 gap-3 text-sm">
            <div>
              <dt className="text-muted">Status</dt>
              <dd className="mt-0.5">
                <StatusBadge status={o.status} />
              </dd>
            </div>
            <div>
              <dt className="text-muted">Total</dt>
              <dd className="mt-0.5 font-semibold text-fg">{formatMoney(o.totalAmount)}</dd>
            </div>
            <div>
              <dt className="text-muted">Placed</dt>
              <dd className="mt-0.5 text-fg">{formatDateTime(o.createdAt)}</dd>
            </div>
            <div>
              <dt className="text-muted">Updated</dt>
              <dd className="mt-0.5 text-fg">{formatDateTime(o.updatedAt)}</dd>
            </div>
            {isAdmin && (
              <div className="col-span-2">
                <dt className="text-muted">Customer</dt>
                <dd className="mt-0.5 break-all text-fg">
                  {o.userEmail} (user {o.userId})
                </dd>
              </div>
            )}
            <div className="col-span-2">
              <dt className="text-muted">Shipping address</dt>
              <dd className="mt-0.5 whitespace-pre-line text-fg">{o.shippingAddress}</dd>
            </div>
            {o.paymentId && (
              <div className="col-span-2">
                <dt className="text-muted">Payment ID</dt>
                <dd className="mt-0.5 text-fg">{o.paymentId}</dd>
              </div>
            )}
          </dl>

          <div>
            <h3 className="mb-2 text-sm font-semibold text-fg">Items</h3>
            <div className="overflow-x-auto rounded-lg border border-line">
              <table className="w-full min-w-[420px] text-left text-sm">
                <thead>
                  <tr className="border-b border-line bg-surface-2/60 text-xs uppercase tracking-wide text-muted">
                    <th className="px-3 py-2 font-semibold">Product</th>
                    <th className="px-3 py-2 text-right font-semibold">Unit price</th>
                    <th className="px-3 py-2 text-right font-semibold">Qty</th>
                    <th className="px-3 py-2 text-right font-semibold">Total</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-line">
                  {(o.items || []).map((i) => (
                    <tr key={`${i.productId}`}>
                      <td className="px-3 py-2 text-fg">{i.productName}</td>
                      <td className="px-3 py-2 text-right">{formatMoney(i.unitPrice)}</td>
                      <td className="px-3 py-2 text-right">{i.quantity}</td>
                      <td className="px-3 py-2 text-right font-medium text-fg">{formatMoney(i.lineTotal)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          {(payments.data || []).length > 0 && (
            <div>
              <h3 className="mb-2 text-sm font-semibold text-fg">Payment attempts</h3>
              <ul className="divide-y divide-line rounded-lg border border-line">
                {payments.data.map((p) => (
                  <li key={p.id} className="flex items-center justify-between gap-3 px-3 py-2 text-sm">
                    <div className="min-w-0">
                      <p className="text-fg">
                        {titleCase(p.method)} - {formatMoney(p.amount)}
                      </p>
                      <p className="text-xs text-muted">{formatDateTime(p.createdAt)}</p>
                    </div>
                    <StatusBadge status={p.status} />
                  </li>
                ))}
              </ul>
            </div>
          )}
        </div>
      ) : null}
    </Modal>
  )
}

export default function Orders() {
  const { user, isAdmin } = useAuth()
  const toast = useToast()
  const [status, setStatus] = useState('')
  const [userId, setUserId] = useState('')
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [newOpen, setNewOpen] = useState(false)
  const [detailId, setDetailId] = useState(null)
  const [payOrder, setPayOrder] = useState(null)
  const [cancelOrder, setCancelOrder] = useState(null)
  const [cancelling, setCancelling] = useState(false)
  const [rev, setRev] = useState(0)

  useEffect(() => {
    setPage(0)
  }, [status, userId, size])

  const { data, loading, error, reload } = useAsync(
    () =>
      isAdmin
        ? ordersApi.list({ status, userId: userId.trim(), page, size, sort: 'createdAt,desc' })
        : ordersApi.my({ status, page, size }),
    [isAdmin, status, userId, page, size],
  )

  const isOwner = (o) => String(o.userId) === String(user?.id)
  // payment-service only lets the owner pay
  const canPay = (o) => isOwner(o) && CAN_PAY_OR_CANCEL.includes(o.status)
  const canCancel = (o) => (isAdmin || isOwner(o)) && CAN_PAY_OR_CANCEL.includes(o.status)

  const refresh = () => {
    reload({ silent: true })
    setRev((r) => r + 1)
  }

  const confirmCancel = async () => {
    setCancelling(true)
    try {
      await ordersApi.cancel(cancelOrder.id)
      toast.success(`Order #${cancelOrder.id} cancelled.`)
      setCancelOrder(null)
      refresh()
    } catch (err) {
      toast.apiError(err, 'Could not cancel the order.')
      setCancelOrder(null)
    } finally {
      setCancelling(false)
    }
  }

  const columns = [
    { key: 'id', header: 'Order', render: (o) => <span className="font-medium text-fg">#{o.id}</span> },
    { key: 'createdAt', header: 'Placed', render: (o) => <span className="whitespace-nowrap text-xs">{formatDateTime(o.createdAt)}</span> },
    ...(isAdmin ? [{ key: 'userEmail', header: 'Customer', render: (o) => <span className="block max-w-[200px] truncate text-xs">{o.userEmail}</span> }] : []),
    { key: 'items', header: 'Items', render: (o) => <span className="text-sm">{(o.items || []).reduce((s, i) => s + i.quantity, 0)}</span> },
    { key: 'totalAmount', header: 'Total', render: (o) => <span className="whitespace-nowrap font-medium">{formatMoney(o.totalAmount)}</span> },
    { key: 'status', header: 'Status', render: (o) => <StatusBadge status={o.status} /> },
    {
      key: 'actions',
      header: 'Actions',
      render: (o) => (
        <div className="flex items-center gap-0.5" onClick={(e) => e.stopPropagation()}>
          <IconButton icon={Eye} label={`View order ${o.id}`} onClick={() => setDetailId(o.id)} />
          {canPay(o) && <IconButton icon={CreditCard} label={`Pay order ${o.id}`} onClick={() => setPayOrder(o)} />}
          {canCancel(o) && <IconButton icon={XCircle} label={`Cancel order ${o.id}`} danger onClick={() => setCancelOrder(o)} />}
        </div>
      ),
    },
  ]

  return (
    <div>
      <PageHeader
        title={isAdmin ? 'Orders' : 'My orders'}
        description={isAdmin ? 'All orders placed by customers.' : 'Orders placed with your account.'}
        actions={
          <Button icon={Plus} onClick={() => setNewOpen(true)}>
            New order
          </Button>
        }
      />

      <div className={`mb-4 grid gap-3 ${isAdmin ? 'sm:grid-cols-2 lg:grid-cols-[220px_220px]' : 'sm:grid-cols-[220px]'}`}>
        <Select
          ariaLabel="Filter by status"
          value={status}
          onChange={setStatus}
          options={[{ value: '', label: 'All statuses' }, ...ORDER_STATUSES.map((s) => ({ value: s, label: titleCase(s) }))]}
        />
        {isAdmin && (
          <TextInput aria-label="Filter by user ID" type="number" min="1" placeholder="User ID" value={userId} onChange={(e) => setUserId(e.target.value)} />
        )}
      </div>

      <DataTable
        columns={columns}
        rows={data?.content || []}
        loading={loading && !data}
        error={error && !data ? error : null}
        onRetry={() => reload()}
        onRowClick={(o) => setDetailId(o.id)}
        emptyIcon={ShoppingCart}
        emptyTitle="No orders found"
        emptyDescription={status ? 'No orders have this status.' : 'Place your first order to see it here.'}
        emptyAction={<Button icon={Plus} onClick={() => setNewOpen(true)}>New order</Button>}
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

      <NewOrderModal
        open={newOpen}
        onClose={() => setNewOpen(false)}
        onCreated={(order) => {
          setNewOpen(false)
          refresh()
          setDetailId(order.id)
        }}
      />

      <OrderDetail
        key={detailId ?? 'none'}
        orderId={detailId}
        rev={rev}
        onClose={() => setDetailId(null)}
        onChanged={refresh}
        canAct={canPay}
        canCancel={canCancel}
        isAdmin={isAdmin}
        onPay={(o) => setPayOrder(o)}
        onCancel={(o) => setCancelOrder(o)}
      />

      <PayModal
        order={payOrder}
        onClose={() => setPayOrder(null)}
        onPaid={() => {
          setPayOrder(null)
          refresh()
        }}
      />

      <ConfirmDialog
        open={Boolean(cancelOrder)}
        onClose={() => setCancelOrder(null)}
        onConfirm={confirmCancel}
        loading={cancelling}
        title="Cancel order"
        message={`Cancel order #${cancelOrder?.id}? Reserved stock is released and this cannot be undone.`}
        confirmLabel="Cancel order"
        cancelLabel="Keep order"
      />
    </div>
  )
}
