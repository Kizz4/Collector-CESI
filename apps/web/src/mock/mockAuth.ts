// Connexion simulée, pour « npm run dev » sans Keycloak : le compte choisi reste dans sessionStorage.
import type { User } from 'oidc-client-ts'
import type { AuthClient } from '../auth/oidc'
import { MOCK_ACCOUNTS, mockToken } from './fixtures'

export const MOCK_USER_KEY = 'collector.mock-user'

function user(name: string): User {
  return { expired: false, access_token: mockToken(name), profile: { sub: name, preferred_username: name } } as User
}

export function createMockAuthClient(): AuthClient {
  const stop = () => () => {}
  return {
    getUser: async () => {
      const name = sessionStorage.getItem(MOCK_USER_KEY)
      return name ? user(name) : null
    },
    signinRedirect: async () => {
      const name = window.prompt(`Compte simulé : ${Object.keys(MOCK_ACCOUNTS).join(', ')}`, 'camille')
      if (!name || !MOCK_ACCOUNTS[name]) return
      sessionStorage.setItem(MOCK_USER_KEY, name)
      window.location.reload()
    },
    signinRedirectCallback: async () => {
      throw new Error('Pas de retour de connexion en mode simulé.')
    },
    signoutRedirect: async () => {
      sessionStorage.removeItem(MOCK_USER_KEY)
      window.location.assign('/')
    },
    events: { addUserLoaded: stop, addUserUnloaded: stop, addAccessTokenExpired: stop } as unknown as AuthClient['events'],
  }
}
