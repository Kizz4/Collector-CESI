import { UserManager, WebStorageStateStore } from 'oidc-client-ts'
import { CALLBACK_PATH, config } from '../config'

/** Ce que le site demande à oidc-client-ts ; les tests et le mode simulé le remplacent. */
export type AuthClient = Pick<
  UserManager,
  'getUser' | 'signinRedirect' | 'signinRedirectCallback' | 'signoutRedirect' | 'events'
>

export function createAuthClient(): AuthClient {
  return new UserManager({
    authority: config.oidcAuthority,
    client_id: config.oidcClientId,
    redirect_uri: `${window.location.origin}${CALLBACK_PATH}`,
    post_logout_redirect_uri: `${window.location.origin}/`,
    // Code d'autorisation avec PKCE (S256), le défaut de la bibliothèque.
    response_type: 'code',
    scope: 'openid profile',
    userStore: new WebStorageStateStore({ store: window.sessionStorage }),
  })
}
