import { useEffect, useState } from 'react'
import { Package, Pencil, Plus, Tags, Trash2 } from 'lucide-react'
import PageHeader from '../components/PageHeader'
import DataTable from '../components/DataTable'
import SearchInput from '../components/SearchInput'
import Select from '../components/Select'
import StatusBadge from '../components/StatusBadge'
import Modal from '../components/Modal'
import ConfirmDialog from '../components/ConfirmDialog'
import Button, { IconButton } from '../components/Button'
import { FormField, TextArea, TextInput } from '../components/FormField'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'
import useAsync from '../hooks/useAsync'
import useDebounce from '../hooks/useDebounce'
import { productsApi } from '../api/productsApi'
import { formatMoney, formatNumber } from '../utils/formatters'
import { getFieldErrors } from '../utils/errors'

const SORTS = [
  { value: 'createdAt,desc', label: 'Newest first' },
  { value: 'name,asc', label: 'Name A to Z' },
  { value: 'name,desc', label: 'Name Z to A' },
  { value: 'price,asc', label: 'Price low to high' },
  { value: 'price,desc', label: 'Price high to low' },
  { value: 'stockQuantity,asc', label: 'Stock low to high' },
]

const ACTIVE_OPTIONS = [
  { value: '', label: 'Active and inactive' },
  { value: 'true', label: 'Active only' },
  { value: 'false', label: 'Inactive only' },
]

const EMPTY_FORM = {
  name: '',
  sku: '',
  description: '',
  price: '',
  stockQuantity: '0',
  categoryId: '',
  imageUrl: '',
  active: true,
}

function validateProduct(f) {
  const e = {}
  const name = f.name.trim()
  if (name.length < 2 || name.length > 150) e.name = 'Name must be 2 to 150 characters'
  const sku = f.sku.trim()
  if (sku.length < 3 || sku.length > 50) e.sku = 'SKU must be 3 to 50 characters'
  if (f.description.length > 2000) e.description = 'Description must be at most 2000 characters'
  const price = Number(f.price)
  if (f.price === '' || Number.isNaN(price) || price <= 0) e.price = 'Price must be greater than 0'
  const stock = Number(f.stockQuantity)
  if (f.stockQuantity === '' || !Number.isInteger(stock) || stock < 0) e.stockQuantity = 'Stock must be a whole number, 0 or more'
  if (!f.categoryId) e.categoryId = 'Select a category'
  if (f.imageUrl.length > 500) e.imageUrl = 'Image URL must be at most 500 characters'
  return e
}

function ProductFormModal({ open, product, categories, onClose, onSaved }) {
  const toast = useToast()
  const [form, setForm] = useState(EMPTY_FORM)
  const [errors, setErrors] = useState({})
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    if (!open) return
    setErrors({})
    setForm(
      product
        ? {
            name: product.name || '',
            sku: product.sku || '',
            description: product.description || '',
            price: String(product.price ?? ''),
            stockQuantity: String(product.stockQuantity ?? 0),
            categoryId: String(product.categoryId ?? ''),
            imageUrl: product.imageUrl || '',
            active: product.active !== false,
          }
        : EMPTY_FORM,
    )
  }, [open, product])

  const set = (key) => (e) => setForm((f) => ({ ...f, [key]: e.target.value }))

  const submit = async (ev) => {
    ev.preventDefault()
    const v = validateProduct(form)
    setErrors(v)
    if (Object.keys(v).length) return
    setSaving(true)
    const payload = {
      name: form.name.trim(),
      sku: form.sku.trim(),
      description: form.description.trim() || null,
      price: Number(form.price),
      stockQuantity: Number(form.stockQuantity),
      categoryId: Number(form.categoryId),
      imageUrl: form.imageUrl.trim() || null,
      active: form.active,
    }
    try {
      if (product) await productsApi.update(product.id, payload)
      else await productsApi.create(payload)
      toast.success(product ? 'Product updated.' : 'Product created.')
      onSaved()
    } catch (err) {
      const fields = getFieldErrors(err)
      setErrors(fields)
      // field errors are shown inline; other errors (409 duplicate sku, 404 category) become toasts
      if (Object.keys(fields).length === 0) toast.apiError(err, 'Could not save the product.')
      else toast.error(err.response?.data?.message || 'Validation failed')
    } finally {
      setSaving(false)
    }
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={product ? 'Edit product' : 'New product'}
      size="lg"
      closeDisabled={saving}
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={saving}>
            Cancel
          </Button>
          <Button type="submit" form="product-form" loading={saving}>
            {product ? 'Save changes' : 'Create product'}
          </Button>
        </>
      }
    >
      <form id="product-form" onSubmit={submit} noValidate className="grid gap-4 sm:grid-cols-2">
        <TextInput label="Name" required value={form.name} onChange={set('name')} error={errors.name} containerClassName="sm:col-span-2" />
        <TextInput label="SKU" required value={form.sku} onChange={set('sku')} error={errors.sku} />
        <FormField label="Category" required error={errors.categoryId}>
          <Select
            ariaLabel="Category"
            value={form.categoryId}
            onChange={(v) => setForm((f) => ({ ...f, categoryId: v }))}
            options={categories.map((c) => ({ value: String(c.id), label: c.name }))}
            placeholder="Select a category"
            error={errors.categoryId ? ' ' : undefined}
          />
        </FormField>
        <TextInput label="Price (INR)" required type="number" min="0" step="0.01" value={form.price} onChange={set('price')} error={errors.price} />
        <TextInput label="Stock quantity" required type="number" min="0" step="1" value={form.stockQuantity} onChange={set('stockQuantity')} error={errors.stockQuantity} />
        <TextInput label="Image URL" value={form.imageUrl} onChange={set('imageUrl')} error={errors.imageUrl} containerClassName="sm:col-span-2" />
        <TextArea label="Description" value={form.description} onChange={set('description')} error={errors.description} containerClassName="sm:col-span-2" />
        <label className="flex cursor-pointer items-center gap-3 sm:col-span-2">
          <input
            type="checkbox"
            checked={form.active}
            onChange={(e) => setForm((f) => ({ ...f, active: e.target.checked }))}
            className="h-4 w-4 accent-[var(--accent)]"
          />
          <span className="text-sm text-fg">Active (visible to customers)</span>
        </label>
      </form>
    </Modal>
  )
}

function CategoriesModal({ open, onClose, categories, loading, onChanged }) {
  const toast = useToast()
  const [editing, setEditing] = useState(null) // null | {} (new) | category
  const [form, setForm] = useState({ name: '', description: '' })
  const [errors, setErrors] = useState({})
  const [saving, setSaving] = useState(false)
  const [deleteTarget, setDeleteTarget] = useState(null)
  const [deleting, setDeleting] = useState(false)

  useEffect(() => {
    if (!open) {
      setEditing(null)
      setErrors({})
    }
  }, [open])

  const startEdit = (c) => {
    setEditing(c)
    setErrors({})
    setForm({ name: c?.name || '', description: c?.description || '' })
  }

  const save = async (ev) => {
    ev.preventDefault()
    const v = {}
    const name = form.name.trim()
    if (name.length < 2 || name.length > 100) v.name = 'Name must be 2 to 100 characters'
    if (form.description.length > 500) v.description = 'Description must be at most 500 characters'
    setErrors(v)
    if (Object.keys(v).length) return
    setSaving(true)
    try {
      const payload = { name, description: form.description.trim() || null }
      if (editing?.id) await productsApi.updateCategory(editing.id, payload)
      else await productsApi.createCategory(payload)
      toast.success(editing?.id ? 'Category updated.' : 'Category created.')
      setEditing(null)
      onChanged()
    } catch (err) {
      setErrors(getFieldErrors(err))
      toast.apiError(err, 'Could not save the category.')
    } finally {
      setSaving(false)
    }
  }

  const remove = async () => {
    setDeleting(true)
    try {
      await productsApi.removeCategory(deleteTarget.id)
      toast.success('Category deleted.')
      setDeleteTarget(null)
      onChanged()
    } catch (err) {
      toast.apiError(err, 'Could not delete the category.')
      setDeleteTarget(null)
    } finally {
      setDeleting(false)
    }
  }

  return (
    <>
      <Modal
        open={open}
        onClose={onClose}
        title="Manage categories"
        size="md"
        footer={
          !editing && (
            <Button icon={Plus} onClick={() => startEdit({})}>
              New category
            </Button>
          )
        }
      >
        {editing ? (
          <form onSubmit={save} noValidate className="space-y-4">
            <TextInput label="Name" required value={form.name} onChange={(e) => setForm((f) => ({ ...f, name: e.target.value }))} error={errors.name} />
            <TextArea label="Description" value={form.description} onChange={(e) => setForm((f) => ({ ...f, description: e.target.value }))} error={errors.description} />
            <div className="flex justify-end gap-2">
              <Button variant="secondary" onClick={() => setEditing(null)} disabled={saving}>
                Back
              </Button>
              <Button type="submit" loading={saving}>
                {editing.id ? 'Save category' : 'Create category'}
              </Button>
            </div>
          </form>
        ) : loading ? (
          <p className="text-sm text-muted">Loading categories...</p>
        ) : categories.length === 0 ? (
          <p className="py-6 text-center text-sm text-muted">No categories yet. Create the first one.</p>
        ) : (
          <ul className="divide-y divide-line">
            {categories.map((c) => (
              <li key={c.id} className="flex items-center justify-between gap-3 py-3">
                <div className="min-w-0">
                  <p className="truncate text-sm font-medium text-fg">{c.name}</p>
                  <p className="truncate text-xs text-muted">
                    {c.productCount} product{c.productCount === 1 ? '' : 's'}
                    {c.description ? ` - ${c.description}` : ''}
                  </p>
                </div>
                <div className="flex shrink-0 gap-0.5">
                  <IconButton icon={Pencil} label={`Edit ${c.name}`} onClick={() => startEdit(c)} />
                  <IconButton
                    icon={Trash2}
                    label={c.productCount > 0 ? 'Category still has products' : `Delete ${c.name}`}
                    danger
                    disabled={c.productCount > 0}
                    onClick={() => setDeleteTarget(c)}
                  />
                </div>
              </li>
            ))}
          </ul>
        )}
      </Modal>
      <ConfirmDialog
        open={Boolean(deleteTarget)}
        onClose={() => setDeleteTarget(null)}
        onConfirm={remove}
        loading={deleting}
        title="Delete category"
        message={`Delete the category "${deleteTarget?.name}"? This cannot be undone.`}
        confirmLabel="Delete"
      />
    </>
  )
}

export default function Products() {
  const { isAdmin } = useAuth()
  const toast = useToast()
  const [search, setSearch] = useState('')
  const [categoryId, setCategoryId] = useState('')
  const [minPrice, setMinPrice] = useState('')
  const [maxPrice, setMaxPrice] = useState('')
  const [active, setActive] = useState('')
  const [sort, setSort] = useState('createdAt,desc')
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const debouncedSearch = useDebounce(search)
  const debouncedMin = useDebounce(minPrice, 500)
  const debouncedMax = useDebounce(maxPrice, 500)

  const [formOpen, setFormOpen] = useState(false)
  const [editing, setEditing] = useState(null)
  const [deleteTarget, setDeleteTarget] = useState(null)
  const [deleting, setDeleting] = useState(false)
  const [categoriesOpen, setCategoriesOpen] = useState(false)

  useEffect(() => {
    setPage(0)
  }, [debouncedSearch, categoryId, debouncedMin, debouncedMax, active, sort, size])

  const categories = useAsync(() => productsApi.categories(), [])
  const { data, loading, error, reload } = useAsync(
    () =>
      productsApi.list({
        search: debouncedSearch.trim(),
        categoryId,
        minPrice: debouncedMin,
        maxPrice: debouncedMax,
        active: isAdmin ? active : '',
        page,
        size,
        sort,
      }),
    [debouncedSearch, categoryId, debouncedMin, debouncedMax, active, sort, page, size, isAdmin],
  )

  const categoryList = categories.data || []

  const openCreate = () => {
    setEditing(null)
    setFormOpen(true)
  }
  const openEdit = (p) => {
    setEditing(p)
    setFormOpen(true)
  }

  const confirmDelete = async () => {
    setDeleting(true)
    try {
      await productsApi.remove(deleteTarget.id)
      toast.success('Product deleted.')
      setDeleteTarget(null)
      reload({ silent: true })
      categories.reload({ silent: true })
    } catch (err) {
      toast.apiError(err, 'Could not delete the product.')
      setDeleteTarget(null)
    } finally {
      setDeleting(false)
    }
  }

  const columns = [
    {
      key: 'name',
      header: 'Product',
      render: (p) => (
        <div className="min-w-0">
          <p className="truncate font-medium text-fg">{p.name}</p>
          <p className="truncate font-mono text-xs text-muted">{p.sku}</p>
        </div>
      ),
    },
    { key: 'categoryName', header: 'Category', render: (p) => <span className="text-sm">{p.categoryName || '-'}</span> },
    { key: 'price', header: 'Price', render: (p) => <span className="whitespace-nowrap font-medium">{formatMoney(p.price)}</span> },
    {
      key: 'stockQuantity',
      header: 'Stock',
      render: (p) => (
        <span className={p.stockQuantity === 0 ? 'font-medium text-danger' : p.stockQuantity < 10 ? 'font-medium text-warning' : ''}>
          {formatNumber(p.stockQuantity)}
        </span>
      ),
    },
    ...(isAdmin
      ? [
          { key: 'active', header: 'Status', render: (p) => <StatusBadge tone={p.active ? 'success' : 'neutral'} label={p.active ? 'Active' : 'Inactive'} /> },
          {
            key: 'actions',
            header: 'Actions',
            render: (p) => (
              <div className="flex gap-0.5">
                <IconButton icon={Pencil} label={`Edit ${p.name}`} onClick={() => openEdit(p)} />
                <IconButton icon={Trash2} label={`Delete ${p.name}`} danger onClick={() => setDeleteTarget(p)} />
              </div>
            ),
          },
        ]
      : [{ key: 'description', header: 'Description', render: (p) => <span className="line-clamp-2 max-w-xs text-xs text-muted">{p.description || '-'}</span> }]),
  ]

  return (
    <div>
      <PageHeader
        title="Products"
        description={isAdmin ? 'Manage the product catalogue.' : 'Browse the product catalogue.'}
        actions={
          isAdmin && (
            <>
              <Button variant="secondary" icon={Tags} onClick={() => setCategoriesOpen(true)}>
                Categories
              </Button>
              <Button icon={Plus} onClick={openCreate}>
                New product
              </Button>
            </>
          )
        }
      />

      <div className="mb-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-6">
        <SearchInput className="sm:col-span-2" value={search} onChange={setSearch} placeholder="Search name, SKU or description" />
        <Select
          ariaLabel="Filter by category"
          value={categoryId}
          onChange={setCategoryId}
          options={[{ value: '', label: 'All categories' }, ...categoryList.map((c) => ({ value: String(c.id), label: c.name }))]}
        />
        <div className="grid grid-cols-2 gap-2">
          <input
            type="number"
            min="0"
            aria-label="Minimum price"
            placeholder="Min price"
            value={minPrice}
            onChange={(e) => setMinPrice(e.target.value)}
            className="h-10 w-full rounded-lg border border-line bg-surface px-3 text-sm text-fg placeholder:text-muted/70 focus:border-accent focus:outline-none focus:ring-2 focus:ring-accent/30"
          />
          <input
            type="number"
            min="0"
            aria-label="Maximum price"
            placeholder="Max price"
            value={maxPrice}
            onChange={(e) => setMaxPrice(e.target.value)}
            className="h-10 w-full rounded-lg border border-line bg-surface px-3 text-sm text-fg placeholder:text-muted/70 focus:border-accent focus:outline-none focus:ring-2 focus:ring-accent/30"
          />
        </div>
        <Select ariaLabel="Sort products" value={sort} onChange={setSort} options={SORTS} />
        {isAdmin ? (
          <Select ariaLabel="Filter by active state" value={active} onChange={setActive} options={ACTIVE_OPTIONS} />
        ) : (
          <div />
        )}
      </div>

      <DataTable
        columns={columns}
        rows={data?.content || []}
        loading={loading && !data}
        error={error && !data ? error : null}
        onRetry={() => reload()}
        emptyIcon={Package}
        emptyTitle="No products found"
        emptyDescription="No products match your search and filters."
        emptyAction={isAdmin ? <Button icon={Plus} onClick={openCreate}>New product</Button> : undefined}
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

      {isAdmin && (
        <>
          <ProductFormModal
            open={formOpen}
            product={editing}
            categories={categoryList}
            onClose={() => setFormOpen(false)}
            onSaved={() => {
              setFormOpen(false)
              reload({ silent: true })
              categories.reload({ silent: true })
            }}
          />
          <CategoriesModal
            open={categoriesOpen}
            onClose={() => setCategoriesOpen(false)}
            categories={categoryList}
            loading={categories.loading && !categories.data}
            onChanged={() => {
              categories.reload({ silent: true })
              reload({ silent: true })
            }}
          />
          <ConfirmDialog
            open={Boolean(deleteTarget)}
            onClose={() => setDeleteTarget(null)}
            onConfirm={confirmDelete}
            loading={deleting}
            title="Delete product"
            message={`Delete "${deleteTarget?.name}"? This cannot be undone.`}
            confirmLabel="Delete"
          />
        </>
      )}
    </div>
  )
}
