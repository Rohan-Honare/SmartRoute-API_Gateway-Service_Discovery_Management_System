import { useEffect, useRef, useState } from 'react'
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom'
import {
  Activity,
  BarChart3,
  ChevronDown,
  CreditCard,
  FileText,
  LayoutDashboard,
  LogOut,
  Menu,
  Moon,
  Network,
  Package,
  PanelLeftClose,
  PanelLeftOpen,
  ServerCog,
  ShoppingCart,
  Sun,
  User,
  Users,
  X,
  Waypoints,
} from 'lucide-react'
import { useAuth } from '../context/AuthContext'
import { useTheme } from '../context/ThemeContext'

const NAV = [
  { to: '/', label: 'Dashboard', icon: LayoutDashboard, end: true },
  { to: '/services', label: 'Service Registry', icon: Network, roles: ['ADMIN'] },
  { to: '/monitoring', label: 'Service Monitoring', icon: Activity, roles: ['ADMIN'] },
  { to: '/gateway', label: 'API Gateway', icon: ServerCog, roles: ['ADMIN'] },
  { to: '/logs', label: 'Request Logs', icon: FileText, roles: ['ADMIN'] },
  { to: '/analytics', label: 'Analytics', icon: BarChart3, roles: ['ADMIN'] },
  { to: '/users', label: 'Users', icon: Users, roles: ['ADMIN'] },
  { to: '/products', label: 'Products', icon: Package },
  { to: '/orders', label: 'Orders', icon: ShoppingCart },
  { to: '/payments', label: 'Payments', icon: CreditCard },
  { to: '/profile', label: 'Profile', icon: User },
]

const COLLAPSE_KEY = 'smartroute.sidebar'

function initials(name) {
  if (!name) return '?'
  return name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((p) => p[0].toUpperCase())
    .join('')
}

function SidebarContent({ collapsed, onNavigate, onClose, mobile }) {
  const { hasAnyRole } = useAuth()
  const items = NAV.filter((n) => hasAnyRole(n.roles))
  const showLabels = mobile || !collapsed
  return (
    <div className="flex h-full flex-col bg-sidebar text-sidebar-fg">
      <div className={`flex h-16 shrink-0 items-center gap-2.5 border-b border-white/10 ${showLabels ? 'px-5' : 'justify-center px-2'}`}>
        <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-white/10 text-white">
          <Waypoints size={20} aria-hidden="true" />
        </span>
        {showLabels && <span className="text-lg font-semibold tracking-tight text-white">SmartRoute</span>}
        {mobile && (
          <button type="button" onClick={onClose} aria-label="Close menu" className="ml-auto rounded-lg p-1.5 text-sidebar-fg hover:bg-sidebar-hover">
            <X size={18} />
          </button>
        )}
      </div>
      <nav className="flex-1 space-y-1 overflow-y-auto px-3 py-4" aria-label="Main navigation">
        {items.map(({ to, label, icon: Icon, end }) => (
          <NavLink
            key={to}
            to={to}
            end={end}
            onClick={onNavigate}
            title={showLabels ? undefined : label}
            className={({ isActive }) =>
              `flex items-center gap-3 rounded-lg px-3 py-2.5 text-sm font-medium transition-colors ${
                showLabels ? '' : 'justify-center'
              } ${isActive ? 'bg-white/15 text-white' : 'hover:bg-sidebar-hover hover:text-white'}`
            }
          >
            <Icon size={18} className="shrink-0" aria-hidden="true" />
            {showLabels ? <span className="truncate">{label}</span> : <span className="sr-only">{label}</span>}
          </NavLink>
        ))}
      </nav>
    </div>
  )
}

export default function AppLayout() {
  const { user, logout } = useAuth()
  const { resolved, toggle } = useTheme()
  const navigate = useNavigate()
  const location = useLocation()
  const [collapsed, setCollapsed] = useState(() => {
    try {
      return localStorage.getItem(COLLAPSE_KEY) === 'collapsed'
    } catch {
      return false
    }
  })
  const [mobileOpen, setMobileOpen] = useState(false)
  const [menuOpen, setMenuOpen] = useState(false)
  const menuRef = useRef(null)

  useEffect(() => {
    setMobileOpen(false)
    setMenuOpen(false)
  }, [location.pathname])

  useEffect(() => {
    if (!menuOpen) return undefined
    const onDown = (e) => {
      if (menuRef.current && !menuRef.current.contains(e.target)) setMenuOpen(false)
    }
    const onKey = (e) => e.key === 'Escape' && setMenuOpen(false)
    document.addEventListener('mousedown', onDown)
    document.addEventListener('keydown', onKey)
    return () => {
      document.removeEventListener('mousedown', onDown)
      document.removeEventListener('keydown', onKey)
    }
  }, [menuOpen])

  const toggleCollapsed = () => {
    setCollapsed((c) => {
      const next = !c
      try {
        localStorage.setItem(COLLAPSE_KEY, next ? 'collapsed' : 'expanded')
      } catch {
        // ignore
      }
      return next
    })
  }

  const handleLogout = () => {
    logout()
    navigate('/login', { replace: true })
  }

  return (
    <div className="flex h-full bg-app">
      <aside className={`hidden shrink-0 transition-[width] duration-200 lg:block ${collapsed ? 'w-[72px]' : 'w-64'}`}>
        <SidebarContent collapsed={collapsed} />
      </aside>

      {mobileOpen && (
        <div className="fixed inset-0 z-40 lg:hidden">
          <div className="absolute inset-0 bg-[#020a16]/60" onClick={() => setMobileOpen(false)} aria-hidden="true" />
          <aside className="sr-slide-in absolute inset-y-0 left-0 w-72 max-w-[85vw] shadow-2xl" style={{ animationName: 'none' }}>
            <SidebarContent mobile onNavigate={() => setMobileOpen(false)} onClose={() => setMobileOpen(false)} />
          </aside>
        </div>
      )}

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="flex h-16 shrink-0 items-center gap-3 border-b border-line bg-surface px-4 sm:px-6">
          <button
            type="button"
            onClick={() => setMobileOpen(true)}
            aria-label="Open menu"
            className="rounded-lg p-2 text-muted hover:bg-surface-2 hover:text-fg lg:hidden"
          >
            <Menu size={20} />
          </button>
          <button
            type="button"
            onClick={toggleCollapsed}
            aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
            className="hidden rounded-lg p-2 text-muted hover:bg-surface-2 hover:text-fg lg:inline-flex"
          >
            {collapsed ? <PanelLeftOpen size={20} /> : <PanelLeftClose size={20} />}
          </button>
          <div className="ml-auto flex items-center gap-2">
            <button
              type="button"
              onClick={toggle}
              aria-label={resolved === 'dark' ? 'Switch to light theme' : 'Switch to dark theme'}
              className="rounded-lg p-2 text-muted hover:bg-surface-2 hover:text-fg"
            >
              {resolved === 'dark' ? <Sun size={20} /> : <Moon size={20} />}
            </button>
            <div className="relative" ref={menuRef}>
              <button
                type="button"
                onClick={() => setMenuOpen((o) => !o)}
                aria-haspopup="menu"
                aria-expanded={menuOpen}
                className="flex items-center gap-2 rounded-lg p-1.5 pr-2 hover:bg-surface-2"
              >
                <span className="flex h-8 w-8 items-center justify-center rounded-full bg-brand text-xs font-semibold text-brand-fg">
                  {initials(user?.fullName)}
                </span>
                <span className="hidden max-w-[10rem] truncate text-sm font-medium text-fg sm:block">{user?.fullName}</span>
                <ChevronDown size={16} className="text-muted" aria-hidden="true" />
              </button>
              {menuOpen && (
                <div role="menu" className="sr-fade-in absolute right-0 z-30 mt-2 w-60 overflow-hidden rounded-xl border border-line bg-surface shadow-xl">
                  <div className="border-b border-line px-4 py-3">
                    <p className="truncate text-sm font-semibold text-fg">{user?.fullName}</p>
                    <p className="truncate text-xs text-muted">{user?.email}</p>
                    <p className="mt-1 text-xs text-muted">{(user?.roles || []).join(', ')}</p>
                  </div>
                  <button
                    type="button"
                    role="menuitem"
                    onClick={() => navigate('/profile')}
                    className="flex w-full items-center gap-2 px-4 py-2.5 text-left text-sm text-fg hover:bg-surface-2"
                  >
                    <User size={16} aria-hidden="true" /> Profile and settings
                  </button>
                  <button
                    type="button"
                    role="menuitem"
                    onClick={handleLogout}
                    className="flex w-full items-center gap-2 px-4 py-2.5 text-left text-sm text-danger hover:bg-surface-2"
                  >
                    <LogOut size={16} aria-hidden="true" /> Sign out
                  </button>
                </div>
              )}
            </div>
          </div>
        </header>
        <main className="min-w-0 flex-1 overflow-y-auto">
          <div className="mx-auto w-full max-w-[1400px] px-4 py-6 sm:px-6">
            <Outlet />
          </div>
        </main>
      </div>
    </div>
  )
}
