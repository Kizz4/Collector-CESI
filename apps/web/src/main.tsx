import '@fontsource/fraunces/latin-600.css'
import '@fontsource/fraunces/latin-700.css'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router'
import { App } from './App'
import { AuthProvider } from './auth/AuthProvider'
import { createAuthClient } from './auth/oidc'
import './styles.css'

async function start() {
  // Les deux conditions sont connues au build : le compte simulé disparaît de la version de production.
  const client =
    import.meta.env.DEV && import.meta.env.MODE === 'mock'
      ? (await import('./mock/mockAuth')).createMockAuthClient()
      : createAuthClient()

  createRoot(document.getElementById('root')!).render(
    <StrictMode>
      <BrowserRouter>
        <AuthProvider client={client}>
          <App />
        </AuthProvider>
      </BrowserRouter>
    </StrictMode>,
  )
}

void start()
