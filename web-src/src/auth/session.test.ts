import { describe, expect, it } from 'vitest'
import {
  canAccessAdminSession,
  clearSession,
  createSession,
  headOfFromSession,
  isGlobalAdminSession,
  readSession,
  writeSession,
} from './session'

describe('session', () => {
  it('createSession зберігає username, role, globalAdmin, headOf і JWT', () => {
    const session = createSession('a@ukma.edu.ua', 'admin', 'jwt-token', {
      globalAdmin: true,
      headOf: ['org-1'],
    })
    expect(session).toEqual({
      username: 'a@ukma.edu.ua',
      role: 'admin',
      token: 'jwt-token',
      kind: 'api',
      globalAdmin: true,
      headOf: ['org-1'],
    })
  })

  it('write/read round-trip зберігає headOf і globalAdmin', () => {
    writeSession(
      createSession('head@ukma.edu.ua', 'user', 'jwt-token', {
        globalAdmin: false,
        headOf: ['org-1', 'org-2'],
      }),
    )
    const loaded = readSession()
    expect(loaded?.username).toBe('head@ukma.edu.ua')
    expect(loaded?.role).toBe('user')
    expect(isGlobalAdminSession(loaded)).toBe(false)
    expect(headOfFromSession(loaded)).toEqual(['org-1', 'org-2'])
    expect(canAccessAdminSession(loaded)).toBe(true)
  })

  it('clearSession прибирає сесію', () => {
    writeSession(createSession('a@ukma.edu.ua', 'admin', 'jwt-token'))
    clearSession()
    expect(readSession()).toBeNull()
  })

  it('поламаний JSON у storage дає null', () => {
    sessionStorage.setItem('community-auth-session', '{not-json')
    expect(readSession()).toBeNull()
  })

  it('неповний обʼєкт сесії дає null', () => {
    sessionStorage.setItem(
      'community-auth-session',
      JSON.stringify({ username: 'x' }),
    )
    expect(readSession()).toBeNull()
  })

  it('legacy demo-сесію відкидає', () => {
    sessionStorage.setItem(
      'community-auth-session',
      JSON.stringify({
        username: 'bot',
        role: 'admin',
        token: 'demo-admin-token',
        kind: 'demo',
      }),
    )
    expect(readSession()).toBeNull()
  })
})
