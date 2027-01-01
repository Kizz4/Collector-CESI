// Tout est servi à la même origine : aucune adresse à régler, la même image marche partout.
export const config = {
  apiBase: '/api',
  oidcAuthority: `${window.location.origin}/auth/realms/collector`,
  oidcClientId: 'collector-web',
}

export const CALLBACK_PATH = '/connexion/retour'

/** Délai entre deux lectures tant qu'un article est en contrôle. */
export const SCREENING_POLL_MS = 2000
