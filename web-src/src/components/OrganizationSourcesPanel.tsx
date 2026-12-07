import { useCallback, useEffect, useState, type FormEvent } from 'react'
import {
  addSource,
  deleteSource,
  listSources,
  updateSource,
} from '../api/sources'
import type { ScraperSource } from '../types/source'
import { apiErrorMessage } from '../utils/apiErrorMessage'
import { formatEventDateTime } from '../utils/datetime'

export type OrganizationSourcesPanelProps = {
  organizationId: string
  isArchived?: boolean
}

function formatRunStatus(source: ScraperSource): string {
  if (!source.lastRunAt || !source.lastRunStatus) {
    return 'Ще не запускався'
  }
  const when = formatEventDateTime(source.lastRunAt)
  if (source.lastRunStatus === 'SUCCESS') {
    return `Останній збір: ${when} — успішно`
  }
  return `Останній збір: ${when} — помилка`
}

function OrganizationSourcesPanel({
  organizationId,
  isArchived = false,
}: OrganizationSourcesPanelProps) {
  const [sources, setSources] = useState<ScraperSource[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [message, setMessage] = useState<string | null>(null)
  const [account, setAccount] = useState('')
  const [busy, setBusy] = useState(false)

  const load = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const loaded = await listSources(organizationId)
      setSources(loaded)
    } catch (err) {
      setError(apiErrorMessage(err, 'Не вдалося завантажити джерела Instagram'))
    } finally {
      setLoading(false)
    }
  }, [organizationId])

  useEffect(() => {
    void load()
  }, [load])

  async function onAdd(e: FormEvent) {
    e.preventDefault()
    const trimmed = account.trim()
    if (!trimmed) return
    setBusy(true)
    setError(null)
    setMessage(null)
    try {
      const created = await addSource(organizationId, { account: trimmed })
      setAccount('')
      setSources((prev) => [...prev, created])
      setMessage(`Джерело @${created.handle} підключено`)
    } catch (err) {
      setError(apiErrorMessage(err, 'Не вдалося підключити джерело'))
    } finally {
      setBusy(false)
    }
  }

  async function onToggle(source: ScraperSource) {
    setBusy(true)
    setError(null)
    setMessage(null)
    try {
      const updated = await updateSource(organizationId, source.id, {
        enabled: !source.enabled,
      })
      setSources((prev) =>
        prev.map((item) => (item.id === updated.id ? updated : item)),
      )
      setMessage(
        updated.enabled
          ? `Джерело @${updated.handle} увімкнено`
          : `Джерело @${updated.handle} вимкнено`,
      )
    } catch (err) {
      setError(apiErrorMessage(err, 'Не вдалося оновити стан джерела'))
    } finally {
      setBusy(false)
    }
  }

  async function onDelete(source: ScraperSource) {
    if (
      !window.confirm(
        `Видалити джерело @${source.handle}? Зібрані раніше події залишаться.`,
      )
    ) {
      return
    }
    setBusy(true)
    setError(null)
    setMessage(null)
    try {
      await deleteSource(organizationId, source.id)
      setSources((prev) => prev.filter((item) => item.id !== source.id))
      setMessage(`Джерело @${source.handle} видалено`)
    } catch (err) {
      setError(apiErrorMessage(err, 'Не вдалося видалити джерело'))
    } finally {
      setBusy(false)
    }
  }

  return (
    <section className="panel-media-card" style={{ marginTop: '1.5rem' }}>
      <h3 className="panel-row__title">Джерела Instagram</h3>
      <p className="panel-hint" style={{ marginBottom: '0.75rem' }}>
        Скрейпер що дві години збирає анонси подій із підключених акаунтів.
      </p>

      {message ? <p className="panel-ok">{message}</p> : null}
      {error ? <p className="panel-error">{error}</p> : null}

      {loading ? (
        <p className="panel-hint">Завантаження…</p>
      ) : sources.length === 0 ? (
        <p className="panel-hint">
          Джерел ще немає — підключіть Instagram-акаунт нижче.
        </p>
      ) : (
        <ul className="panel-list">
          {sources.map((source) => (
            <li className="panel-row" key={source.id}>
              <div className="panel-row__main">
                <p className="panel-row__title">
                  <a
                    href={source.url}
                    target="_blank"
                    rel="noreferrer"
                    style={{ color: 'inherit' }}
                  >
                    @{source.handle}
                  </a>{' '}
                  <span className="panel-badge">
                    {source.enabled ? 'Активне' : 'Вимкнене'}
                  </span>
                </p>
                <p className="panel-row__meta">{formatRunStatus(source)}</p>
                {source.lastRunStatus === 'FAILED' && source.lastError ? (
                  <p className="panel-error" style={{ marginTop: '0.25rem', marginBottom: 0 }}>
                    {source.lastError}
                  </p>
                ) : null}
              </div>
              <div className="panel-row__actions">
                <button
                  type="button"
                  className="orgs-btn"
                  disabled={busy}
                  onClick={() => void onToggle(source)}
                >
                  {source.enabled ? 'Вимкнути' : 'Увімкнути'}
                </button>
                <button
                  type="button"
                  className="orgs-btn"
                  disabled={busy}
                  onClick={() => void onDelete(source)}
                >
                  Видалити
                </button>
              </div>
            </li>
          ))}
        </ul>
      )}

      {isArchived ? (
        <p className="panel-hint" style={{ marginTop: '0.75rem' }}>
          Організація в архіві — підключення нових джерел недоступне.
        </p>
      ) : (
        <form
          className="panel-form"
          style={{ marginTop: '1rem', marginBottom: 0 }}
          onSubmit={(e) => void onAdd(e)}
        >
          <div className="panel-field">
            <label htmlFor="add-instagram-source">
              Підключити Instagram-акаунт
            </label>
            <input
              id="add-instagram-source"
              type="text"
              value={account}
              onChange={(e) => setAccount(e.target.value)}
              placeholder="@ukma.debate або https://www.instagram.com/ukma.debate/"
              maxLength={300}
              required
              disabled={busy}
            />
          </div>
          <div className="panel-actions">
            <button type="submit" className="orgs-btn" disabled={busy}>
              {busy ? 'Підключення…' : 'Підключити'}
            </button>
          </div>
        </form>
      )}
    </section>
  )
}

export default OrganizationSourcesPanel
