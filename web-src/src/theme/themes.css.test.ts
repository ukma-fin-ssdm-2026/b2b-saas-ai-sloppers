import { readFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { describe, expect, it } from 'vitest'

const dir = dirname(fileURLToPath(import.meta.url))
const shellCss = readFileSync(join(dir, 'shell.css'), 'utf8')
const themesCss = readFileSync(join(dir, 'themes.css'), 'utf8')

describe('shell.css and themes.css window-in-window tokens', () => {
  it('defines stage backdrop, gutter frame, and rounded inner window', () => {
    expect(shellCss).toContain('.app-stage-backdrop')
    expect(shellCss).toContain('.app-stage-frame')
    expect(shellCss).toContain('.app-window')
    expect(shellCss).toMatch(/border-radius:\s*var\(--shell-radius\)/)
    expect(shellCss).toContain("html[data-shell-accent-style='stage']")
    expect(shellCss).toContain("html[data-shell-layout='split']")
    expect(shellCss).toContain("html[data-shell-layout='tilted']")
  })

  it('does not rely on legacy grainient mix-blend-mode difference hacks', () => {
    expect(themesCss).not.toMatch(/mix-blend-mode:\s*difference/)
    expect(themesCss).not.toContain("html[data-theme='grainient']")
  })

  it('maps light and dark page surfaces to app surface tokens', () => {
    expect(themesCss).toContain('var(--app-surface')
    expect(themesCss).toContain("html[data-shell-tone='light']")
  })
})
