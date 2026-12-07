import { afterEach, describe, expect, it } from 'vitest'
import {
  appearanceStorageKey,
  applyAppearanceToDocument,
  DEFAULT_APPEARANCE,
  isAccentStyle,
  isCoverLayout,
  isShellTheme,
  normalizeHex,
  paletteOf,
  readSavedAppearance,
  sanitizeAppearance,
  writeSavedAppearance,
  type ShellAppearance,
} from './appearance'

describe('appearance helpers', () => {
  afterEach(() => {
    document.documentElement.removeAttribute('data-theme')
    document.documentElement.removeAttribute('data-shell-theme')
    document.documentElement.removeAttribute('data-shell-layout')
    document.documentElement.removeAttribute('data-shell-accent-style')
    document.documentElement.removeAttribute('data-shell-tone')
    document.documentElement.style.cssText = ''
    localStorage.clear()
  })

  it('validates layout, accentStyle, theme, and hex colors', () => {
    expect(isCoverLayout('window')).toBe(true)
    expect(isCoverLayout('split')).toBe(true)
    expect(isCoverLayout('tilted')).toBe(true)
    expect(isCoverLayout('grid')).toBe(false)

    expect(isAccentStyle('stage')).toBe(true)
    expect(isAccentStyle('frame')).toBe(true)
    expect(isAccentStyle('word')).toBe(true)
    expect(isAccentStyle('none')).toBe(true)
    expect(isAccentStyle('grainient')).toBe(false)

    expect(isShellTheme('dark')).toBe(true)
    expect(isShellTheme('light')).toBe(true)
    expect(isShellTheme('accent')).toBe(true)
    expect(isShellTheme('black')).toBe(false)

    expect(normalizeHex('#A855F7')).toBe('#a855f7')
    expect(normalizeHex(' #0f8 ')).toBe('#00ff88')
    expect(normalizeHex('not-a-hex')).toBeNull()
    expect(normalizeHex('#12345')).toBeNull()
    expect(normalizeHex(null)).toBeNull()
  })

  it('sanitizes partial or corrupted objects back to defaults', () => {
    expect(sanitizeAppearance(null)).toEqual(DEFAULT_APPEARANCE)
    expect(sanitizeAppearance('garbage')).toEqual(DEFAULT_APPEARANCE)
    expect(
      sanitizeAppearance({
        layout: 'invalid',
        accentStyle: 'frame',
        theme: 'light',
        accent: 'rgb(0,0,0)',
      }),
    ).toEqual({
      layout: 'window',
      accentStyle: 'frame',
      theme: 'light',
      accent: DEFAULT_APPEARANCE.accent,
    })
  })

  it('persists appearance per normalized username and for guests in localStorage', () => {
    expect(appearanceStorageKey('Student@ukma.edu.ua')).toBe(
      'community-appearance:student@ukma.edu.ua',
    )
    expect(appearanceStorageKey(null)).toBe('community-appearance:guest')
    expect(appearanceStorageKey('')).toBe('community-appearance:guest')

    const custom: ShellAppearance = {
      layout: 'split',
      accentStyle: 'frame',
      theme: 'light',
      accent: '#10b981',
    }
    writeSavedAppearance(custom, 'Student@ukma.edu.ua')
    expect(readSavedAppearance('student@ukma.edu.ua')).toEqual(custom)
    expect(readSavedAppearance('other@ukma.edu.ua')).toEqual(DEFAULT_APPEARANCE)

    // Corrupted JSON falls back to DEFAULT_APPEARANCE
    localStorage.setItem('community-appearance:guest', '{broken json')
    expect(readSavedAppearance(null)).toEqual(DEFAULT_APPEARANCE)
  })

  it('computes accessible dark/light/accent palettes', () => {
    const dark = paletteOf('dark', '#a855f7', 'stage')
    expect(dark.tone).toBe('dark')
    expect(dark.appBg).toBe('#0e0c12')

    const light = paletteOf('light', '#a855f7', 'stage')
    expect(light.tone).toBe('light')
    expect(light.appSurface).toBe('#ffffff')

    const brightAccent = paletteOf('accent', '#fde047', 'stage')
    expect(brightAccent.tone).toBe('light')
    expect(brightAccent.appSurface).toBe('#ffffff')

    const deepAccent = paletteOf('accent', '#3b0764', 'stage')
    expect(deepAccent.tone).toBe('dark')
  })

  it('applyAppearanceToDocument sets data attributes, color-scheme, and CSS variables', () => {
    applyAppearanceToDocument({
      layout: 'tilted',
      accentStyle: 'frame',
      theme: 'light',
      accent: '#10b981',
    })

    const root = document.documentElement
    expect(root.dataset.shellTheme).toBe('light')
    expect(root.dataset.shellLayout).toBe('tilted')
    expect(root.dataset.shellAccentStyle).toBe('frame')
    expect(root.dataset.shellTone).toBe('light')
    expect(root.dataset.theme).toBe('white')
    expect(root.style.colorScheme).toBe('light')
    expect(root.style.getPropertyValue('--shell-accent')).toBe('#10b981')
    expect(root.style.getPropertyValue('--app-surface')).toBe('#ffffff')
  })
})
