import { useEffect, useId, useRef, useState, type FormEvent } from 'react'
import { createPortal } from 'react-dom'
import { ApiError, createComplaint } from '../api/moderation'
import {
  COMPLAINT_CATEGORY_LABELS,
  type ComplaintCategory,
  type ContentType,
} from '../types/moderation'
import { apiErrorMessage } from '../utils/apiErrorMessage'
import './ComplaintMenu.css'

const CATEGORIES: readonly [ComplaintCategory, string][] = Object.entries(
  COMPLAINT_CATEGORY_LABELS,
) as [ComplaintCategory, string][]

export type ComplaintMenuProps = {
  targetType: ContentType
  targetId: string
}

function complaintErrorMessage(err: unknown): string {
  if (err instanceof ApiError && err.status === 409) {
    try {
      const parsed = JSON.parse(err.body) as { error?: { code?: string } }
      if (parsed.error?.code === 'ALREADY_COMPLAINED') {
        return 'Ви вже надсилали скаргу на цей запис.'
      }
    } catch {
      // fall through
    }
  }
  return apiErrorMessage(err, 'Не вдалося надіслати скаргу')
}

function ComplaintMenu({ targetType, targetId }: ComplaintMenuProps) {
  const [menuOpen, setMenuOpen] = useState(false)
  const [dialogOpen, setDialogOpen] = useState(false)
  const [category, setCategory] = useState<ComplaintCategory>('SPAM')
  const [comment, setComment] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [submitted, setSubmitted] = useState(false)

  const wrapRef = useRef<HTMLDivElement | null>(null)
  const headingId = useId()
  const categoryId = useId()
  const commentId = useId()

  useEffect(() => {
    if (!menuOpen) return
    const onPointerDown = (e: PointerEvent) => {
      if (wrapRef.current && !wrapRef.current.contains(e.target as Node)) {
        setMenuOpen(false)
      }
    }
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setMenuOpen(false)
    }
    window.addEventListener('pointerdown', onPointerDown)
    window.addEventListener('keydown', onKeyDown)
    return () => {
      window.removeEventListener('pointerdown', onPointerDown)
      window.removeEventListener('keydown', onKeyDown)
    }
  }, [menuOpen])

  useEffect(() => {
    if (!dialogOpen) return
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && !busy) {
        setDialogOpen(false)
      }
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [dialogOpen, busy])

  function openDialog() {
    setMenuOpen(false)
    setError(null)
    setDialogOpen(true)
  }

  function closeDialog() {
    if (busy) return
    setDialogOpen(false)
  }

  async function onSubmit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      const trimmed = comment.trim()
      await createComplaint({
        targetType,
        targetId,
        category,
        comment: trimmed || undefined,
      })
      setSubmitted(true)
      setComment('')
    } catch (err) {
      setError(complaintErrorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  const targetTitle =
    targetType === 'ADVERT'
      ? 'Поскаржитися на оголошення'
      : 'Поскаржитися на відгук'

  return (
    <div className="complaint-menu" ref={wrapRef}>
      <button
        type="button"
        className="orgs-btn complaint-menu__trigger"
        aria-label="Додаткові дії"
        aria-haspopup="menu"
        aria-expanded={menuOpen}
        onClick={() => setMenuOpen((v) => !v)}
      >
        ⋯
      </button>

      {menuOpen ? (
        <div className="complaint-menu__popover" role="menu">
          <button
            type="button"
            role="menuitem"
            className="complaint-menu__item"
            onClick={openDialog}
          >
            Поскаржитися
          </button>
        </div>
      ) : null}

      {dialogOpen
        ? createPortal(
            <div className="complaint-backdrop">
              <button
                type="button"
                className="complaint-backdrop__scrim"
                aria-label="Закрити діалог"
                onClick={closeDialog}
              />
              <div
                className="complaint-dialog"
                role="dialog"
                aria-modal="true"
                aria-labelledby={headingId}
              >
                <h3 id={headingId} className="complaint-dialog__title">
                  {targetTitle}
                </h3>

                {submitted ? (
                  <div className="complaint-dialog__done">
                    <p className="panel-ok">Дякуємо, модератор перегляне</p>
                    <div className="panel-actions">
                      <button
                        type="button"
                        className="orgs-btn"
                        onClick={closeDialog}
                      >
                        Закрити
                      </button>
                    </div>
                  </div>
                ) : (
                  <form
                    className="panel-form"
                    style={{ marginBottom: 0 }}
                    onSubmit={(e) => void onSubmit(e)}
                  >
                    <div className="panel-field">
                      <label htmlFor={categoryId}>Категорія</label>
                      <select
                        id={categoryId}
                        value={category}
                        onChange={(e) =>
                          setCategory(e.target.value as ComplaintCategory)
                        }
                        disabled={busy}
                      >
                        {CATEGORIES.map(([value, label]) => (
                          <option key={value} value={value}>
                            {label}
                          </option>
                        ))}
                      </select>
                    </div>

                    <div className="panel-field">
                      <label htmlFor={commentId}>
                        Коментар (необов’язково)
                      </label>
                      <textarea
                        id={commentId}
                        value={comment}
                        onChange={(e) => setComment(e.target.value)}
                        maxLength={500}
                        rows={3}
                        placeholder="Опишіть причину скарги…"
                        disabled={busy}
                      />
                    </div>

                    {error ? <p className="panel-error">{error}</p> : null}

                    <div className="panel-actions">
                      <button
                        type="submit"
                        className="orgs-btn"
                        disabled={busy}
                      >
                        {busy ? 'Надсилання…' : 'Надіслати скаргу'}
                      </button>
                      <button
                        type="button"
                        className="orgs-btn"
                        disabled={busy}
                        onClick={closeDialog}
                      >
                        Скасувати
                      </button>
                    </div>
                  </form>
                )}
              </div>
            </div>,
            document.body,
          )
        : null}
    </div>
  )
}

export default ComplaintMenu
