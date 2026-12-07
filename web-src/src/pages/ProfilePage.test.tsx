import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import ProfilePage from './ProfilePage'
import { ApiError } from '../api/client'
import type { UserResponse } from '../api/auth'
import { AuthProvider } from '../auth/AuthContext'
import { clearSession, createSession, writeSession } from '../auth/session'
import AppShell from '../components/AppShell'
import { DEFAULT_APPEARANCE, readSavedAppearance } from '../theme/appearance'
import { ThemeProvider } from '../theme/ThemeContext'

vi.mock('../components/StringLights', () => ({
  default: () => <div data-testid="string-lights-mock" />,
}))

vi.mock('../api/auth', async (importActual) => {
  const actual = await importActual<typeof import('../api/auth')>()
  return { ...actual, meApi: vi.fn(), updateProfileApi: vi.fn() }
})

const { meApi, updateProfileApi } = await import('../api/auth')
const meMock = vi.mocked(meApi)
const updateMock = vi.mocked(updateProfileApi)

function user(overrides: Partial<UserResponse> = {}): UserResponse {
  return {
    id: '9b1c7a40-0000-4000-8000-000000000001',
    email: 'student@ukma.edu.ua',
    firstName: null,
    lastName: null,
    status: 'ACTIVE',
    globalAdmin: false,
    headOf: [],
    ...overrides,
  }
}

function renderProfile() {
  return render(
    <AuthProvider>
      <ThemeProvider>
        <ProfilePage />
      </ThemeProvider>
    </AuthProvider>,
  )
}

beforeEach(() => {
  writeSession(createSession('student@ukma.edu.ua', 'student', 'jwt'))
  meMock.mockResolvedValue(user())
})

afterEach(() => {
  cleanup()
  clearSession()
  localStorage.clear()
  document.documentElement.removeAttribute('data-theme')
  document.documentElement.removeAttribute('data-shell-theme')
  document.documentElement.removeAttribute('data-shell-layout')
  document.documentElement.removeAttribute('data-shell-accent-style')
  document.documentElement.removeAttribute('data-shell-tone')
  document.documentElement.style.cssText = ''
  vi.clearAllMocks()
})

describe('ProfilePage', () => {
  it('підставляє пошту з профілю і не дає її змінити', async () => {
    renderProfile()

    const email = (await screen.findByLabelText('Email')) as HTMLInputElement
    expect(email.value).toBe('student@ukma.edu.ua')
    expect(email).toBeDisabled()
  })

  it('порожні імена дають порожні поля, а не undefined у значенні', async () => {
    renderProfile()

    const first = (await screen.findByLabelText("Ім'я")) as HTMLInputElement
    expect(first.value).toBe('')
  })

  it('наявні імена підставляються у форму', async () => {
    meMock.mockResolvedValue(user({ firstName: 'Теодора', lastName: 'Гречко' }))
    renderProfile()

    expect(
      ((await screen.findByLabelText("Ім'я")) as HTMLInputElement).value,
    ).toBe('Теодора')
    expect((screen.getByLabelText('Прізвище') as HTMLInputElement).value).toBe(
      'Гречко',
    )
  })

  it('зберігає обрізані імена й показує підтвердження', async () => {
    updateMock.mockResolvedValue(
      user({ firstName: 'Максим', lastName: 'Костинюк' }),
    )
    const u = userEvent.setup()
    renderProfile()
    await screen.findByLabelText("Ім'я")

    await u.type(screen.getByLabelText("Ім'я"), '  Максим  ')
    await u.type(screen.getByLabelText('Прізвище'), '  Костинюк  ')
    await u.click(screen.getByRole('button', { name: 'Зберегти' }))

    expect(updateMock).toHaveBeenCalledWith('Максим', 'Костинюк')
    expect(await screen.findByText('Профіль збережено')).toBeInTheDocument()
  })

  it('помилка валідації з бекенду показується як є', async () => {
    const body =
      '{"error":{"message":"Запит містить невалідні поля","details":[{"field":"firstName","message":"Лише літери"}]}}'
    updateMock.mockRejectedValue(new ApiError(400, body, body))
    const u = userEvent.setup()
    renderProfile()
    await screen.findByLabelText("Ім'я")

    await u.type(screen.getByLabelText("Ім'я"), 'Max123')
    await u.type(screen.getByLabelText('Прізвище'), 'K')
    await u.click(screen.getByRole('button', { name: 'Зберегти' }))

    expect(
      await screen.findByText(/firstName: Лише літери/),
    ).toBeInTheDocument()
  })

  it('помилка завантаження не ховає форму', async () => {
    meMock.mockRejectedValue(new ApiError(401, 'no', 'no'))
    renderProfile()

    expect(
      await screen.findByRole('button', { name: 'Зберегти' }),
    ).toBeInTheDocument()
  })

  it('дозволяє змінювати вигляд інтерфейсу, застосовує data-* і скидає за замовчуванням', async () => {
    const u = userEvent.setup()
    renderProfile()
    await screen.findByRole('heading', { name: 'Вигляд інтерфейсу' })

    await u.click(screen.getByRole('button', { name: /Світла/ }))
    await u.click(screen.getByRole('button', { name: /Асиметрія/ }))
    await u.click(screen.getByRole('button', { name: /Рамка/ }))
    await u.click(screen.getByRole('button', { name: /Смарагдовий/ }))

    await waitFor(() => {
      expect(document.documentElement.dataset.shellTheme).toBe('light')
      expect(document.documentElement.dataset.shellLayout).toBe('split')
      expect(document.documentElement.dataset.shellAccentStyle).toBe('frame')
      expect(
        document.documentElement.style.getPropertyValue('--shell-accent'),
      ).toBe('#10b981')
      expect(readSavedAppearance('student@ukma.edu.ua')).toEqual({
        theme: 'light',
        layout: 'split',
        accentStyle: 'frame',
        accent: '#10b981',
      })
    })

    await u.click(
      screen.getByRole('button', { name: 'Скинути за замовчуванням' }),
    )

    await waitFor(() => {
      expect(document.documentElement.dataset.shellTheme).toBe(
        DEFAULT_APPEARANCE.theme,
      )
      expect(document.documentElement.dataset.shellLayout).toBe(
        DEFAULT_APPEARANCE.layout,
      )
      expect(document.documentElement.dataset.shellAccentStyle).toBe(
        DEFAULT_APPEARANCE.accentStyle,
      )
      expect(readSavedAppearance('student@ukma.edu.ua')).toEqual(
        DEFAULT_APPEARANCE,
      )
    })
  })

  it('відкриває секретну анімацію #fordora і закриває її по кліку', async () => {
    const u = userEvent.setup()
    renderProfile()
    await screen.findByRole('heading', { name: 'Вигляд інтерфейсу' })

    const hexInput = screen.getByLabelText(
      'HEX-код акцентного кольору',
    ) as HTMLInputElement
    await u.clear(hexInput)
    await u.type(hexInput, '#fordora')

    const dialog = await screen.findByRole('dialog', {
      name: 'Секретна анімація #fordora',
    })
    expect(dialog).toBeInTheDocument()
    expect(hexInput.value).toBe(DEFAULT_APPEARANCE.accent)

    await u.click(dialog)
    expect(
      screen.queryByRole('dialog', { name: 'Секретна анімація #fordora' }),
    ).not.toBeInTheDocument()
  })

  it('вмикає гірлянду #christmas у верхній частині екрана без збереження в localStorage', async () => {
    const u = userEvent.setup()
    render(
      <AuthProvider>
        <ThemeProvider>
          <AppShell>
            <ProfilePage />
          </AppShell>
        </ThemeProvider>
      </AuthProvider>,
    )
    await screen.findByRole('heading', { name: 'Вигляд інтерфейсу' })
    expect(screen.queryByTestId('christmas-lights')).not.toBeInTheDocument()

    const hexInput = screen.getByLabelText(
      'HEX-код акцентного кольору',
    ) as HTMLInputElement
    await u.clear(hexInput)
    await u.type(hexInput, '#christmas')

    expect(await screen.findByTestId('christmas-lights')).toBeInTheDocument()
    expect(await screen.findByTestId('string-lights-mock')).toBeInTheDocument()
    expect(hexInput.value).toBe(DEFAULT_APPEARANCE.accent)
    expect(localStorage.getItem('community-appearance:student@ukma.edu.ua')).toBeNull()
  })
})
