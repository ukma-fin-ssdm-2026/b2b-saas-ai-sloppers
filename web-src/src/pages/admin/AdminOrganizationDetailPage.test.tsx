import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { Organization } from '../../types/organization'
import AdminOrganizationDetailPage from './AdminOrganizationDetailPage'

const authState = {
  session: {
    username: 'admin@ukma.edu.ua',
    role: 'admin' as const,
    token: 'tok',
    kind: 'api' as const,
    globalAdmin: true,
    headOf: [] as string[],
  },
  isAuthenticated: true,
  isGlobalAdmin: true,
  headOf: [] as string[],
  canAccessAdmin: true,
  login: vi.fn(),
  logout: vi.fn(),
  setSessionFromOutside: vi.fn(),
}

vi.mock('../../auth/AuthContext', () => ({
  useAuth: () => authState,
}))

vi.mock('../../components/OrganizationHeadsPanel', () => ({
  default: () => <div data-testid="heads-panel" />,
}))

vi.mock('../../components/OrganizationSourcesPanel', () => ({
  default: () => <div data-testid="sources-panel" />,
}))

vi.mock('../../api/organizations', async () => {
  const actual = await vi.importActual<typeof import('../../api/organizations')>(
    '../../api/organizations',
  )
  return {
    ...actual,
    getOrganization: vi.fn(),
    listOrganizationTags: vi.fn(),
    updateOrganization: vi.fn(),
    archiveOrganization: vi.fn(),
    unarchiveOrganization: vi.fn(),
    deleteOrganization: vi.fn(),
    uploadOrganizationLogo: vi.fn(),
    deleteOrganizationLogo: vi.fn(),
  }
})

const api = await import('../../api/organizations')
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

function org(overrides: Partial<Organization> = {}): Organization {
  return {
    id: 'org-1',
    name: 'FIDo',
    slug: 'fido',
    autoPublish: false,
    description: 'IT club',
    tags: ['it'],
    createdAt: '2026-01-01T00:00:00Z',
    updatedAt: '2026-01-01T00:00:00Z',
    ...overrides,
  }
}

function renderPage(id = 'org-1') {
  return render(
    <MemoryRouter initialEntries={[`/admin/organizations/${id}`]}>
      <Routes>
        <Route
          path="/admin/organizations/:organizationId"
          element={<AdminOrganizationDetailPage />}
        />
      </Routes>
    </MemoryRouter>,
  )
}

afterEach(() => {
  cleanup()
  vi.resetAllMocks()
  vi.unstubAllGlobals()
  authState.isGlobalAdmin = true
  authState.headOf = []
})

describe('AdminOrganizationDetailPage', () => {
  it('loads org, saves tags, and archives', async () => {
    const user = userEvent.setup()
    const loaded = org()
    vi.mocked(api.getOrganization).mockResolvedValue(loaded)
    vi.mocked(api.listOrganizationTags).mockResolvedValue([
      { name: 'it', organizations: 1 },
      { name: 'club', organizations: 2 },
    ])
    vi.mocked(api.updateOrganization).mockResolvedValue(
      org({ tags: ['it', 'club'] }),
    )
    vi.mocked(api.archiveOrganization).mockResolvedValue(
      org({ archivedAt: '2026-03-01T00:00:00Z' }),
    )
    vi.stubGlobal('confirm', vi.fn(() => true))

    renderPage()

    expect(await screen.findByDisplayValue('FIDo')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Прибрати тег it' })).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'club' }))
    await user.click(screen.getByRole('button', { name: 'Зберегти' }))

    await waitFor(() =>
      expect(api.updateOrganization).toHaveBeenCalledWith(
        'org-1',
        expect.objectContaining({ tags: ['it', 'club'] }),
      ),
    )
    expect(await screen.findByText('Збережено')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'В архів' }))
    await waitFor(() => expect(api.archiveOrganization).toHaveBeenCalledWith('org-1'))
    expect(await screen.findByText('Організацію архівовано')).toBeInTheDocument()
  })

  it('unarchives and deletes with confirmation', async () => {
    const user = userEvent.setup()
    vi.mocked(api.getOrganization).mockResolvedValue(
      org({ archivedAt: '2026-02-01T00:00:00Z' }),
    )
    vi.mocked(api.listOrganizationTags).mockResolvedValue([])
    vi.mocked(api.unarchiveOrganization).mockResolvedValue(org({ archivedAt: null }))
    vi.mocked(api.deleteOrganization).mockResolvedValue(undefined)
    vi.stubGlobal('confirm', vi.fn(() => true))

    renderPage()

    expect(await screen.findByText(/В архіві з/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'З архіву' }))
    await waitFor(() =>
      expect(api.unarchiveOrganization).toHaveBeenCalledWith('org-1'),
    )

    await user.click(screen.getByRole('button', { name: 'Видалити' }))
    await waitFor(() => {
      expect(api.deleteOrganization).toHaveBeenCalledWith('org-1')
      expect(navigate).toHaveBeenCalledWith('/admin/organizations')
    })
  })

  it('shows not found when load fails', async () => {
    vi.mocked(api.getOrganization).mockRejectedValue(new Error('missing'))
    vi.mocked(api.listOrganizationTags).mockResolvedValue([])

    renderPage()

    expect(await screen.findByText('Не вдалося завантажити')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: '← Назад' })).toBeInTheDocument()
  })

  it('hides delete and archive buttons for organization head and shows sources panel', async () => {
    authState.isGlobalAdmin = false
    authState.headOf = ['org-1']
    vi.mocked(api.getOrganization).mockResolvedValue(org())
    vi.mocked(api.listOrganizationTags).mockResolvedValue([])

    renderPage('org-1')

    expect(await screen.findByDisplayValue('FIDo')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Зберегти' })).toBeInTheDocument()
    expect(screen.getByTestId('sources-panel')).toBeInTheDocument()
    expect(
      screen.queryByRole('button', { name: 'Видалити' }),
    ).not.toBeInTheDocument()
    expect(
      screen.queryByRole('button', { name: 'В архів' }),
    ).not.toBeInTheDocument()
  })
})
