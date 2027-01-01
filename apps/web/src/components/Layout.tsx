import { useEffect, useRef } from 'react'
import { Link, NavLink, Outlet, useLocation } from 'react-router'
import { useAuth } from '../auth/authContext'
import { messages } from '../messages.fr'

export function Layout() {
  const { account, ready, login, logout } = useAuth()
  const { pathname } = useLocation()
  const main = useRef<HTMLElement>(null)
  const previousPath = useRef(pathname)

  // Après un changement de page, le clavier et le lecteur d'écran repartent du contenu.
  useEffect(() => {
    if (previousPath.current === pathname) return
    previousPath.current = pathname
    main.current?.focus()
  }, [pathname])

  return (
    <>
      <a className="skip-link" href="#content">
        {messages.app.skipLink}
      </a>
      <header className="masthead">
        <div className="wrap masthead-row">
          <Link to="/" className="brand">
            {messages.app.name}
          </Link>
          <nav aria-label={messages.nav.label}>
            <NavLink to="/" end>
              {messages.nav.catalog}
            </NavLink>
            {account?.roles.includes('SELLER') && (
              <>
                <NavLink to="/vendre">{messages.nav.sell}</NavLink>
                <NavLink to="/mes-articles">{messages.nav.mine}</NavLink>
              </>
            )}
            {account?.roles.includes('ADMIN') && <NavLink to="/a-verifier">{messages.nav.review}</NavLink>}
          </nav>
          {ready && (
            <div className="account">
              {account ? (
                <>
                  <span className="account-name">{account.name}</span>
                  <button type="button" className="link-button" onClick={() => void logout()}>
                    {messages.nav.logout}
                  </button>
                </>
              ) : (
                <button type="button" className="link-button" onClick={() => void login(pathname)}>
                  {messages.nav.login}
                </button>
              )}
            </div>
          )}
        </div>
      </header>
      <main id="content" ref={main} tabIndex={-1} className="wrap">
        <Outlet />
      </main>
      <footer className="wrap footer">
        <p>{messages.app.tagline}.</p>
        <p>{messages.app.footer}</p>
      </footer>
    </>
  )
}
