import { useEffect, useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import doraPortraitUrl from '../assets/dora-portrait.jpg'
import './DoraEasterEgg.css'

export const DORA_EASTER_EGG_DURATION_MS = 10_000

type Particle = {
  sx: number
  sy: number
  tx: number
  ty: number
  ex: number
  ey: number
  vx: number
  vy: number
  ox: number
  oy: number
  size: number
  color: string
  baseAlpha: number
  edgeWeight: number
  delay: number
  dissolveDelay: number
  phase: number
}

function easeOutCubic(t: number): number {
  const clamped = Math.min(1, Math.max(0, t))
  return 1 - Math.pow(1 - clamped, 3)
}

function easeInCubic(t: number): number {
  const clamped = Math.min(1, Math.max(0, t))
  return clamped * clamped * clamped
}

function buildParticles(
  image: HTMLImageElement,
  viewportW: number,
  viewportH: number,
): Particle[] {
  const offscreen = document.createElement('canvas')
  const targetWidth = Math.min(200, Math.max(144, Math.round(viewportW * 0.14)))
  const aspect = image.naturalHeight / Math.max(1, image.naturalWidth)
  const targetHeight = Math.round(targetWidth * aspect)
  offscreen.width = targetWidth
  offscreen.height = targetHeight

  const octx = offscreen.getContext('2d')
  if (!octx) return []
  octx.drawImage(image, 0, 0, targetWidth, targetHeight)

  const pixels = octx.getImageData(0, 0, targetWidth, targetHeight).data

  const maxDisplayH = viewportH * 0.74
  const maxDisplayW = viewportW * 0.76
  const scale = Math.min(maxDisplayW / targetWidth, maxDisplayH / targetHeight)
  const displayW = targetWidth * scale
  const displayH = targetHeight * scale
  const originX = (viewportW - displayW) / 2
  const originY = (viewportH - displayH) / 2 - viewportH * 0.02
  const cx = viewportW / 2
  const cy = viewportH / 2

  const step = 2
  const dotSize = Math.max(1.9, Math.min(3.5, scale * 1.15))
  const particles: Particle[] = []

  for (let y = 0; y < targetHeight; y += step) {
    const ny = y / Math.max(1, targetHeight - 1)
    for (let x = 0; x < targetWidth; x += step) {
      const nx = x / Math.max(1, targetWidth - 1)

      // Soft elliptical portrait vignette centered on face & head with dithered outer edge
      const exNorm = (nx - 0.5) / 0.45
      const eyNorm = (ny - 0.43) / 0.48
      const ellipseDist = Math.hypot(exNorm, eyNorm)
      if (ellipseDist > 1.08) continue

      let baseAlpha = 1
      if (ellipseDist > 0.72) {
        const edgeT = (ellipseDist - 0.72) / 0.36
        const keepProb = Math.max(0, 1 - edgeT * edgeT)
        if (Math.random() > keepProb) continue
        baseAlpha = Math.max(0.28, 1 - edgeT * 0.65)
      }

      const idx = (y * targetWidth + x) * 4
      const r = pixels.at(idx) ?? 0
      const g = pixels.at(idx + 1) ?? 0
      const b = pixels.at(idx + 2) ?? 0
      const a = pixels.at(idx + 3) ?? 0
      if (a < 40) continue

      const tx = originX + x * scale
      const ty = originY + y * scale

      // Start scattered in a wide spiral around the viewport
      const angle = Math.atan2(ty - cy, tx - cx) + (Math.random() - 0.5) * 1.8
      const dist =
        Math.max(viewportW, viewportH) * (0.45 + Math.random() * 0.45)
      const sx = cx + Math.cos(angle) * dist
      const sy = cy + Math.sin(angle) * dist

      // Exit swirl upwards & outwards
      const exitAngle =
        Math.atan2(ty - cy, tx - cx) + (Math.random() - 0.5) * 1.2
      const exitDist =
        Math.max(viewportW, viewportH) * (0.4 + Math.random() * 0.5)
      const ex = cx + Math.cos(exitAngle) * exitDist
      const ey = cy + Math.sin(exitAngle) * exitDist - viewportH * 0.14

      const edgeWeight = Math.min(1, Math.max(0, (ellipseDist - 0.35) / 0.7))

      particles.push({
        sx,
        sy,
        tx,
        ty,
        ex,
        ey,
        vx: 0,
        vy: 0,
        ox: 0,
        oy: 0,
        size: dotSize * (0.88 + Math.random() * 0.28),
        color: `rgb(${r}, ${g}, ${b})`,
        baseAlpha,
        edgeWeight,
        delay: Math.min(0.9, ellipseDist * 0.52 + Math.random() * 0.35),
        dissolveDelay: Math.min(
          0.9,
          (1 - ny) * 0.5 + Math.random() * 0.4,
        ),
        phase: Math.random() * Math.PI * 2,
      })
    }
  }

  return particles
}

export type DoraEasterEggProps = {
  onComplete: () => void
}

function DoraEasterEgg({ onComplete }: DoraEasterEggProps) {
  const canvasRef = useRef<HTMLCanvasElement | null>(null)
  const [fadingOut, setFadingOut] = useState(false)
  const [reducedMotion] = useState(() => {
    if (typeof window === 'undefined' || !window.matchMedia) return false
    return window.matchMedia('(prefers-reduced-motion: reduce)').matches
  })

  useEffect(() => {
    const fadeTimer = window.setTimeout(
      () => setFadingOut(true),
      DORA_EASTER_EGG_DURATION_MS - 500,
    )
    const doneTimer = window.setTimeout(onComplete, DORA_EASTER_EGG_DURATION_MS)

    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        onComplete()
      }
    }
    window.addEventListener('keydown', onKeyDown)

    return () => {
      window.clearTimeout(fadeTimer)
      window.clearTimeout(doneTimer)
      window.removeEventListener('keydown', onKeyDown)
    }
  }, [onComplete])

  useEffect(() => {
    if (reducedMotion) return
    const canvas = canvasRef.current
    if (!canvas) return
    const ctx = canvas.getContext('2d')
    if (!ctx) return

    let cancelled = false
    let rafId = 0
    let particles: Particle[] = []
    const pointer = { x: -9999, y: -9999, active: false }

    const resize = (img?: HTMLImageElement) => {
      const dpr = Math.min(window.devicePixelRatio || 1, 2)
      const w = window.innerWidth
      const h = window.innerHeight
      canvas.width = Math.round(w * dpr)
      canvas.height = Math.round(h * dpr)
      canvas.style.width = `${w}px`
      canvas.style.height = `${h}px`
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0)
      if (img && img.naturalWidth > 0) {
        particles = buildParticles(img, w, h)
      }
    }

    const onPointerMove = (e: PointerEvent) => {
      pointer.x = e.clientX
      pointer.y = e.clientY
      pointer.active = true
    }

    const onPointerLeave = () => {
      pointer.active = false
    }

    window.addEventListener('pointermove', onPointerMove)
    window.addEventListener('pointerleave', onPointerLeave)

    const img = new Image()
    const startedAt = performance.now()

    const onResize = () => resize(img)
    window.addEventListener('resize', onResize)

    const renderFrame = (now: number) => {
      if (cancelled) return
      const elapsedSec = (now - startedAt) / 1000
      const w = window.innerWidth
      const h = window.innerHeight
      ctx.clearRect(0, 0, w, h)

      const assembleDuration = 2.0
      const dissolveStart = 7.4
      const dissolveDuration = 1.9

      for (const p of particles) {
        let x: number
        let y: number
        let alpha: number

        if (elapsedSec < dissolveStart) {
          const t = (elapsedSec - p.delay) / assembleDuration
          const eased = easeOutCubic(t)
          const swirl = (1 - eased) * 1.35
          const cos = Math.cos(swirl)
          const sin = Math.sin(swirl)
          const dx0 = p.sx - p.tx
          const dy0 = p.sy - p.ty
          const rx = dx0 * cos - dy0 * sin
          const ry = dx0 * sin + dy0 * cos

          // Keep facial center razor-sharp; outer vignette particles gently drift
          const driftAmp = (0.35 + p.edgeWeight * 1.4) * eased
          const breathe =
            eased > 0.85 ? Math.sin(elapsedSec * 2.0 + p.phase) * driftAmp : 0
          const breatheY =
            eased > 0.85 ? Math.cos(elapsedSec * 1.6 + p.phase) * driftAmp : 0

          // Subtle interactive pointer ripple when assembled
          if (pointer.active && eased > 0.7) {
            const mdx = p.tx + p.ox - pointer.x
            const mdy = p.ty + p.oy - pointer.y
            const distSq = mdx * mdx + mdy * mdy
            const radius = 110
            if (distSq < radius * radius && distSq > 0.01) {
              const dist = Math.sqrt(distSq)
              const force = ((radius - dist) / radius) * 4.0
              p.vx += (mdx / dist) * force
              p.vy += (mdy / dist) * force
            }
          }

          p.vx = (p.vx - p.ox * 0.14) * 0.82
          p.vy = (p.vy - p.oy * 0.14) * 0.82
          p.ox += p.vx
          p.oy += p.vy

          x = p.tx + rx * (1 - eased) + breathe + p.ox
          y = p.ty + ry * (1 - eased) + breatheY + p.oy
          alpha = Math.min(1, Math.max(0, t * 1.6)) * p.baseAlpha
        } else {
          const dt =
            (elapsedSec - dissolveStart - p.dissolveDelay) / dissolveDuration
          const eased = easeInCubic(dt)
          x = p.tx + p.ox + (p.ex - p.tx) * eased
          y = p.ty + p.oy + (p.ey - p.ty) * eased
          alpha = Math.max(0, 1 - eased * 1.15) * p.baseAlpha
        }

        if (alpha <= 0.01) continue

        ctx.globalAlpha = alpha
        ctx.fillStyle = p.color
        ctx.fillRect(x - p.size * 0.5, y - p.size * 0.5, p.size, p.size)
      }

      ctx.globalAlpha = 1
      rafId = window.requestAnimationFrame(renderFrame)
    }

    img.onload = () => {
      if (cancelled) return
      resize(img)
      rafId = window.requestAnimationFrame(renderFrame)
    }
    img.src = doraPortraitUrl

    return () => {
      cancelled = true
      window.cancelAnimationFrame(rafId)
      window.removeEventListener('resize', onResize)
      window.removeEventListener('pointermove', onPointerMove)
      window.removeEventListener('pointerleave', onPointerLeave)
    }
  }, [reducedMotion])

  return createPortal(
    <div
      className={`dora-easter-egg${fadingOut ? ' dora-easter-egg--out' : ''}`}
      role="dialog"
      aria-modal="true"
      aria-label="Секретна анімація #fordora"
      onClick={onComplete}
    >
      {reducedMotion ? (
        <img
          src={doraPortraitUrl}
          alt=""
          className="dora-easter-egg__static-img"
        />
      ) : (
        <canvas ref={canvasRef} className="dora-easter-egg__canvas" />
      )}
      <div className="dora-easter-egg__caption">
        <span className="dora-easter-egg__tag">#fordora</span>
        <span className="dora-easter-egg__hint">Клік або Esc — закрити</span>
      </div>
    </div>,
    document.body,
  )
}

export default DoraEasterEgg
