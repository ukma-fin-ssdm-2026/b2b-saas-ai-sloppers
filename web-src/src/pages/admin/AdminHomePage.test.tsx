import { cleanup, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { AuthProvider } from '../../auth/AuthContext'
import { clearSession, createSession, writeSession } from '../../auth/session'
import AdminHomePage from './AdminHomePage'

vi.mock('../../api/organizations', async () => {
  const actual = await vi.importActual<typeof import('../../api/organizations')>(
    '../../api/organizations',
  )
  return { ...actual, listOrganizations: vi.fn() }
})

vi.mock('../../api/events', async () => {
  const actual = await vi.importActual<typeof import('../../api/events')>(
    '../../api/events',
  )
  return { ...actual, listEvents: vi.fn() }
})

const { listOrganizations } = await import('../../api/organizations')
const { listEvents } = await import('../../api/events')

afterEach(() => {
  cleanup()
  clearSession()
  vi.resetAllMocks()
})

describe('AdminHomePage', () => {
  it('показує лічильники і дії для Global Admin', async () => {
    writeSession(
      createSession('admin@ukma.edu.ua', 'admin', 'jwt', {
        globalAdmin: true,
        headOf: [],
      }),
    )
    vi.mocked(listOrganizations).mockResolvedValue({
      data: [],
      pagination: { offset: 0, limit: 1, total: 2, hasMore: true },
    })
    vi.mocked(listEvents).mockResolvedValue({
      data: [],
      pagination: { offset: 0, limit: 1, total: 5, hasMore: true },
    })

    render(
      <AuthProvider>
        <MemoryRouter>
          <AdminHomePage />
        </MemoryRouter>
      </AuthProvider>,
    )

    expect(screen.getByRole('heading', { name: 'Організації' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Усі події' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Публічний сайт' })).toBeInTheDocument()

    await waitFor(() => {
      expect(screen.getByText('2')).toBeInTheDocument()
      expect(screen.getByText('5')).toBeInTheDocument()
    })
  })

  it('одразу перенаправляє голову однієї організації на її сторінку', () => {
    writeSession(
      createSession('head@ukma.edu.ua', 'user', 'jwt', {
        globalAdmin: false,
        headOf: ['org-42'],
      }),
    )

    render(
      <AuthProvider>
        <MemoryRouter initialEntries={['/admin']}>
          <Routes>
            <Route path="/admin" element={<AdminHomePage />} />
            <Route
              path="/admin/organizations/org-42"
              element={<p>single-org-page</p>}
            />
          </Routes>
        </MemoryRouter>
      </AuthProvider>,
    )

    expect(screen.getByText('single-org-page')).toBeInTheDocument()
  })

  it('перенаправляє голову кількох організацій на список його організацій', () => {
    writeSession(
      createSession('head@ukma.edu.ua', 'user', 'jwt', {
        globalAdmin: false,
        headOf: ['org-1', 'org-2'],
      }),
    )

    render(
      <AuthProvider>
        <MemoryRouter initialEntries={['/admin']}>
          <Routes>
            <Route path="/admin" element={<AdminHomePage />} />
            <Route
              path="/admin/organizations"
              element={<p>my-orgs-list</p>}
            />
          </Routes>
        </MemoryRouter>
      </AuthProvider>,
    )

    expect(screen.getByText('my-orgs-list')).toBeInTheDocument()
  })
})
