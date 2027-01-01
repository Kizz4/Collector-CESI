import type { User } from 'oidc-client-ts'
import { useEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import { AuthContext, type Account, type AuthContextValue, type Role } from './authContext'
import type { AuthClient } from './oidc'

const ROLES: Role[] = ['BUYER', 'SELLER', 'ADMIN']

/** Les rôles sont dans le jeton d'accès. Lus pour les menus seulement : c'est l'API qui vérifie la signature et protège. */
function readRoles(accessToken: string): Role[] {
  try {
    const payload = accessToken.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')
    const claims = JSON.parse(atob(payload)) as { realm_access?: { roles?: string[] } }
    return ROLES.filter((role) => claims.realm_access?.roles?.includes(role))
  } catch {
    return []
  }
}

function toAccount(user: User | null): Account | null {
  if (!user || user.expired) return null
  return {
    name: user.profile.preferred_username ?? user.profile.sub,
    roles: readRoles(user.access_token),
    accessToken: user.access_token,
  }
}

export function AuthProvider({ client, children }: { client: AuthClient; children: ReactNode }) {
  const [account, setAccount] = useState<Account | null>(null)
  const [ready, setReady] = useState(false)
  // Le code de connexion ne sert qu'une fois, et StrictMode lance les effets deux fois.
  const callback = useRef<Promise<string>>(undefined)

  useEffect(() => {
    let active = true
    // Session illisible (stockage du navigateur bloqué ou abîmé) : on continue sans compte, au lieu d'attendre toujours.
    void client.getUser().catch(() => null).then((user) => {
      if (!active) return
      setAccount(toAccount(user))
      setReady(true)
    })
    const stopLoaded = client.events.addUserLoaded((user) => setAccount(toAccount(user)))
    const stopUnloaded = client.events.addUserUnloaded(() => setAccount(null))
    // Renouvellement impossible (session Keycloak finie) : la personne se reconnecte.
    const stopExpired = client.events.addAccessTokenExpired(() => setAccount(null))
    return () => {
      active = false
      stopLoaded()
      stopUnloaded()
      stopExpired()
    }
  }, [client])

  const value = useMemo<AuthContextValue>(
    () => ({
      account,
      ready,
      login: (returnTo) => client.signinRedirect({ state: { returnTo } }),
      logout: () => client.signoutRedirect(),
      completeLogin: () =>
        (callback.current ??= client
          .signinRedirectCallback()
          .then((user) => (user.state as { returnTo?: string } | undefined)?.returnTo ?? '/')),
    }),
    [account, ready, client],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
