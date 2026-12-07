import { useEffect, useState } from 'react'
import { Link, Navigate } from 'react-router-dom'
import { listEvents } from '../../api/events'
import { listOrganizations } from '../../api/organizations'
import { useAuth } from '../../auth/AuthContext'

function AdminHomePage() {
  const { isGlobalAdmin, headOf } = useAuth()
  const [orgCount, setOrgCount] = useState<number | null>(null)
  const [eventCount, setEventCount] = useState<number | null>(null)

  useEffect(() => {
    if (!isGlobalAdmin) return
    let cancelled = false
    async function load() {
      try {
        const [orgs, events] = await Promise.all([
          listOrganizations({ limit: 1, offset: 0 }),
          listEvents({ limit: 1, offset: 0 }),
        ])
        if (!cancelled) {
          setOrgCount(orgs.pagination.total)
          setEventCount(events.pagination.total)
        }
      } catch {
        if (!cancelled) {
          setOrgCount(null)
          setEventCount(null)
        }
      }
    }
    void load()
    return () => {
      cancelled = true
    }
  }, [isGlobalAdmin])

  if (!isGlobalAdmin) {
    if (headOf.length === 1) {
      return <Navigate to={`/admin/organizations/${headOf[0]}`} replace />
    }
    if (headOf.length > 1) {
      return <Navigate to="/admin/organizations" replace />
    }
    return <Navigate to="/" replace />
  }

  return (
    <section>
      <div className="panel-stats">
        <div className="panel-stat">
          <span className="panel-stat__value">
            {orgCount === null ? '—' : orgCount}
          </span>
          <span className="panel-stat__label">організацій</span>
        </div>
        <div className="panel-stat">
          <span className="panel-stat__value">
            {eventCount === null ? '—' : eventCount}
          </span>
          <span className="panel-stat__label">подій (публічних)</span>
        </div>
      </div>

      <ul className="panel-list">
        <li>
          <div className="panel-row">
            <div className="panel-row__main">
              <h2 className="panel-row__title">Організації</h2>
              <p className="panel-row__meta">
                Створення, редагування, логотип, кабінет подій
              </p>
            </div>
            <div className="panel-row__actions">
              <Link className="orgs-btn" to="/admin/organizations">
                Керувати
              </Link>
            </div>
          </div>
        </li>
        <li>
          <div className="panel-row">
            <div className="panel-row__main">
              <h2 className="panel-row__title">Усі події</h2>
              <p className="panel-row__meta">
                Огляд опублікованих подій і швидкий перехід до кабінету
              </p>
            </div>
            <div className="panel-row__actions">
              <Link className="orgs-btn" to="/admin/events">
                Відкрити
              </Link>
            </div>
          </div>
        </li>
        <li>
          <div className="panel-row">
            <div className="panel-row__main">
              <h2 className="panel-row__title">Модерація</h2>
              <p className="panel-row__meta">
                Скарги на оголошення й відгуки, блокування, заборонені слова
              </p>
            </div>
            <div className="panel-row__actions">
              <Link className="orgs-btn" to="/admin/moderation">
                Відкрити
              </Link>
            </div>
          </div>
        </li>
        <li>
          <div className="panel-row">
            <div className="panel-row__main">
              <h2 className="panel-row__title">Публічний сайт</h2>
              <p className="panel-row__meta">Перевірити, як бачать гості</p>
            </div>
            <div className="panel-row__actions">
              <Link className="orgs-btn" to="/">
                Головна
              </Link>
              <Link className="orgs-btn" to="/organizations">
                Організації
              </Link>
            </div>
          </div>
        </li>
      </ul>
    </section>
  )
}

export default AdminHomePage
