import { config } from '../config'
import { messages } from '../messages.fr'
import type { components } from './generated/catalog'

type ValidationProblem = components['schemas']['ValidationProblem']
export type FieldError = ValidationProblem['errors'][number]

export class ApiError extends Error {
  readonly status: number
  readonly fieldErrors: FieldError[]

  constructor(status: number, code?: string, fieldErrors: FieldError[] = []) {
    super(messages.problem(status, code))
    this.status = status
    this.fieldErrors = fieldErrors
  }
}

export interface RequestOptions {
  token?: string
  method?: string
  body?: BodyInit
  headers?: Record<string, string>
}

/** `path` part de la racine de l'API, ou de la racine du site quand l'API l'a rendu ainsi (adresse de photo). */
export async function send(path: string, { token, headers, ...init }: RequestOptions = {}): Promise<Response> {
  const url = path.startsWith(`${config.apiBase}/`) ? path : `${config.apiBase}${path}`
  const response = await fetch(url, {
    ...init,
    headers: { ...headers, ...(token ? { Authorization: `Bearer ${token}` } : {}) },
  }).catch(() => {
    throw new ApiError(0)
  })
  if (!response.ok) {
    // Une erreur de la passerelle (413, 429) n'a pas forcément de corps JSON.
    const problem = (await response.json().catch(() => ({}))) as Partial<ValidationProblem>
    throw new ApiError(response.status, problem.code, problem.errors)
  }
  return response
}

export async function request<T>(path: string, options?: RequestOptions): Promise<T> {
  return (await send(path, options)).json() as Promise<T>
}
