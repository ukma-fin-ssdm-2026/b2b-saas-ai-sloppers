import { useCallback, useEffect, useState, type CSSProperties } from 'react'
import {
  ACCENT_PRESETS,
  ACCENT_STYLE_META,
  LAYOUT_META,
  normalizeHex,
  paletteOf,
  SHELL_THEME_META,
  type AccentStyle,
  type CoverLayout,
  type ShellTheme,
} from '../theme/appearance'
import { useAppearance } from '../theme/ThemeContext'
import DoraEasterEgg from './DoraEasterEgg'
import './AppearanceSettings.css'

const DORA_EASTER_EGG_TAG = '#fordora'
const CHRISTMAS_EASTER_EGG_TAG = '#christmas'

const THEME_OPTIONS = Object.entries(SHELL_THEME_META) as [
  ShellTheme,
  { label: string; description: string },
][]

const LAYOUT_OPTIONS = Object.entries(LAYOUT_META) as [
  CoverLayout,
  { label: string; description: string },
][]

const ACCENT_STYLE_OPTIONS = Object.entries(ACCENT_STYLE_META) as [
  AccentStyle,
  { label: string; description: string },
][]

function AppearanceSettings() {
  const {
    appearance,
    setAppearance,
    resetAppearance,
    enableChristmasLights,
  } = useAppearance()
  const [hexDraft, setHexDraft] = useState(appearance.accent)
  const [showDoraEgg, setShowDoraEgg] = useState(false)

  useEffect(() => {
    setHexDraft(appearance.accent)
  }, [appearance.accent])

  const closeDoraEgg = useCallback(() => {
    setShowDoraEgg(false)
  }, [])

  const previewPalette = paletteOf(
    appearance.theme,
    appearance.accent,
    appearance.accentStyle,
  )

  const previewStyle = {
    '--preview-bg': previewPalette.appBg,
    '--preview-bg-edge': previewPalette.appBgEdge,
    '--preview-surface': previewPalette.appSurface,
    '--preview-text': previewPalette.appText,
    '--preview-sub': previewPalette.appSub,
    '--preview-rim': previewPalette.shellRim,
    '--preview-accent': appearance.accent,
    '--preview-accent-rgb': previewPalette.accentRgb,
    '--preview-stage-mid': previewPalette.stageMid,
    '--preview-stage-high': previewPalette.stageHigh,
  } as CSSProperties

  function handleHexInput(value: string) {
    const lowered = value.trim().toLowerCase()
    if (lowered === DORA_EASTER_EGG_TAG) {
      setShowDoraEgg(true)
      setHexDraft(appearance.accent)
      return
    }
    if (lowered === CHRISTMAS_EASTER_EGG_TAG) {
      enableChristmasLights()
      setHexDraft(appearance.accent)
      return
    }
    setHexDraft(value)
    const normalized = normalizeHex(value)
    if (normalized) {
      setAppearance({ accent: normalized })
    }
  }

  function handleHexBlur() {
    const normalized = normalizeHex(hexDraft)
    if (normalized) {
      setHexDraft(normalized)
      setAppearance({ accent: normalized })
    } else {
      setHexDraft(appearance.accent)
    }
  }

  return (
    <section
      id="appearance"
      className="appearance-section"
      aria-labelledby="appearance-heading"
    >
      <div className="appearance-section__head">
        <div>
          <p className="panel-page__eyebrow">Персоналізація</p>
          <h2 id="appearance-heading" className="appearance-section__title">
            Вигляд інтерфейсу
          </h2>
          <p className="panel-page__lead appearance-section__lead">
            Налаштуйте зовнішню рамку-сцену та тему вікна. Зміни зберігаються
            локально у цьому браузері.
          </p>
        </div>

        <div
          className={`appearance-preview appearance-preview--layout-${appearance.layout} appearance-preview--style-${appearance.accentStyle} appearance-preview--theme-${appearance.theme}`}
          style={previewStyle}
          aria-hidden="true"
        >
          <div className="appearance-preview__mesh" />
          {appearance.layout === 'tilted' ? (
            <div className="appearance-preview__tilt-plate" />
          ) : null}
          <div className="appearance-preview__window">
            <div className="appearance-preview__bar">
              <span className="appearance-preview__brand">
                Student Community
              </span>
              <span className="appearance-preview__dots">
                <i />
                <i />
              </span>
            </div>
            <div className="appearance-preview__body">
              <span className="appearance-preview__line appearance-preview__line--lg" />
              <span className="appearance-preview__line appearance-preview__line--sm" />
            </div>
          </div>
        </div>
      </div>

      <div className="appearance-group">
        <span className="appearance-group__label" id="appearance-theme-label">
          Тема
        </span>
        <div
          className="appearance-options"
          role="group"
          aria-labelledby="appearance-theme-label"
        >
          {THEME_OPTIONS.map(([id, meta]) => {
            const active = appearance.theme === id
            return (
              <button
                key={id}
                type="button"
                className={`appearance-option${active ? ' appearance-option--active' : ''}`}
                aria-pressed={active}
                onClick={() => setAppearance({ theme: id })}
              >
                <span className="appearance-option__title">{meta.label}</span>
                <span className="appearance-option__desc">
                  {meta.description}
                </span>
              </button>
            )
          })}
        </div>
      </div>

      <div className="appearance-group">
        <span className="appearance-group__label" id="appearance-layout-label">
          Компоновка сцени
        </span>
        <div
          className="appearance-options"
          role="group"
          aria-labelledby="appearance-layout-label"
        >
          {LAYOUT_OPTIONS.map(([id, meta]) => {
            const active = appearance.layout === id
            return (
              <button
                key={id}
                type="button"
                className={`appearance-option${active ? ' appearance-option--active' : ''}`}
                aria-pressed={active}
                onClick={() => setAppearance({ layout: id })}
              >
                <span className="appearance-option__title">{meta.label}</span>
                <span className="appearance-option__desc">
                  {meta.description}
                </span>
              </button>
            )
          })}
        </div>
      </div>

      <div className="appearance-group">
        <span className="appearance-group__label" id="appearance-style-label">
          Стиль акценту
        </span>
        <div
          className="appearance-options appearance-options--four"
          role="group"
          aria-labelledby="appearance-style-label"
        >
          {ACCENT_STYLE_OPTIONS.map(([id, meta]) => {
            const active = appearance.accentStyle === id
            return (
              <button
                key={id}
                type="button"
                className={`appearance-option${active ? ' appearance-option--active' : ''}`}
                aria-pressed={active}
                onClick={() => setAppearance({ accentStyle: id })}
              >
                <span className="appearance-option__title">{meta.label}</span>
                <span className="appearance-option__desc">
                  {meta.description}
                </span>
              </button>
            )
          })}
        </div>
      </div>

      <div className="appearance-group">
        <span className="appearance-group__label" id="appearance-accent-label">
          Акцентний колір
        </span>
        <div className="appearance-accent-row">
          <div
            className="appearance-swatches"
            role="group"
            aria-labelledby="appearance-accent-label"
          >
            {ACCENT_PRESETS.map((preset) => {
              const active =
                appearance.accent.toLowerCase() === preset.hex.toLowerCase()
              return (
                <button
                  key={preset.hex}
                  type="button"
                  className={`appearance-swatch${active ? ' appearance-swatch--active' : ''}`}
                  style={{ backgroundColor: preset.hex }}
                  aria-label={`${preset.label} (${preset.hex})`}
                  aria-pressed={active}
                  title={preset.label}
                  onClick={() => setAppearance({ accent: preset.hex })}
                />
              )
            })}
          </div>

          <div className="appearance-custom-color">
            <label
              htmlFor="appearance-color-picker"
              className="appearance-custom-color__picker-wrap"
              title="Обрати довільний колір"
            >
              <input
                id="appearance-color-picker"
                type="color"
                className="appearance-custom-color__picker"
                aria-label="Обрати довільний акцентний колір"
                value={appearance.accent}
                onChange={(e) => setAppearance({ accent: e.target.value })}
              />
            </label>
            <input
              id="appearance-hex-input"
              type="text"
              className="appearance-custom-color__hex"
              aria-label="HEX-код акцентного кольору"
              value={hexDraft}
              onChange={(e) => handleHexInput(e.target.value)}
              onBlur={handleHexBlur}
              maxLength={12}
              spellCheck={false}
              placeholder="#a855f7"
            />
          </div>
        </div>
      </div>

      <div className="panel-actions appearance-section__actions">
        <button
          type="button"
          className="orgs-btn"
          onClick={resetAppearance}
        >
          Скинути за замовчуванням
        </button>
      </div>

      {showDoraEgg ? <DoraEasterEgg onComplete={closeDoraEgg} /> : null}
    </section>
  )
}

export default AppearanceSettings
