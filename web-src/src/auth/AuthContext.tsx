import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react'
import { ApiError, loginApi, meApi } from '../api/auth'
import {
  canAccessAdminSession,
  clearSession,
  createSession,
  headOfFromSession,
  isGlobalAdminSession,
  readSession,
  writeSession,
  type AuthSession,
} from './session'

type LoginResult = { ok: true } | { ok: false; error: string }

type AuthContextValue = {
  session: AuthSession | null
  isAuthenticated: boolean
  isGlobalAdmin: boolean
  headOf: string[]
  canAccessAdmin: boolean
  login: (username: string, password: string) => Promise<LoginResult>
  logout: () => void
  setSessionFromOutside: (session: AuthSession | null) => void
}

const AuthContext = createContext<AuthContextValue | null>(null)

function sameStringList(a: string[], b: string[]): boolean {
  return a.length === b.length && a.every((v, i) => v === b.at(i))
}

function messageFromApiError(err: unknown, fallback: string): string {
  if (!(err instanceof ApiError)) return fallback
  try {
    const parsed = JSON.parse(err.body) as {
      error?: { message?: string; code?: string }
    }
    if (parsed.error?.code === 'ACCOUNT_NOT_VERIFIED') {
      return 'Акаунт ще не підтверджено. Перейдіть на /verify.'
    }
    if (parsed.error?.message) return parsed.error.message
  } catch {
    // body is plain text
  }
  if (err.status === 401) return 'Невірна пошта або пароль'
  return err.message || fallback
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [session, setSession] = useState<AuthSession | null>(() => readSession())
  const token = session?.token ?? null

  // Refresh globalAdmin & headOf on page reload / token change
  useEffect(() => {
    if (!token) return
    let cancelled = false

    void meApi(token)
      .then((me) => {
        if (cancelled) return
        setSession((prev) => {
          if (!prev || prev.token !== token) return prev
          const nextGlobalAdmin = Boolean(me.globalAdmin)
          const nextHeadOf = Array.isArray(me.headOf) ? me.headOf : []
          const prevGlobalAdmin = isGlobalAdminSession(prev)
          const prevHeadOf = headOfFromSession(prev)
          if (
            prevGlobalAdmin === nextGlobalAdmin &&
            sameStringList(prevHeadOf, nextHeadOf)
          ) {
            return prev
          }
          const updated = createSession(
            prev.username,
            nextGlobalAdmin ? 'admin' : 'user',
            prev.token,
            { globalAdmin: nextGlobalAdmin, headOf: nextHeadOf },
          )
          writeSession(updated)
          return updated
        })
      })
      .catch(() => {
        // Keep current cached session if /auth/me fails transiently.
      })

    return () => {
      cancelled = true
    }
  }, [token])

  const setSessionFromOutside = useCallback((next: AuthSession | null) => {
    if (next) {
      const normalized = createSession(next.username, next.role, next.token, {
        globalAdmin: isGlobalAdminSession(next),
        headOf: headOfFromSession(next),
      })
      writeSession(normalized)
      setSession(normalized)
    } else {
      clearSession()
      setSession(null)
    }
  }, [])

  const login = useCallback(async (username: string, password: string) => {
    const trimmed = username.trim()

    try {
      const tokens = await loginApi(trimmed, password)
      let globalAdmin = false
      let headOf: string[] = []
      let resolvedUsername = trimmed.toLowerCase()
      try {
        const me = await meApi(tokens.accessToken)
        globalAdmin = Boolean(me.globalAdmin)
        headOf = Array.isArray(me.headOf) ? me.headOf : []
        if (me.email) {
          resolvedUsername = me.email.trim().toLowerCase()
        }
      } catch {
        // Token is still usable even if /me fails transiently.
      }
      const next = createSession(
        resolvedUsername,
        globalAdmin ? 'admin' : 'user',
        tokens.accessToken,
        { globalAdmin, headOf },
      )
      writeSession(next)
      setSession(next)
      return { ok: true as const }
    } catch (apiErr) {
      return {
        ok: false as const,
        error: messageFromApiError(apiErr, 'Не вдалося увійти'),
      }
    }
  }, [])

  const logout = useCallback(() => {
    clearSession()
    setSession(null)
  }, [])

  const isGlobalAdmin = isGlobalAdminSession(session)
  const headOf = useMemo(() => headOfFromSession(session), [session])
  const canAccessAdmin = canAccessAdminSession(session)

  const value = useMemo<AuthContextValue>(
    () => ({
      session,
      isAuthenticated: session !== null,
      isGlobalAdmin,
      headOf,
      canAccessAdmin,
      login,
      logout,
      setSessionFromOutside,
    }),
    [
      session,
      isGlobalAdmin,
      headOf,
      canAccessAdmin,
      login,
      logout,
      setSessionFromOutside,
    ],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext)
  if (!ctx) {
    throw new Error('useAuth must be used within AuthProvider')
  }
  return ctx
}
