import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../api/client'
import ComplaintMenu from './ComplaintMenu'

vi.mock('../api/moderation', async () => {
  const actual = await vi.importActual<typeof import('../api/moderation')>(
    '../api/moderation',
  )
  return { ...actual, createComplaint: vi.fn() }
})

const { createComplaint } = await import('../api/moderation')

afterEach(() => {
  cleanup()
  vi.resetAllMocks()
})

describe('ComplaintMenu', () => {
  it('відкриває меню ⋯ → Поскаржитися, надсилає скаргу й показує подяку', async () => {
    const u = userEvent.setup()
    vi.mocked(createComplaint).mockResolvedValue({
      id: 'c-1',
      reporterId: 'u-1',
      authorId: 'u-2',
      authorName: 'Автор',
      targetType: 'ADVERT',
      targetId: 'adv-1',
      category: 'ABUSE',
      comment: 'Образливий текст',
      status: 'OPEN',
      resolvedBy: null,
      resolution: null,
      createdAt: '2026-03-01T10:00:00Z',
      resolvedAt: null,
    })

    render(<ComplaintMenu targetType="ADVERT" targetId="adv-1" />)

    await u.click(screen.getByRole('button', { name: 'Додаткові дії' }))
    await u.click(screen.getByRole('menuitem', { name: 'Поскаржитися' }))

    expect(
      screen.getByRole('dialog', { name: 'Поскаржитися на оголошення' }),
    ).toBeInTheDocument()

    await u.selectOptions(screen.getByLabelText('Категорія'), 'ABUSE')
    await u.type(
      screen.getByLabelText(/Коментар/),
      'Образливий текст',
    )
    await u.click(screen.getByRole('button', { name: 'Надіслати скаргу' }))

    await waitFor(() => {
      expect(createComplaint).toHaveBeenCalledWith({
        targetType: 'ADVERT',
        targetId: 'adv-1',
        category: 'ABUSE',
        comment: 'Образливий текст',
      })
    })
    expect(
      await screen.findByText('Дякуємо, модератор перегляне'),
    ).toBeInTheDocument()
  })

  it('показує зрозуміле повідомлення при 409 ALREADY_COMPLAINED', async () => {
    const u = userEvent.setup()
    const body = JSON.stringify({
      error: { code: 'ALREADY_COMPLAINED', message: 'already' },
    })
    vi.mocked(createComplaint).mockRejectedValue(new ApiError(409, body, body))

    render(<ComplaintMenu targetType="REPLY" targetId="rep-1" />)

    await u.click(screen.getByRole('button', { name: 'Додаткові дії' }))
    await u.click(screen.getByRole('menuitem', { name: 'Поскаржитися' }))
    await u.click(screen.getByRole('button', { name: 'Надіслати скаргу' }))

    expect(
      await screen.findByText(/Ви вже надсилали скаргу/),
    ).toBeInTheDocument()
  })
})
