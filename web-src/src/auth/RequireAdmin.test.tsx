import { cleanup, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it } from 'vitest'
import { AuthProvider } from './AuthContext'
import {
  RequireAdmin,
  RequireGlobalAdmin,
  RequireOrganizationAccess,
} from './RequireAdmin'
import { clearSession, createSession, writeSession } from './session'

function renderRoutes(initialPath: string) {
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={[initialPath]}>
        <Routes>
          <Route path="/" element={<p>home-page</p>} />
          <Route path="/login" element={<p>login-page</p>} />
          <Route
            path="/admin"
            element={
              <RequireAdmin>
                <p>admin-root</p>
              </RequireAdmin>
            }
          />
          <Route
            path="/admin/events"
            element={
              <RequireAdmin>
                <RequireGlobalAdmin>
                  <p>admin-events</p>
                </RequireGlobalAdmin>
              </RequireAdmin>
            }
          />
          <Route
            path="/admin/moderation"
            element={
              <RequireAdmin>
                <RequireGlobalAdmin>
                  <p>admin-moderation</p>
                </RequireGlobalAdmin>
              </RequireAdmin>
            }
          />
          <Route
            path="/admin/organizations/:organizationId"
            element={
              <RequireAdmin>
                <RequireOrganizationAccess>
                  <p>org-detail</p>
                </RequireOrganizationAccess>
              </RequireAdmin>
            }
          />
        </Routes>
      </MemoryRouter>
    </AuthProvider>,
  )
}

afterEach(() => {
  cleanup()
  clearSession()
})

describe('RequireAdmin / RequireGlobalAdmin / RequireOrganizationAccess', () => {
  it('redirects regular user from /admin to /', () => {
    writeSession(
      createSession('student@ukma.edu.ua', 'user', 'jwt', {
        globalAdmin: false,
        headOf: [],
      }),
    )

    renderRoutes('/admin')
    expect(screen.getByText('home-page')).toBeInTheDocument()
  })

  it('redirects head from /admin/events and /admin/moderation to /admin', () => {
    writeSession(
      createSession('head@ukma.edu.ua', 'user', 'jwt', {
        globalAdmin: false,
        headOf: ['org-1'],
      }),
    )

    renderRoutes('/admin/events')
    expect(screen.getByText('admin-root')).toBeInTheDocument()

    cleanup()
    renderRoutes('/admin/moderation')
    expect(screen.getByText('admin-root')).toBeInTheDocument()
  })

  it('allows head into own org and redirects from foreign org', () => {
    writeSession(
      createSession('head@ukma.edu.ua', 'user', 'jwt', {
        globalAdmin: false,
        headOf: ['org-1'],
      }),
    )

    renderRoutes('/admin/organizations/org-1')
    expect(screen.getByText('org-detail')).toBeInTheDocument()

    cleanup()
    renderRoutes('/admin/organizations/org-999')
    expect(screen.getByText('admin-root')).toBeInTheDocument()
  })

  it('allows Global Admin to access all admin routes', () => {
    writeSession(
      createSession('admin@ukma.edu.ua', 'admin', 'jwt', {
        globalAdmin: true,
        headOf: [],
      }),
    )

    renderRoutes('/admin/moderation')
    expect(screen.getByText('admin-moderation')).toBeInTheDocument()

    cleanup()
    renderRoutes('/admin/organizations/any-org')
    expect(screen.getByText('org-detail')).toBeInTheDocument()
  })
})
