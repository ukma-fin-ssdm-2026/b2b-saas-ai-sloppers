import {
  lazy,
  Suspense,
  useEffect,
  useState,
  type ReactNode,
} from 'react'
import { createPortal } from 'react-dom'
import { paletteOf } from '../theme/appearance'
import { useAppearance } from '../theme/ThemeContext'
import '../theme/shell.css'
import './StringLights.css'

const StringLights = lazy(() => import('./StringLights'))

const CHRISTMAS_COLORS = ['#ff4d5a', '#ffb84d', '#34d399', '#60a5fa', '#c084fc']

function computeLightsLayout(viewportWidth: number) {
  const safeWidth = Math.max(360, viewportWidth)
  const count = Math.max(8, Math.min(48, Math.round(safeWidth / 95)))
  return { count, sag: 0.45, height: 240 }
}

export type AppShellProps = {
  children: ReactNode
  overlay?: ReactNode
  visible?: boolean
  ariaHidden?: boolean
}

function AppShell({
  children,
  overlay,
  visible = true,
  ariaHidden = false,
}: AppShellProps) {
  const { appearance, christmasLights } = useAppearance()
  const [viewportWidth, setViewportWidth] = useState(() =>
    typeof window !== 'undefined' ? window.innerWidth : 1440,
  )

  useEffect(() => {
    if (!christmasLights) return
    let timer = 0
    const onResize = () => {
      window.clearTimeout(timer)
      timer = window.setTimeout(() => {
        setViewportWidth(window.innerWidth)
      }, 120)
    }
    window.addEventListener('resize', onResize)
    return () => {
      window.clearTimeout(timer)
      window.removeEventListener('resize', onResize)
    }
  }, [christmasLights])

  const tone = paletteOf(
    appearance.theme,
    appearance.accent,
    appearance.accentStyle,
  ).tone
  const lights = computeLightsLayout(viewportWidth)

  return (
    <div className="app-shell">
      <div className="app-stage-backdrop" aria-hidden="true">
        <div className="app-stage-backdrop__mesh" />
        <div className="app-stage-backdrop__grain" />
      </div>
      {christmasLights
        ? createPortal(
            <div
              className="christmas-lights-overlay"
              style={{ height: `${lights.height}px` }}
              aria-hidden="true"
              data-testid="christmas-lights"
            >
              <Suspense fallback={null}>
                <StringLights
                  colors={CHRISTMAS_COLORS}
                  count={lights.count}
                  bulbSize={22}
                  sag={lights.sag}
                  depth={0.08}
                  twinkle
                  intro
                  theme={tone}
                />
              </Suspense>
            </div>,
            document.body,
          )
        : null}
      {overlay}
      <div
        className={`app-stage-frame app-main${visible ? ' app-main--visible' : ''}`}
        aria-hidden={ariaHidden}
      >
        <div className="app-stage-tilt-plate" aria-hidden="true" />
        <div className="app-window">{children}</div>
      </div>
    </div>
  )
}

export default AppShell
