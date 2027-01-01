import { render } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { vi } from 'vitest'
import { App } from '../App'
import { AuthProvider } from '../auth/AuthProvider'
import { createMockApi, type MockOptions, type MockRequest } from '../mock/mockApi'
import { createMockAuthClient, MOCK_USER_KEY } from '../mock/mockAuth'

/** Remplace fetch par le faux catalogue. `calls` garde les requêtes vues. */
export function stubApi(options: MockOptions = {}) {
  const handle = createMockApi(options)
  const calls: MockRequest[] = []
  vi.stubGlobal('fetch', async (url: string, init: RequestInit = {}) => {
    const request: MockRequest = {
      method: init.method ?? 'GET',
      url,
      token: (init.headers as Record<string, string> | undefined)?.Authorization?.replace('Bearer ', ''),
      body: init.body as MockRequest['body'],
    }
    calls.push(request)
    const response = await handle(request)
    return new Response(typeof response.body === 'string' ? response.body : 'image', {
      status: response.status,
      headers: { 'Content-Type': response.type },
    })
  })
  return calls
}

/** Le site entier ouvert à cette adresse, avec le compte donné (aucun : visiteur). */
export function renderApp(path: string, { as, ...options }: MockOptions & { as?: string } = {}) {
  if (as) sessionStorage.setItem(MOCK_USER_KEY, as)
  const calls = stubApi(options)
  const client = createMockAuthClient()
  render(
    <AuthProvider client={client}>
      <MemoryRouter initialEntries={[path]}>
        <App />
      </MemoryRouter>
    </AuthProvider>,
  )
  return { calls, user: userEvent.setup({ applyAccept: false }), client }
}
