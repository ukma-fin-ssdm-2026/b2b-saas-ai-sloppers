import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../api/client'
import type { ScraperSource } from '../types/source'
import OrganizationSourcesPanel from './OrganizationSourcesPanel'

vi.mock('../api/sources', () => ({
  listSources: vi.fn(),
  addSource: vi.fn(),
  updateSource: vi.fn(),
  deleteSource: vi.fn(),
}))

const api = await import('../api/sources')

function source(overrides: Partial<ScraperSource> = {}): ScraperSource {
  return {
    id: 'src-1',
    organizationId: 'org-1',
    type: 'INSTAGRAM',
    handle: 'ukma.debate',
    url: 'https://www.instagram.com/ukma.debate/',
    enabled: true,
    lastRunAt: null,
    lastRunStatus: null,
    lastError: null,
    createdAt: '2026-03-01T10:00:00Z',
    updatedAt: '2026-03-01T10:00:00Z',
    ...overrides,
  }
}

afterEach(() => {
  cleanup()
  vi.resetAllMocks()
  vi.unstubAllGlobals()
})

describe('OrganizationSourcesPanel', () => {
  it('показує джерела, статус останнього збору й помилку FAILED', async () => {
    vi.mocked(api.listSources).mockResolvedValue([
      source({
        id: 'src-1',
        handle: 'ukma.debate',
        lastRunAt: '2026-03-02T12:00:00Z',
        lastRunStatus: 'SUCCESS',
      }),
      source({
        id: 'src-2',
        handle: 'private.club',
        enabled: false,
        lastRunAt: '2026-03-02T14:00:00Z',
        lastRunStatus: 'FAILED',
        lastError: 'Акаунт приватний',
      }),
    ])

    render(<OrganizationSourcesPanel organizationId="org-1" />)

    expect(await screen.findByText('@ukma.debate')).toBeInTheDocument()
    expect(screen.getByText('Активне')).toBeInTheDocument()
    expect(screen.getByText(/успішно/)).toBeInTheDocument()

    expect(screen.getByText('@private.club')).toBeInTheDocument()
    expect(screen.getByText('Вимкнене')).toBeInTheDocument()
    expect(screen.getByText('Акаунт приватний')).toBeInTheDocument()
  })

  it('підключає джерело, перемикає стан і видаляє його', async () => {
    const u = userEvent.setup()
    const created = source({ id: 'src-new', handle: 'fido_naukma' })
    vi.mocked(api.listSources).mockResolvedValue([])
    vi.mocked(api.addSource).mockResolvedValue(created)
    vi.mocked(api.updateSource).mockResolvedValue({
      ...created,
      enabled: false,
    })
    vi.mocked(api.deleteSource).mockResolvedValue(undefined)
    vi.stubGlobal('confirm', vi.fn(() => true))

    render(<OrganizationSourcesPanel organizationId="org-1" />)
    await screen.findByText(/Джерел ще немає/)

    await u.type(
      screen.getByLabelText('Підключити Instagram-акаунт'),
      '@fido_naukma',
    )
    await u.click(screen.getByRole('button', { name: 'Підключити' }))

    await waitFor(() => {
      expect(api.addSource).toHaveBeenCalledWith('org-1', {
        account: '@fido_naukma',
      })
    })
    expect(await screen.findByText('@fido_naukma')).toBeInTheDocument()

    await u.click(screen.getByRole('button', { name: 'Вимкнути' }))
    await waitFor(() => {
      expect(api.updateSource).toHaveBeenCalledWith('org-1', 'src-new', {
        enabled: false,
      })
    })
    expect(await screen.findByText('Вимкнене')).toBeInTheDocument()

    await u.click(screen.getByRole('button', { name: 'Видалити' }))
    await waitFor(() => {
      expect(api.deleteSource).toHaveBeenCalledWith('org-1', 'src-new')
    })
    expect(screen.queryByText('@fido_naukma')).not.toBeInTheDocument()
  })

  it('показує помилку дубліката і ховає форму для архівної організації', async () => {
    const u = userEvent.setup()
    const body = JSON.stringify({
      error: { message: 'Цей Instagram-акаунт уже підключено як джерело' },
    })
    vi.mocked(api.listSources).mockResolvedValue([])
    vi.mocked(api.addSource).mockRejectedValue(new ApiError(409, body, body))

    const { rerender } = render(
      <OrganizationSourcesPanel organizationId="org-1" />,
    )
    await screen.findByText(/Джерел ще немає/)

    await u.type(
      screen.getByLabelText('Підключити Instagram-акаунт'),
      '@ukma.debate',
    )
    await u.click(screen.getByRole('button', { name: 'Підключити' }))

    expect(
      await screen.findByText(/уже підключено як джерело/),
    ).toBeInTheDocument()

    rerender(<OrganizationSourcesPanel organizationId="org-1" isArchived />)
    expect(
      screen.queryByRole('button', { name: 'Підключити' }),
    ).not.toBeInTheDocument()
  })
})
