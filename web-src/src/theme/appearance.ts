export type CoverLayout = 'window' | 'split' | 'tilted'
export type AccentStyle = 'stage' | 'frame' | 'word' | 'none'
export type ShellTheme = 'dark' | 'light' | 'accent'

export type ShellAppearance = {
  layout: CoverLayout
  accentStyle: AccentStyle
  theme: ShellTheme
  accent: string
}

export const COVER_LAYOUTS: readonly CoverLayout[] = [
  'window',
  'split',
  'tilted',
] as const

export const ACCENT_STYLES: readonly AccentStyle[] = [
  'stage',
  'frame',
  'word',
  'none',
] as const

export const SHELL_THEMES: readonly ShellTheme[] = [
  'dark',
  'light',
  'accent',
] as const

export const DEFAULT_APPEARANCE: ShellAppearance = {
  layout: 'window',
  accentStyle: 'stage',
  theme: 'dark',
  accent: '#a855f7',
}

export type AccentPreset = {
  hex: string
  label: string
}

export const ACCENT_PRESETS: readonly AccentPreset[] = [
  { hex: '#a855f7', label: 'Фіолетовий' },
  { hex: '#10b981', label: 'Смарагдовий' },
  { hex: '#d97706', label: 'Мідний' },
  { hex: '#be123c', label: 'Бордовий' },
  { hex: '#3b82f6', label: 'Кобальтовий' },
  { hex: '#71717a', label: 'Графітовий' },
] as const

export const LAYOUT_META: Record<
  CoverLayout,
  { label: string; description: string }
> = {
  window: {
    label: 'Вікно',
    description: 'Симетрична рамка по краях екрана',
  },
  split: {
    label: 'Асиметрія',
    description: 'Ширший акцентний край ліворуч',
  },
  tilted: {
    label: 'Перспектива',
    description: 'Легкий нахил зовнішньої сцени',
  },
}

export const ACCENT_STYLE_META: Record<
  AccentStyle,
  { label: string; description: string }
> = {
  stage: {
    label: 'Сцена',
    description: 'Текстуроване сяйво у зовнішніх кутах',
  },
  frame: {
    label: 'Рамка',
    description: 'Акцентний контур навколо вікна',
  },
  word: {
    label: 'Хром',
    description: 'Стримані акценти елементів навігації',
  },
  none: {
    label: 'Без акценту',
    description: 'Нейтральна матова оболонка',
  },
}

export const SHELL_THEME_META: Record<
  ShellTheme,
  { label: string; description: string }
> = {
  dark: {
    label: 'Темна',
    description: 'Матове темне вікно та глибокі кути',
  },
  light: {
    label: 'Світла',
    description: 'Чисте світле вікно на м’якому підкладі',
  },
  accent: {
    label: 'Акцентна',
    description: 'Насичена сцена у вибраному кольорі',
  },
}

const HEX_6_RE = /^#([0-9a-f]{6})$/i
const HEX_3_RE = /^#([0-9a-f]{3})$/i

export function normalizeHex(value: unknown): string | null {
  if (typeof value !== 'string') return null
  const trimmed = value.trim()
  const match6 = HEX_6_RE.exec(trimmed)
  if (match6) {
    return `#${match6[1].toLowerCase()}`
  }
  const match3 = HEX_3_RE.exec(trimmed)
  if (match3) {
    const [r, g, b] = match3[1].toLowerCase().split('')
    return `#${r}${r}${g}${g}${b}${b}`
  }
  return null
}

export function isCoverLayout(value: unknown): value is CoverLayout {
  return (
    typeof value === 'string' &&
    (COVER_LAYOUTS as readonly string[]).includes(value)
  )
}

export function isAccentStyle(value: unknown): value is AccentStyle {
  return (
    typeof value === 'string' &&
    (ACCENT_STYLES as readonly string[]).includes(value)
  )
}

export function isShellTheme(value: unknown): value is ShellTheme {
  return (
    typeof value === 'string' &&
    (SHELL_THEMES as readonly string[]).includes(value)
  )
}

export function sanitizeAppearance(raw: unknown): ShellAppearance {
  if (!raw || typeof raw !== 'object') {
    return { ...DEFAULT_APPEARANCE }
  }
  const obj = raw as Record<string, unknown>
  return {
    layout: isCoverLayout(obj.layout) ? obj.layout : DEFAULT_APPEARANCE.layout,
    accentStyle: isAccentStyle(obj.accentStyle)
      ? obj.accentStyle
      : DEFAULT_APPEARANCE.accentStyle,
    theme: isShellTheme(obj.theme) ? obj.theme : DEFAULT_APPEARANCE.theme,
    accent: normalizeHex(obj.accent) ?? DEFAULT_APPEARANCE.accent,
  }
}

const APPEARANCE_STORAGE_PREFIX = 'community-appearance:'
const GUEST_KEY = 'guest'

export function appearanceStorageKey(username?: string | null): string {
  const normalized = username?.trim().toLowerCase()
  return `${APPEARANCE_STORAGE_PREFIX}${normalized || GUEST_KEY}`
}

export function readSavedAppearance(username?: string | null): ShellAppearance {
  try {
    const raw = localStorage.getItem(appearanceStorageKey(username))
    if (!raw) return { ...DEFAULT_APPEARANCE }
    const parsed: unknown = JSON.parse(raw)
    return sanitizeAppearance(parsed)
  } catch {
    return { ...DEFAULT_APPEARANCE }
  }
}

export function writeSavedAppearance(
  appearance: ShellAppearance,
  username?: string | null,
): void {
  try {
    const clean = sanitizeAppearance(appearance)
    localStorage.setItem(appearanceStorageKey(username), JSON.stringify(clean))
  } catch {
    // ignore quota / private mode
  }
}

export function hexToRgb(hex: string): [number, number, number] {
  const clean = normalizeHex(hex) ?? DEFAULT_APPEARANCE.accent
  const n = Number.parseInt(clean.slice(1), 16)
  return [(n >> 16) & 255, (n >> 8) & 255, n & 255]
}

export function relativeLuminance(hex: string): number {
  const [r, g, b] = hexToRgb(hex)
  const channel = (v: number) => {
    const c = v / 255
    return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4)
  }
  return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b)
}

export function shadeHex(hex: string, amount: number): string {
  const [r, g, b] = hexToRgb(hex)
  const f = (v: number) =>
    Math.round(
      Math.min(
        255,
        Math.max(0, amount < 0 ? v * (1 + amount) : v + (255 - v) * amount),
      ),
    )
  return `rgb(${f(r)}, ${f(g)}, ${f(b)})`
}

export function mixRgbColors(
  a: [number, number, number],
  b: [number, number, number],
  t: number,
): string {
  const clamp = (v: number) => Math.round(Math.min(255, Math.max(0, v)))
  const r = clamp(a[0] + (b[0] - a[0]) * t)
  const g = clamp(a[1] + (b[1] - a[1]) * t)
  const bl = clamp(a[2] + (b[2] - a[2]) * t)
  return `rgb(${r}, ${g}, ${bl})`
}

export type ShellPalette = {
  tone: 'dark' | 'light'
  appBg: string
  appBgEdge: string
  appSurface: string
  appCard: string
  appInput: string
  appHeaderBg: string
  appBorder: string
  appText: string
  appSub: string
  shellRim: string
  shellInnerHighlight: string
  shellShadow: string
  stageBase: string
  stageMid: string
  stageHigh: string
  accentRgb: string
}

export function paletteOf(
  theme: ShellTheme,
  accent: string,
  accentStyle: AccentStyle = 'stage',
): ShellPalette {
  const safeAccent = normalizeHex(accent) ?? DEFAULT_APPEARANCE.accent
  const rgb = hexToRgb(safeAccent)
  const accentRgb = `${rgb[0]}, ${rgb[1]}, ${rgb[2]}`

  if (theme === 'light') {
    const rim =
      accentStyle === 'frame'
        ? `rgba(${accentRgb}, 0.45)`
        : 'rgba(24, 24, 27, 0.09)'
    return {
      tone: 'light',
      appBg: '#f4f4f6',
      appBgEdge: '#e8e8ee',
      appSurface: '#ffffff',
      appCard: '#f9f9fb',
      appInput: '#ffffff',
      appHeaderBg: 'rgba(255, 255, 255, 0.88)',
      appBorder: '#e2e2e8',
      appText: '#18181b',
      appSub: 'rgba(24, 24, 27, 0.6)',
      shellRim: rim,
      shellInnerHighlight: 'rgba(255, 255, 255, 0.9)',
      shellShadow: 'rgba(24, 24, 27, 0.14)',
      stageBase: mixRgbColors([244, 244, 246], rgb, 0.12),
      stageMid: mixRgbColors([255, 255, 255], rgb, 0.42),
      stageHigh: mixRgbColors([255, 255, 255], rgb, 0.16),
      accentRgb,
    }
  }

  if (theme === 'accent') {
    const isLightSurface = relativeLuminance(safeAccent) > 0.45
    if (isLightSurface) {
      return {
        tone: 'light',
        appBg: safeAccent,
        appBgEdge: shadeHex(safeAccent, -0.18),
        appSurface: '#ffffff',
        appCard: '#f8f8fa',
        appInput: '#ffffff',
        appHeaderBg: 'rgba(255, 255, 255, 0.9)',
        appBorder: 'rgba(20, 18, 22, 0.12)',
        appText: '#141216',
        appSub: 'rgba(20, 18, 22, 0.62)',
        shellRim: 'rgba(20, 18, 22, 0.14)',
        shellInnerHighlight: 'rgba(255, 255, 255, 0.85)',
        shellShadow: 'rgba(0, 0, 0, 0.28)',
        stageBase: shadeHex(safeAccent, -0.22),
        stageMid: safeAccent,
        stageHigh: shadeHex(safeAccent, 0.32),
        accentRgb,
      }
    }

    const deepSurface = mixRgbColors([16, 14, 20], rgb, 0.14)
    const deepCard = mixRgbColors([22, 19, 28], rgb, 0.18)
    const deepInput = mixRgbColors([14, 12, 18], rgb, 0.12)
    return {
      tone: 'dark',
      appBg: safeAccent,
      appBgEdge: shadeHex(safeAccent, -0.35),
      appSurface: deepSurface,
      appCard: deepCard,
      appInput: deepInput,
      appHeaderBg: 'rgba(18, 15, 23, 0.88)',
      appBorder: 'rgba(255, 255, 255, 0.12)',
      appText: '#ffffff',
      appSub: 'rgba(255, 255, 255, 0.68)',
      shellRim: 'rgba(255, 255, 255, 0.2)',
      shellInnerHighlight: 'rgba(255, 255, 255, 0.1)',
      shellShadow: 'rgba(0, 0, 0, 0.48)',
      stageBase: shadeHex(safeAccent, -0.42),
      stageMid: shadeHex(safeAccent, -0.08),
      stageHigh: shadeHex(safeAccent, 0.35),
      accentRgb,
    }
  }

  // Default: dark matte inner window + deep corners with optional accent glow
  const rim =
    accentStyle === 'frame'
      ? `rgba(${accentRgb}, 0.52)`
      : 'rgba(255, 255, 255, 0.09)'
  return {
    tone: 'dark',
    appBg: '#0e0c12',
    appBgEdge: '#16131b',
    appSurface: '#141219',
    appCard: '#1b1822',
    appInput: '#110f16',
    appHeaderBg: 'rgba(20, 18, 25, 0.88)',
    appBorder: 'rgba(255, 255, 255, 0.09)',
    appText: '#f5f4f8',
    appSub: 'rgba(255, 255, 255, 0.58)',
    shellRim: rim,
    shellInnerHighlight: 'rgba(255, 255, 255, 0.06)',
    shellShadow: 'rgba(0, 0, 0, 0.65)',
    stageBase: mixRgbColors([14, 12, 18], rgb, 0.18),
    stageMid: mixRgbColors([14, 12, 18], rgb, 0.68),
    stageHigh: mixRgbColors(rgb, [255, 255, 255], 0.35),
    accentRgb,
  }
}

export function applyAppearanceToDocument(appearance: ShellAppearance): void {
  const clean = sanitizeAppearance(appearance)
  const palette = paletteOf(clean.theme, clean.accent, clean.accentStyle)
  const root = document.documentElement

  root.dataset.shellTheme = clean.theme
  root.dataset.shellLayout = clean.layout
  root.dataset.shellAccentStyle = clean.accentStyle
  root.dataset.shellTone = palette.tone
  // Keep data-theme compatible with existing dark/light selectors (e.g. CircularCarousel)
  root.dataset.theme = palette.tone === 'light' ? 'white' : 'black'
  root.style.colorScheme = palette.tone

  root.style.setProperty('--shell-accent', clean.accent)
  root.style.setProperty('--shell-accent-rgb', palette.accentRgb)
  root.style.setProperty('--shell-rim', palette.shellRim)
  root.style.setProperty(
    '--shell-inner-highlight',
    palette.shellInnerHighlight,
  )
  root.style.setProperty('--shell-shadow', palette.shellShadow)
  root.style.setProperty('--app-bg', palette.appBg)
  root.style.setProperty('--app-bg-edge', palette.appBgEdge)
  root.style.setProperty('--app-surface', palette.appSurface)
  root.style.setProperty('--app-text', palette.appText)
  root.style.setProperty('--app-sub', palette.appSub)
  root.style.setProperty('--stage-base', palette.stageBase)
  root.style.setProperty('--stage-mid', palette.stageMid)
  root.style.setProperty('--stage-high', palette.stageHigh)

  // Map legacy --theme-* tokens so existing pages adapt smoothly inside the window
  root.style.setProperty('--theme-bg', palette.appSurface)
  root.style.setProperty('--theme-fg', palette.appText)
  root.style.setProperty('--theme-muted', palette.appSub)
  root.style.setProperty('--theme-border', palette.appBorder)
  root.style.setProperty('--theme-surface', palette.appCard)
  root.style.setProperty('--theme-header-bg', palette.appHeaderBg)
  root.style.setProperty('--theme-input-bg', palette.appInput)
  root.style.setProperty('--theme-card', palette.appCard)
}
