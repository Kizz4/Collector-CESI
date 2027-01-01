import { createContext, useContext } from 'react'

export type Role = 'BUYER' | 'SELLER' | 'ADMIN'

export interface Account {
  name: string
  roles: Role[]
  accessToken: string
}

export interface AuthContextValue {
  account: Account | null
  /** Faux tant que le site ne sait pas encore si quelqu'un est connecté. */
  ready: boolean
  login: (returnTo: string) => Promise<void>
  logout: () => Promise<void>
  /** Termine le retour de Keycloak et rend la page où revenir. */
  completeLogin: () => Promise<string>
}

export const AuthContext = createContext<AuthContextValue | null>(null)

export function useAuth(): AuthContextValue {
  const value = useContext(AuthContext)
  if (!value) throw new Error('useAuth doit être appelé sous <AuthProvider>.')
  return value
}

/** Le compte, dans une page que RequireRole protège : il existe forcément. */
export function useAccount(): Account {
  const { account } = useAuth()
  if (!account) throw new Error('useAccount doit être appelé sous <RequireRole>.')
  return account
}
