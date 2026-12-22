import { useId } from 'react'
import { ChevronDown } from 'lucide-react'

/**
 * options: [{ value, label }] or plain strings.
 * Use `label` for a visible label and `ariaLabel` when the control is used inside a filter bar.
 */
export default function Select({
  value,
  onChange,
  options = [],
  label,
  ariaLabel,
  error,
  className = '',
  containerClassName = '',
  disabled = false,
  placeholder,
}) {
  const id = useId()
  const normalized = options.map((o) => (typeof o === 'string' ? { value: o, label: o } : o))
  return (
    <div className={containerClassName}>
      {label && (
        <label htmlFor={id} className="mb-1.5 block text-sm font-medium text-fg">
          {label}
        </label>
      )}
      <div className="relative">
        <select
          id={id}
          aria-label={ariaLabel || label}
          value={value}
          disabled={disabled}
          onChange={(e) => onChange(e.target.value)}
          className={`h-10 w-full appearance-none rounded-lg border bg-surface pl-3 pr-9 text-sm text-fg focus:border-accent focus:outline-none focus:ring-2 focus:ring-accent/30 disabled:opacity-60 ${
            error ? 'border-danger' : 'border-line'
          } ${className}`}
        >
          {placeholder !== undefined && <option value="">{placeholder}</option>}
          {normalized.map((o) => (
            <option key={o.value} value={o.value}>
              {o.label}
            </option>
          ))}
        </select>
        <ChevronDown
          size={16}
          className="pointer-events-none absolute right-3 top-1/2 -translate-y-1/2 text-muted"
          aria-hidden="true"
        />
      </div>
      {error && (
        <p className="mt-1 text-xs text-danger" role="alert">
          {error}
        </p>
      )}
    </div>
  )
}
