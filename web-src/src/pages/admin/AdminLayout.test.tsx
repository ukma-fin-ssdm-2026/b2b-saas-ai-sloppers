import { cleanup, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it } from 'vitest'
import { AuthProvider } from '../../auth/AuthContext'
import { clearSession, createSession, writeSession } from '../../auth/session'
import AdminLayout from './AdminLayout'

afterEach(() => {
  cleanup()
  clearSession()
})

function renderLayout(initialPath = '/admin') {
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={[initialPath]}>
        <Routes>
          <Route path="/admin" element={<AdminLayout />}>
            <Route index element={<p>child</p>} />
          </Route>
        </Routes>
      </MemoryRouter>
    </AuthProvider>,
  )
}

describe('AdminLayout', () => {
  it('показує повне меню й банер для Global Admin', () => {
    writeSession(
      createSession('admin@ukma.edu.ua', 'admin', 'jwt', {
        globalAdmin: true,
        headOf: [],
      }),
    )

    renderLayout()

    expect(screen.getByText('Адмін')).toBeInTheDocument()
    expect(
      screen.getByRole('heading', { name: 'Панель керування' }),
    ).toBeInTheDocument()
    expect(screen.getByText(/Створюй організації/i)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Огляд' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Організації' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Усі події' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Модерація' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Сайт →' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Вийти' })).not.toBeInTheDocument()
  })

  it('для голови однієї організації ховає Усі події й Модерацію та показує свій банер', () => {
    writeSession(
      createSession('head@ukma.edu.ua', 'user', 'jwt', {
        globalAdmin: false,
        headOf: ['org-1'],
      }),
    )

    renderLayout()

    expect(screen.getByText('Кабінет голови')).toBeInTheDocument()
    expect(
      screen.getByText(/Керуй подіями й джерелами своєї організації/i),
    ).toBeInTheDocument()
    expect(
      screen.getByRole('link', { name: 'Моя організація' }),
    ).toHaveAttribute('href', '/admin/organizations/org-1')
    expect(screen.getByRole('link', { name: 'Події' })).toHaveAttribute(
      'href',
      '/admin/organizations/org-1/events',
    )
    expect(
      screen.queryByRole('link', { name: 'Усі події' }),
    ).not.toBeInTheDocument()
    expect(
      screen.queryByRole('link', { name: 'Модерація' }),
    ).not.toBeInTheDocument()
  })

  it('для голови кількох організацій показує Організації без Усі події й Модерація', () => {
    writeSession(
      createSession('head@ukma.edu.ua', 'user', 'jwt', {
        globalAdmin: false,
        headOf: ['org-1', 'org-2'],
      }),
    )

    renderLayout()

    expect(screen.getByRole('link', { name: 'Організації' })).toBeInTheDocument()
    expect(
      screen.queryByRole('link', { name: 'Усі події' }),
    ).not.toBeInTheDocument()
    expect(
      screen.queryByRole('link', { name: 'Модерація' }),
    ).not.toBeInTheDocument()
  })
})
