import { Loader2 } from 'lucide-react'

const VARIANTS = {
  primary: 'bg-brand text-brand-fg hover:bg-brand-hover border border-transparent',
  secondary: 'bg-surface text-fg border border-line hover:bg-surface-2',
  danger: 'bg-danger text-white border border-transparent hover:opacity-90 dark:text-[#1a0505]',
  ghost: 'bg-transparent text-muted border border-transparent hover:bg-surface-2 hover:text-fg',
}

const SIZES = {
  sm: 'h-8 px-3 text-xs gap-1.5',
  md: 'h-10 px-4 text-sm gap-2',
}

export default function Button({
  variant = 'primary',
  size = 'md',
  loading = false,
  disabled = false,
  icon: Icon,
  className = '',
  children,
  type = 'button',
  ...rest
}) {
  return (
    <button
      type={type}
      disabled={disabled || loading}
      className={`inline-flex items-center justify-center rounded-lg font-medium transition-colors disabled:cursor-not-allowed disabled:opacity-50 ${VARIANTS[variant]} ${SIZES[size]} ${className}`}
      {...rest}
    >
      {loading ? <Loader2 size={16} className="animate-spin" aria-hidden="true" /> : Icon ? <Icon size={16} aria-hidden="true" /> : null}
      {children}
    </button>
  )
}

export function IconButton({ icon: Icon, label, className = '', danger = false, ...rest }) {
  return (
    <button
      type="button"
      aria-label={label}
      title={label}
      className={`inline-flex h-8 w-8 items-center justify-center rounded-lg border border-transparent transition-colors disabled:cursor-not-allowed disabled:opacity-40 ${
        danger ? 'text-danger hover:bg-danger-soft' : 'text-muted hover:bg-surface-2 hover:text-fg'
      } ${className}`}
      {...rest}
    >
      <Icon size={16} aria-hidden="true" />
    </button>
  )
}
