import { cleanup, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { event, ORG_ID, organization } from '../test/support/testFixtures'
import OrganizationDetailPage from './OrganizationDetailPage'

vi.mock('../auth/AuthContext', () => ({
  useAuth: () => ({
    session: null,
    isAuthenticated: false,
    login: vi.fn(),
    logout: vi.fn(),
    setSessionFromOutside: vi.fn(),
  }),
}))

vi.mock('../components/OrganizationRatingPanel', () => ({
  default: () => <div data-testid="rating-panel" />,
}))

vi.mock('../api/organizations', async () => {
  const actual = await vi.importActual<typeof import('../api/organizations')>(
    '../api/organizations',
  )
  return { ...actual, getOrganization: vi.fn() }
})

vi.mock('../api/events', async () => {
  const actual = await vi.importActual<typeof import('../api/events')>(
    '../api/events',
  )
  return { ...actual, listEvents: vi.fn() }
})

vi.mock('../api/subscriptions', () => ({
  getOrganizationSubscription: vi.fn(),
  subscribeToOrganization: vi.fn(),
  unsubscribeFromOrganization: vi.fn(),
}))

const { getOrganization } = await import('../api/organizations')
const { listEvents } = await import('../api/events')

function renderPage(id = ORG_ID) {
  return render(
    <MemoryRouter initialEntries={[`/organizations/${id}`]}>
      <Routes>
        <Route
          path="/organizations/:organizationId"
          element={<OrganizationDetailPage />}
        />
      </Routes>
    </MemoryRouter>,
  )
}

afterEach(() => {
  cleanup()
  vi.resetAllMocks()
})

describe('OrganizationDetailPage', () => {
  it('shows organization tags as links into the catalog filter', async () => {
    vi.mocked(getOrganization).mockResolvedValue({
      ...organization(),
      tags: ['дебати', 'it'],
    })
    vi.mocked(listEvents).mockResolvedValue({
      data: [event({ title: 'Відкритий турнір' })],
      pagination: { offset: 0, limit: 20, total: 1, hasMore: false },
    })

    renderPage()

    expect(await screen.findByRole('heading', { name: 'Дебатний клуб НаУКМА' }))
      .toBeInTheDocument()
    const tags = screen.getByLabelText('Теги')
    expect(tags).toHaveTextContent('дебати')
    expect(tags).toHaveTextContent('it')
    expect(screen.getByRole('link', { name: 'дебати' })).toHaveAttribute(
      'href',
      '/organizations?tag=%D0%B4%D0%B5%D0%B1%D0%B0%D1%82%D0%B8',
    )
    expect(await screen.findByText('Відкритий турнір')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Увійти, щоб підписатися/ })).toBeInTheDocument()
  })

  it('shows not-found state for missing organization', async () => {
    const { ApiError } = await import('../api/organizations')
    vi.mocked(getOrganization).mockRejectedValue(new ApiError(404, 'missing'))
    vi.mocked(listEvents).mockResolvedValue({
      data: [],
      pagination: { offset: 0, limit: 20, total: 0, hasMore: false },
    })

    renderPage()

    expect(await screen.findByText('Організацію не знайдено')).toBeInTheDocument()
    await waitFor(() => expect(listEvents).not.toHaveBeenCalled())
  })
})
