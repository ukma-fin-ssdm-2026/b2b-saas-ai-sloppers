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

function sanitizeUsername(raw: unknown): string | null {
  if (typeof raw !== 'string') return null
  const clean = raw.trim().replace(/[^a-zA-Z0-9._%+\-@]/g, '').slice(0, 254)
  return clean.length > 0 ? clean : null
}

function sanitizeToken(raw: unknown): string | null {
  if (typeof raw !== 'string') return null
  const clean = raw.trim()
  if (clean.length === 0 || clean === LEGACY_DEMO_TOKEN) return null
  return clean
}

function normalizeHeadOf(raw: unknown): string[] {
  if (!Array.isArray(raw)) return []
  return raw
    .filter((item): item is string => typeof item === 'string')
    .map((item) => item.trim().replace(/[^a-zA-Z0-9_-]/g, ''))
    .filter((item) => item.length > 0)
}

function normalizeSession(raw: unknown): AuthSession | null {
  if (!raw || typeof raw !== 'object') return null
  const parsed = raw as {
    username?: unknown
    role?: unknown
    token?: unknown
    kind?: unknown
    globalAdmin?: unknown
    headOf?: unknown
  }
  // Drop old demo sessions — only real JWT is accepted.
  if (parsed.kind === 'demo') return null
  const username = sanitizeUsername(parsed.username)
  const token = sanitizeToken(parsed.token)
  const role: AuthRole | null =
    parsed.role === 'admin'
      ? 'admin'
      : typeof parsed.role === 'string' && parsed.role.trim().length > 0
        ? 'user'
        : null
  if (!username || !token || !role) return null

  const globalAdmin =
    typeof parsed.globalAdmin === 'boolean'
      ? parsed.globalAdmin
      : role === 'admin'
  return {
    username,
    role: globalAdmin ? 'admin' : role,
    token,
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
  const normalized = normalizeSession(session)
  if (!normalized) return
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
