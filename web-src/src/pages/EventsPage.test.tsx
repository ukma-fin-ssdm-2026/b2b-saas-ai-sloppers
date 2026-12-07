import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { event, ORG_ID, organization } from '../test/support/testFixtures'
import EventsPage from './EventsPage'

vi.mock('../api/events', async () => {
  const actual = await vi.importActual<typeof import('../api/events')>(
    '../api/events',
  )
  return { ...actual, listEvents: vi.fn() }
})

vi.mock('../api/organizations', async () => {
  const actual = await vi.importActual<typeof import('../api/organizations')>(
    '../api/organizations',
  )
  return {
    ...actual,
    listOrganizations: vi.fn(),
    listOrganizationTags: vi.fn(),
  }
})

const { listEvents } = await import('../api/events')
const { listOrganizations, listOrganizationTags } = await import(
  '../api/organizations'
)

function renderPage(initial = '/events') {
  return render(
    <MemoryRouter initialEntries={[initial]}>
      <EventsPage />
    </MemoryRouter>,
  )
}

afterEach(() => {
  cleanup()
  vi.resetAllMocks()
})

describe('EventsPage', () => {
  it('loads events and filters by organization tag', async () => {
    const user = userEvent.setup()
    vi.mocked(listOrganizations).mockResolvedValue({
      data: [organization()],
      pagination: { offset: 0, limit: 100, total: 1, hasMore: false },
    })
    vi.mocked(listOrganizationTags).mockResolvedValue([
      { name: 'дебати', organizations: 2 },
    ])
    vi.mocked(listEvents).mockResolvedValue({
      data: [event({ title: 'Тренування' })],
      pagination: { offset: 0, limit: 20, total: 1, hasMore: false },
    })

    renderPage()

    expect(await screen.findByText('Тренування')).toBeInTheDocument()
    await waitFor(() =>
      expect(listEvents).toHaveBeenCalledWith(
        expect.objectContaining({ limit: 20, offset: 0 }),
      ),
    )

    await user.selectOptions(
      screen.getByLabelText('Тег організації'),
      'дебати',
    )

    await waitFor(() =>
      expect(listEvents).toHaveBeenCalledWith(
        expect.objectContaining({ tag: 'дебати' }),
      ),
    )
  })

  it('passes organizationId from the URL and clears filters', async () => {
    const user = userEvent.setup()
    vi.mocked(listOrganizations).mockResolvedValue({
      data: [{ ...organization(), tags: [] }],
      pagination: { offset: 0, limit: 100, total: 1, hasMore: false },
    })
    vi.mocked(listOrganizationTags).mockResolvedValue([])
    vi.mocked(listEvents).mockResolvedValue({
      data: [],
      pagination: { offset: 0, limit: 20, total: 0, hasMore: false },
    })

    renderPage(`/events?organizationId=${ORG_ID}&tag=it`)

    await waitFor(() =>
      expect(listEvents).toHaveBeenCalledWith(
        expect.objectContaining({
          organizationId: ORG_ID,
          tag: 'it',
        }),
      ),
    )
    expect(
      await screen.findByText('За обраними фільтрами подій немає.'),
    ).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Скинути' }))
    await waitFor(() =>
      expect(listEvents).toHaveBeenCalledWith(
        expect.objectContaining({
          organizationId: undefined,
          tag: undefined,
        }),
      ),
    )
  })

  it('shows date range validation error', async () => {
    vi.mocked(listOrganizations).mockResolvedValue({
      data: [],
      pagination: { offset: 0, limit: 100, total: 0, hasMore: false },
    })
    vi.mocked(listOrganizationTags).mockResolvedValue([])
    vi.mocked(listEvents).mockResolvedValue({
      data: [],
      pagination: { offset: 0, limit: 20, total: 0, hasMore: false },
    })

    renderPage('/events?from=2026-05-10&to=2026-05-01')

    expect(
      await screen.findByText('Дата «до» має бути не раніше за дату «від».'),
    ).toBeInTheDocument()
    expect(listEvents).not.toHaveBeenCalled()
  })
})
