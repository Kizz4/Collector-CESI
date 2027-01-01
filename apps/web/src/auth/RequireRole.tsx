import { Outlet, useLocation } from 'react-router'
import { Loading, Notice } from '../components/feedback'
import { messages } from '../messages.fr'
import { useAuth, type Role } from './authContext'

export function RequireRole({ need }: { need: Exclude<Role, 'BUYER'> }) {
  const { account, ready, login } = useAuth()
  const { pathname } = useLocation()

  if (!ready) return <Loading label={messages.auth.checking} />
  if (!account) {
    return (
      <Notice title={messages.auth.needed} text={messages.auth.neededText}>
        <button type="button" className="button" onClick={() => void login(pathname)}>
          {messages.nav.login}
        </button>
      </Notice>
    )
  }
  if (!account.roles.includes(need)) {
    return <Notice title={messages.auth.forbidden} text={messages.auth.forbiddenRole[need]} />
  }
  return <Outlet />
}
