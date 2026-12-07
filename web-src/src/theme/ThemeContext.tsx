import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react'
import { useAuth } from '../auth/AuthContext'
import {
  applyAppearanceToDocument,
  DEFAULT_APPEARANCE,
  readSavedAppearance,
  sanitizeAppearance,
  writeSavedAppearance,
  type ShellAppearance,
  type ShellTheme,
} from './appearance'

export type AppearanceContextValue = {
  appearance: ShellAppearance
  setAppearance: (patch: Partial<ShellAppearance>) => void
  resetAppearance: () => void
  theme: ShellTheme
  setTheme: (theme: ShellTheme) => void
  christmasLights: boolean
  enableChristmasLights: () => void
}

const AppearanceContext = createContext<AppearanceContextValue | null>(null)

export function ThemeProvider({ children }: { children: ReactNode }) {
  const { isAuthenticated, session } = useAuth()
  const userKey = isAuthenticated ? session?.username ?? null : null

  const [appearance, setAppearanceState] = useState<ShellAppearance>(() =>
    readSavedAppearance(userKey),
  )
  const [christmasLights, setChristmasLights] = useState(false)

  useEffect(() => {
    setAppearanceState(readSavedAppearance(userKey))
  }, [userKey])

  useEffect(() => {
    applyAppearanceToDocument(appearance)
  }, [appearance])

  const setAppearance = useCallback(
    (patch: Partial<ShellAppearance>) => {
      setAppearanceState((prev) => {
        const next = sanitizeAppearance({ ...prev, ...patch })
        writeSavedAppearance(next, userKey)
        return next
      })
    },
    [userKey],
  )

  const resetAppearance = useCallback(() => {
    const next = { ...DEFAULT_APPEARANCE }
    setAppearanceState(next)
    writeSavedAppearance(next, userKey)
  }, [userKey])

  const setTheme = useCallback(
    (theme: ShellTheme) => {
      setAppearance({ theme })
    },
    [setAppearance],
  )

  const enableChristmasLights = useCallback(() => {
    setChristmasLights(true)
  }, [])

  const value = useMemo<AppearanceContextValue>(
    () => ({
      appearance,
      setAppearance,
      resetAppearance,
      theme: appearance.theme,
      setTheme,
      christmasLights,
      enableChristmasLights,
    }),
    [
      appearance,
      setAppearance,
      resetAppearance,
      setTheme,
      christmasLights,
      enableChristmasLights,
    ],
  )

  return (
    <AppearanceContext.Provider value={value}>
      {children}
    </AppearanceContext.Provider>
  )
}

export const AppearanceProvider = ThemeProvider

// eslint-disable-next-line react-refresh/only-export-components
export function useAppearance(): AppearanceContextValue {
  const ctx = useContext(AppearanceContext)
  if (!ctx) {
    throw new Error('useAppearance must be used within ThemeProvider')
  }
  return ctx
}

// eslint-disable-next-line react-refresh/only-export-components
export function useTheme(): AppearanceContextValue {
  const ctx = useContext(AppearanceContext)
  if (!ctx) {
    throw new Error('useTheme must be used within ThemeProvider')
  }
  return ctx
}
