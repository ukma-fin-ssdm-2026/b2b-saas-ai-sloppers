import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it } from 'vitest'
import { AuthProvider } from '../auth/AuthContext'
import { writeSession } from '../auth/session'
import { DEFAULT_APPEARANCE, readSavedAppearance } from './appearance'
import { ThemeProvider, useAppearance, useTheme } from './ThemeContext'

function Probe() {
  const { appearance, setAppearance, resetAppearance } = useAppearance()
  return (
    <div>
      <span data-testid="theme">{appearance.theme}</span>
      <span data-testid="layout">{appearance.layout}</span>
      <span data-testid="accent">{appearance.accent}</span>
      <button
        type="button"
        onClick={() =>
          setAppearance({ theme: 'light', layout: 'split', accent: '#10b981' })
        }
      >
        customize
      </button>
      <button type="button" onClick={resetAppearance}>
        reset
      </button>
    </div>
  )
}

function LegacyThemeProbe() {
  const { theme } = useTheme()
  return <span>{theme}</span>
}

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

describe('ThemeContext / AppearanceContext', () => {
  it('persists appearance for logged-in user and resets to default', async () => {
    const user = userEvent.setup()
    writeSession({
      username: 'student@ukma.edu.ua',
      role: 'user',
      token: 'jwt',
      kind: 'api',
    })

    render(
      <AuthProvider>
        <ThemeProvider>
          <Probe />
        </ThemeProvider>
      </AuthProvider>,
    )

    expect(screen.getByTestId('theme')).toHaveTextContent('dark')
    expect(screen.getByTestId('layout')).toHaveTextContent('window')

    await user.click(screen.getByRole('button', { name: 'customize' }))

    await waitFor(() => {
      expect(screen.getByTestId('theme')).toHaveTextContent('light')
      expect(screen.getByTestId('layout')).toHaveTextContent('split')
      expect(document.documentElement.dataset.shellTheme).toBe('light')
      expect(document.documentElement.dataset.shellLayout).toBe('split')
      expect(readSavedAppearance('student@ukma.edu.ua')).toEqual({
        layout: 'split',
        accentStyle: 'stage',
        theme: 'light',
        accent: '#10b981',
      })
    })

    await user.click(screen.getByRole('button', { name: 'reset' }))

    await waitFor(() => {
      expect(screen.getByTestId('theme')).toHaveTextContent(
        DEFAULT_APPEARANCE.theme,
      )
      expect(readSavedAppearance('student@ukma.edu.ua')).toEqual(
        DEFAULT_APPEARANCE,
      )
    })
  })

  it('persists appearance for guests under guest key', async () => {
    const user = userEvent.setup()

    render(
      <AuthProvider>
        <ThemeProvider>
          <Probe />
        </ThemeProvider>
      </AuthProvider>,
    )

    await user.click(screen.getByRole('button', { name: 'customize' }))

    await waitFor(() => {
      expect(readSavedAppearance(null).theme).toBe('light')
    })
  })

  it('throws when useTheme or useAppearance is outside provider', () => {
    expect(() => render(<Probe />)).toThrow(
      'useAppearance must be used within ThemeProvider',
    )
    expect(() => render(<LegacyThemeProbe />)).toThrow(
      'useTheme must be used within ThemeProvider',
    )
  })
})
