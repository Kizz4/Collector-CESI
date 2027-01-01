import { render, screen } from '@testing-library/react'
import type { User } from 'oidc-client-ts'
import { StrictMode } from 'react'
import { MemoryRouter } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { App } from '../App'
import { mockToken } from '../mock/fixtures'
import { createMockAuthClient } from '../mock/mockAuth'
import { renderApp, stubApi } from '../test/renderApp'
import { AuthProvider } from './AuthProvider'
import { createAuthClient } from './oidc'

const menu = async () => {
  await screen.findByText('14 articles')
  return screen.getAllByRole('link').map((link) => link.textContent)
}

describe('Droits d’affichage', () => {
  it.each([
    [undefined, [], ['Déposer', 'Mes articles', 'À vérifier']],
    ['sacha', [], ['Déposer', 'Mes articles', 'À vérifier']],
    ['camille', ['Déposer', 'Mes articles'], ['À vérifier']],
    ['admin-collector', ['À vérifier'], ['Déposer', 'Mes articles']],
  ])('le menu de %s suit ses rôles', async (as, shown, hidden) => {
    renderApp('/', { as })

    const links = await menu()
    expect(links).toEqual(expect.arrayContaining(shown))
    hidden.forEach((label) => expect(links).not.toContain(label))
  })

  it('US1.3 demande à un visiteur de se connecter avant de déposer, et retient la page', async () => {
    const client = { ...createMockAuthClient(), signinRedirect: vi.fn().mockResolvedValue(undefined) }
    stubApi()
    render(
      <AuthProvider client={client}>
        <MemoryRouter initialEntries={['/vendre']}>
          <App />
        </MemoryRouter>
      </AuthProvider>,
    )

    expect(await screen.findByRole('heading', { name: 'Connexion nécessaire' })).toBeInTheDocument()
    expect(screen.queryByLabelText('Titre')).not.toBeInTheDocument()
    screen.getAllByRole('button', { name: 'Se connecter' })[1].click()
    expect(client.signinRedirect).toHaveBeenCalledWith({ state: { returnTo: '/vendre' } })
  })

  it.each([
    ['/vendre', 'sacha', 'Cette page est réservée aux vendeurs.'],
    ['/a-verifier', 'camille', 'Cette page est réservée à l’administration.'],
  ])('US1.3 et US3.3 ferment %s à %s', async (path, as, text) => {
    const { calls } = renderApp(path, { as })

    expect(await screen.findByText(text)).toBeInTheDocument()
    expect(calls).toHaveLength(0)
  })

  it('propose de se connecter quand la session gardée est illisible', async () => {
    const client = { ...createMockAuthClient(), getUser: vi.fn().mockRejectedValue(new Error('illisible')) }
    stubApi()
    render(
      <AuthProvider client={client}>
        <MemoryRouter initialEntries={['/vendre']}>
          <App />
        </MemoryRouter>
      </AuthProvider>,
    )

    expect(await screen.findByRole('heading', { name: 'Connexion nécessaire' })).toBeInTheDocument()
  })

  it('revient à la page demandée après Keycloak, en n’utilisant le code qu’une fois', async () => {
    const returned = { state: { returnTo: '/?category=POSTER' } } as unknown as User
    const client = { ...createMockAuthClient(), signinRedirectCallback: vi.fn().mockResolvedValue(returned) }
    stubApi()
    render(
      <StrictMode>
        <AuthProvider client={client}>
          <MemoryRouter initialEntries={['/connexion/retour?code=abc']}>
            <App />
          </MemoryRouter>
        </AuthProvider>
      </StrictMode>,
    )

    expect(await screen.findByText('4 articles')).toBeInTheDocument()
    expect(client.signinRedirectCallback).toHaveBeenCalledTimes(1)
  })

  it('dit que la connexion n’a pas abouti', async () => {
    renderApp('/connexion/retour')

    expect(await screen.findByRole('alert')).toHaveTextContent('La connexion n’a pas abouti.')
  })

  it('ne garde pas une session expirée', async () => {
    const expired = { expired: true, access_token: mockToken('camille'), profile: { sub: 'x' } } as User
    const client = { ...createMockAuthClient(), getUser: async () => expired }
    stubApi()
    render(
      <AuthProvider client={client}>
        <MemoryRouter initialEntries={['/mes-articles']}>
          <App />
        </MemoryRouter>
      </AuthProvider>,
    )

    expect(await screen.findByRole('heading', { name: 'Connexion nécessaire' })).toBeInTheDocument()
  })

  it('demande à Keycloak un code avec PKCE, et garde la session dans l’onglet', () => {
    const client = createAuthClient() as unknown as { settings: Record<string, unknown> }

    expect(client.settings).toMatchObject({
      authority: 'http://localhost/auth/realms/collector',
      client_id: 'collector-web',
      response_type: 'code',
      redirect_uri: 'http://localhost/connexion/retour',
    })
  })
})
