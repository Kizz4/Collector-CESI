// Connexion sans navigateur, par le même chemin que le site : la page de connexion de Keycloak, puis
// l'échange du code avec PKCE. Le realm refuse la connexion directe par mot de passe.
import { createHash, randomBytes } from 'node:crypto'
import { env, pause } from './env.ts'

const CLIENT_ID = 'collector-web'
const CALLBACK_PATH = '/connexion/retour'
const RENEW_BEFORE_MS = 60_000
const ATTEMPTS = 5

export interface Session {
  /** Jeton d'accès encore valable, renouvelé au besoin. */
  token: () => Promise<string>
}

interface Tokens {
  access_token: string
  refresh_token: string
  expires_in: number
}

const endpoint = (name: string) => `${env.publicUrl}/auth/realms/collector/protocol/openid-connect/${name}`

/** L'entrée limite le débit des pages de connexion : attendre puis réessayer. */
async function patiently(send: () => Promise<Response>): Promise<Response> {
  let response = await send()
  for (let attempt = 1; response.status === 429 && attempt < ATTEMPTS; attempt++) {
    await pause(1000)
    response = await send()
  }
  return response
}

async function askTokens(form: Record<string, string>): Promise<Tokens> {
  const response = await patiently(() =>
    fetch(endpoint('token'), { method: 'POST', body: new URLSearchParams({ client_id: CLIENT_ID, ...form }) }),
  )
  if (!response.ok) throw new Error(`Keycloak, jeton refusé : statut ${response.status}`)
  return (await response.json()) as Tokens
}

async function logIn(username: string): Promise<Tokens> {
  const verifier = randomBytes(48).toString('base64url')
  const redirectUri = `${env.publicUrl}${CALLBACK_PATH}`
  const query = new URLSearchParams({
    client_id: CLIENT_ID,
    response_type: 'code',
    scope: 'openid profile',
    redirect_uri: redirectUri,
    code_challenge: createHash('sha256').update(verifier).digest('base64url'),
    code_challenge_method: 'S256',
  })
  const page = await patiently(() => fetch(`${endpoint('auth')}?${query}`, { redirect: 'manual' }))
  const action = /<form[^>]*\saction="([^"]+)"/.exec(await page.text())?.[1]
  if (!action) throw new Error(`Keycloak, page de connexion sans formulaire : statut ${page.status}`)
  const cookie = page.headers
    .getSetCookie()
    .map((line) => line.split(';')[0])
    .join('; ')
  const answer = await patiently(() =>
    fetch(action.replaceAll('&amp;', '&'), {
      method: 'POST',
      redirect: 'manual',
      headers: { Cookie: cookie },
      body: new URLSearchParams({ username, password: env.passwordOf(username) }),
    }),
  )
  const location = answer.headers.get('location')
  const code = location && new URL(location).searchParams.get('code')
  // Un mauvais mot de passe ramène la page de connexion, avec un 200.
  if (!code) throw new Error(`Keycloak, connexion de ${username} refusée : statut ${answer.status}`)
  return askTokens({ grant_type: 'authorization_code', code, redirect_uri: redirectUri, code_verifier: verifier })
}

export async function openSession(username: string): Promise<Session> {
  let tokens = await logIn(username)
  let receivedAt = Date.now()
  return {
    async token() {
      if (Date.now() > receivedAt + tokens.expires_in * 1000 - RENEW_BEFORE_MS) {
        tokens = await askTokens({ grant_type: 'refresh_token', refresh_token: tokens.refresh_token })
        receivedAt = Date.now()
      }
      return tokens.access_token
    },
  }
}
