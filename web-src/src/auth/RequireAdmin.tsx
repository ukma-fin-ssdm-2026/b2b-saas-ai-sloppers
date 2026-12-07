import type { ReactNode } from 'react'
import { Navigate, useLocation, useParams } from 'react-router-dom'
import { useAuth } from './AuthContext'

export function RequireAdmin({ children }: { children: ReactNode }) {
  const { isAuthenticated, canAccessAdmin } = useAuth()
  const location = useLocation()

  if (!isAuthenticated) {
    return (
      <Navigate to="/login" replace state={{ from: location.pathname }} />
    )
  }

  if (!canAccessAdmin) {
    return <Navigate to="/" replace />
  }

  return children
}

export function RequireGlobalAdmin({ children }: { children: ReactNode }) {
  const { isGlobalAdmin } = useAuth()

  if (!isGlobalAdmin) {
    return <Navigate to="/admin" replace />
  }

  return children
}

export function RequireOrganizationAccess({
  children,
}: {
  children: ReactNode
}) {
  const { organizationId } = useParams<{ organizationId: string }>()
  const { isGlobalAdmin, headOf } = useAuth()

  if (!isGlobalAdmin && (!organizationId || !headOf.includes(organizationId))) {
    return <Navigate to="/admin" replace />
  }

  return children
}
