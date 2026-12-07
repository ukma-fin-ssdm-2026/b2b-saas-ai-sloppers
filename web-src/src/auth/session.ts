export type AuthRole = 'admin' | 'user'

export type AuthKind = 'api'

export interface AuthSession {
  username: string
  role: AuthRole
  token: string
  kind: AuthKind
  globalAdmin?: boolean
  headOf?: string[]
}

const SESSION_KEY = 'community-auth-session'
const LEGACY_DEMO_TOKEN = 'demo-admin-token'

function normalizeHeadOf(raw: unknown): string[] {
  if (!Array.isArray(raw)) return []
  return raw.filter((item): item is string => typeof item === 'string' && item.length > 0)
}

function normalizeSession(raw: unknown): AuthSession | null {
  if (!raw || typeof raw !== 'object') return null
  const parsed = raw as {
    username?: string
    role?: AuthRole
    token?: string
    kind?: string
    globalAdmin?: unknown
    headOf?: unknown
  }
  if (!parsed.username || !parsed.token || !parsed.role) return null
  // Drop old demo sessions — only real JWT is accepted.
  if (parsed.kind === 'demo' || parsed.token === LEGACY_DEMO_TOKEN) return null
  const globalAdmin =
    typeof parsed.globalAdmin === 'boolean'
      ? parsed.globalAdmin
      : parsed.role === 'admin'
  return {
    username: parsed.username,
    role: globalAdmin ? 'admin' : parsed.role,
    token: parsed.token,
    kind: 'api',
    globalAdmin,
    headOf: normalizeHeadOf(parsed.headOf),
  }
}

export function isGlobalAdminSession(session: AuthSession | null): boolean {
  if (!session) return false
  return typeof session.globalAdmin === 'boolean'
    ? session.globalAdmin
    : session.role === 'admin'
}

export function headOfFromSession(session: AuthSession | null): string[] {
  return normalizeHeadOf(session?.headOf)
}

export function canAccessAdminSession(session: AuthSession | null): boolean {
  return isGlobalAdminSession(session) || headOfFromSession(session).length > 0
}

export function readSession(): AuthSession | null {
  try {
    const raw = sessionStorage.getItem(SESSION_KEY)
    if (!raw) return null
    const session = normalizeSession(JSON.parse(raw) as unknown)
    if (!session) {
      sessionStorage.removeItem(SESSION_KEY)
      return null
    }
    return session
  } catch {
    return null
  }
}

export function writeSession(session: AuthSession): void {
  const normalized = normalizeSession(session) ?? session
  sessionStorage.setItem(SESSION_KEY, JSON.stringify(normalized))
}

export function clearSession(): void {
  sessionStorage.removeItem(SESSION_KEY)
}

export function createSession(
  username: string,
  role: AuthRole,
  token: string,
  access?: { globalAdmin?: boolean; headOf?: string[] },
): AuthSession {
  const globalAdmin = access?.globalAdmin ?? role === 'admin'
  return {
    username,
    role: globalAdmin ? 'admin' : role,
    token,
    kind: 'api',
    globalAdmin,
    headOf: normalizeHeadOf(access?.headOf),
  }
}
