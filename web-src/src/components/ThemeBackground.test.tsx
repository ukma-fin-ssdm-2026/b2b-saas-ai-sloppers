import { cleanup, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { AuthProvider } from '../auth/AuthContext'
import { ThemeProvider } from '../theme/ThemeContext'
import ThemeBackground from './ThemeBackground'

vi.mock('./Grainient', () => ({
  default: () => <div data-testid="grainient-mock" />,
}))

afterEach(() => {
  cleanup()
  sessionStorage.clear()
  localStorage.clear()
})

describe('ThemeBackground', () => {
  it('does not mount deprecated Grainient background', () => {
    render(
      <AuthProvider>
        <ThemeProvider>
          <ThemeBackground />
        </ThemeProvider>
      </AuthProvider>,
    )

    expect(screen.queryByTestId('grainient-mock')).not.toBeInTheDocument()
  })
})
