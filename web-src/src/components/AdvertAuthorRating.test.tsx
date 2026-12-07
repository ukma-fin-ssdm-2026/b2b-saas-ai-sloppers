import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { Advert } from '../types/advert'
import AdvertAuthorRating from './AdvertAuthorRating'

vi.mock('../api/ratings', () => ({
  rateAdvertAuthor: vi.fn(),
}))

const { rateAdvertAuthor } = await import('../api/ratings')

function advert(overrides: Partial<Advert> = {}): Advert {
  return {
    id: 'adv-1',
    type: 'TEAM',
    title: 'Hack',
    description: 'desc',
    slots: 1,
    deadline: '2026-12-01T12:00:00+02:00',
    status: 'CLOSED',
    contact: '@x',
    own: false,
    authorName: 'Автор',
    myReplyStatus: 'CONFIRMED',
    myReplyId: 'r1',
    createdAt: '2026-11-01T12:00:00+02:00',
    authorRating: { average: 4, count: 2 },
    myRating: null,
    ...overrides,
  }
}

afterEach(() => {
  cleanup()
  vi.resetAllMocks()
})

describe('AdvertAuthorRating', () => {
  it('lets confirmed participant rate a closed advert once', async () => {
    const user = userEvent.setup()
    const onRated = vi.fn()
    vi.mocked(rateAdvertAuthor).mockResolvedValue({
      advertId: 'adv-1',
      authorId: 'u1',
      score: 5,
      authorRating: { average: 4.5, count: 3 },
      createdAt: '2026-12-01T00:00:00Z',
    })

    render(<AdvertAuthorRating advert={advert()} onRated={onRated} />)

    expect(screen.getByText(/Автор:/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: '5' }))
    await waitFor(() => {
      expect(rateAdvertAuthor).toHaveBeenCalledWith('adv-1', 5)
      expect(onRated).toHaveBeenCalledWith(
        expect.objectContaining({ myRating: 5 }),
      )
    })
  })

  it('hides rate controls when already rated or not eligible', () => {
    render(
      <AdvertAuthorRating
        advert={advert({ myRating: 4 })}
        onRated={vi.fn()}
      />,
    )
    expect(screen.queryByRole('button', { name: '5' })).not.toBeInTheDocument()
  })
})
