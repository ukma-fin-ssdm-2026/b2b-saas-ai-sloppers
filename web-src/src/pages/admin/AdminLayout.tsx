import { NavLink, Outlet } from 'react-router-dom'
import { useAuth } from '../../auth/AuthContext'
import '../OrganizationsPage.css'
import '../panel.css'

function AdminLayout() {
  const { isGlobalAdmin, headOf } = useAuth()
  const singleOrgId = !isGlobalAdmin && headOf.length === 1 ? headOf[0] : null

  return (
    <main className="panel-page">
      <div className="panel-page__inner panel-page__inner--wide">
        <p className="panel-page__eyebrow">
          {isGlobalAdmin ? 'Адмін' : 'Кабінет голови'}
        </p>
        <h1 className="panel-page__title">Панель керування</h1>
        <p className="panel-banner">
          {isGlobalAdmin
            ? 'Створюй організації, призначай голів і модеруй дошку оголошень.'
            : 'Керуй подіями й джерелами своєї організації.'}
        </p>
        <nav className="panel-nav" aria-label="Адмін навігація">
          {isGlobalAdmin ? (
            <>
              <NavLink to="/admin" end>
                Огляд
              </NavLink>
              <NavLink to="/admin/organizations">Організації</NavLink>
              <NavLink to="/admin/events">Усі події</NavLink>
              <NavLink to="/admin/moderation">Модерація</NavLink>
            </>
          ) : singleOrgId ? (
            <>
              <NavLink to={`/admin/organizations/${singleOrgId}`} end>
                Моя організація
              </NavLink>
              <NavLink to={`/admin/organizations/${singleOrgId}/events`}>
                Події
              </NavLink>
            </>
          ) : (
            <NavLink to="/admin/organizations">Організації</NavLink>
          )}
          <NavLink to="/">Сайт →</NavLink>
        </nav>
        <Outlet />
      </div>
    </main>
  )
}

export default AdminLayout
