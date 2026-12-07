import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it } from 'vitest'
import { AuthProvider } from '../auth/AuthContext'
import { ThemeProvider } from '../theme/ThemeContext'
import { writeSession } from '../auth/session'
import ThemeSwitcher from './ThemeSwitcher'

afterEach(() => {
  cleanup()
  sessionStorage.clear()
  localStorage.clear()
  document.documentElement.removeAttribute('data-theme')
  document.documentElement.removeAttribute('data-shell-theme')
  document.documentElement.removeAttribute('data-shell-layout')
  document.documentElement.removeAttribute('data-shell-accent-style')
  document.documentElement.removeAttribute('data-shell-tone')
  document.documentElement.style.cssText = ''
})

function renderSwitcher() {
  writeSession({
    username: 'a@ukma.edu.ua',
    role: 'user',
    token: 'jwt',
    kind: 'api',
  })
  return render(
    <AuthProvider>
      <ThemeProvider>
        <ThemeSwitcher />
      </ThemeProvider>
    </AuthProvider>,
  )
}

describe('ThemeSwitcher', () => {
  it('toggles between dark and light themes', async () => {
    const user = userEvent.setup()
    renderSwitcher()

    expect(
      screen.getByRole('group', { name: 'Швидкий перемикач теми' }),
    ).toBeInTheDocument()

    const light = screen.getByRole('button', { name: 'Світла тема' })
    const dark = screen.getByRole('button', { name: 'Темна тема' })

    expect(dark).toHaveAttribute('aria-pressed', 'true')
    await user.click(light)
    expect(light).toHaveAttribute('aria-pressed', 'true')
    expect(document.documentElement.dataset.shellTheme).toBe('light')
    expect(document.documentElement.dataset.theme).toBe('white')
  })
})
