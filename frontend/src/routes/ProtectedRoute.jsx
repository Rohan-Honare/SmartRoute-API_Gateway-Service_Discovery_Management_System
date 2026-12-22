import { Navigate, useLocation } from 'react-router-dom'
import { ShieldAlert } from 'lucide-react'
import { useAuth } from '../context/AuthContext'
import EmptyState from '../components/EmptyState'

/** Requires authentication; optional `roles` restricts to users holding at least one of them. */
export default function ProtectedRoute({ roles, children }) {
  const { isAuthenticated, hasAnyRole } = useAuth()
  const location = useLocation()

  if (!isAuthenticated) {
    return <Navigate to="/login" replace state={{ from: location.pathname }} />
  }

  if (roles && !hasAnyRole(roles)) {
    return (
      <EmptyState
        icon={ShieldAlert}
        title="Access denied"
        description="You do not have permission to view this page."
      />
    )
  }

  return children
}
