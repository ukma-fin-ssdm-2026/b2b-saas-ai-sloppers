import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { Organization } from '../../types/organization'
import AdminOrganizationsPage from './AdminOrganizationsPage'

const navigate = vi.fn()

vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual<typeof import('react-router-dom')>(
    'react-router-dom',
  )
  return {
    ...actual,
    useNavigate: () => navigate,
  }
})

vi.mock('../../auth/AuthContext', () => ({
  useAuth: () => ({
    session: {
      username: 'admin@ukma.edu.ua',
      role: 'admin',
      token: 'tok',
      kind: 'api',
    },
    isAuthenticated: true,
    login: vi.fn(),
    logout: vi.fn(),
    setSessionFromOutside: vi.fn(),
  }),
}))

vi.mock('../../api/organizations', async () => {
  const actual = await vi.importActual<typeof import('../../api/organizations')>(
    '../../api/organizations',
  )
  return {
    ...actual,
    listOrganizations: vi.fn(),
    listOrganizationTags: vi.fn(),
    createOrganization: vi.fn(),
    uploadOrganizationLogo: vi.fn(),
  }
})

const api = await import('../../api/organizations')

function org(overrides: Partial<Organization> = {}): Organization {
  return {
    id: 'org-1',
    name: 'FIDo',
    slug: 'fido',
    autoPublish: false,
    tags: ['it'],
    createdAt: '2026-01-01T00:00:00Z',
    updatedAt: '2026-01-01T00:00:00Z',
    ...overrides,
  }
}

function renderPage() {
  return render(
    <MemoryRouter>
      <AdminOrganizationsPage />
    </MemoryRouter>,
  )
}

afterEach(() => {
  cleanup()
  vi.resetAllMocks()
})

describe('AdminOrganizationsPage', () => {
  it('lists organizations with tags and archive toggle for admin', async () => {
    const user = userEvent.setup()
    vi.mocked(api.listOrganizations).mockResolvedValue({
      data: [org()],
      pagination: { offset: 0, limit: 100, total: 1, hasMore: false },
    })
    vi.mocked(api.listOrganizationTags).mockResolvedValue([
      { name: 'it', organizations: 1 },
    ])

    renderPage()

    expect(await screen.findByText('FIDo')).toBeInTheDocument()
    expect(screen.getByText(/fido · без лого · it/)).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Показати архів' }))
    await waitFor(() =>
      expect(api.listOrganizations).toHaveBeenCalledWith({
        limit: 100,
        offset: 0,
        archived: true,
      }),
    )
  })

  it('creates an organization with tags and navigates to detail', async () => {
    const user = userEvent.setup()
    vi.mocked(api.listOrganizations).mockResolvedValue({
      data: [],
      pagination: { offset: 0, limit: 100, total: 0, hasMore: false },
    })
    vi.mocked(api.listOrganizationTags).mockResolvedValue([])
    vi.mocked(api.createOrganization).mockResolvedValue(org({ id: 'created-1' }))

    renderPage()
    await screen.findByText(/Порожньо/)

    await user.type(screen.getByLabelText('Назва'), 'FIDo Club')
    await user.clear(screen.getByLabelText('Slug'))
    await user.type(screen.getByLabelText('Slug'), 'fido-club')
    await user.clear(screen.getByLabelText('Email першого голови'))
    await user.type(
      screen.getByLabelText('Email першого голови'),
      'head@ukma.edu.ua',
    )
    await user.type(screen.getByPlaceholderText('наприклад: дебати'), 'it{Enter}')
    await user.click(screen.getByRole('button', { name: 'Створити організацію' }))

    await waitFor(() => {
      expect(api.createOrganization).toHaveBeenCalledWith(
        expect.objectContaining({
          name: 'FIDo Club',
          slug: 'fido-club',
          headEmail: 'head@ukma.edu.ua',
          tags: ['it'],
        }),
      )
      expect(navigate).toHaveBeenCalledWith('/admin/organizations/created-1')
    })
  })

  it('shows an error when create fails', async () => {
    const user = userEvent.setup()
    vi.mocked(api.listOrganizations).mockResolvedValue({
      data: [],
      pagination: { offset: 0, limit: 100, total: 0, hasMore: false },
    })
    vi.mocked(api.listOrganizationTags).mockResolvedValue([])
    vi.mocked(api.createOrganization).mockRejectedValue(new Error('boom'))

    renderPage()
    await screen.findByText(/Порожньо/)

    await user.type(screen.getByLabelText('Назва'), 'FIDo')
    await user.type(screen.getByLabelText('Slug'), 'fido')
    await user.clear(screen.getByLabelText('Email першого голови'))
    await user.type(
      screen.getByLabelText('Email першого голови'),
      'head@ukma.edu.ua',
    )
    await user.click(screen.getByRole('button', { name: 'Створити організацію' }))

    expect(await screen.findByText('Створення не вдалося')).toBeInTheDocument()
  })
})
