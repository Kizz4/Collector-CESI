// Appels à l'API du catalogue (contracts/openapi/catalog-service.v1.yaml). fetch de Node, et non
// celui de Playwright : ses journaux d'échec recopient les en-têtes, jeton compris.
import { env, letters, pause } from './env.ts'
import { png } from './png.ts'

const ATTEMPTS = 5

export type Status = 'PENDING_SCREENING' | 'ONLINE' | 'REJECTED' | 'NEEDS_REVIEW'

export interface SellerArticle {
  id: string
  title: string
  status: Status
  revision: number
  reasons: string[]
  reviewComment?: string
  photoUrls: string[]
}

export interface Draft {
  title: string
  description: string
  categoryCode: string
  price: number
  shippingCost: number
}

export interface Photo {
  name: string
  mimeType: string
  buffer: Buffer
}

export interface Answer<T> {
  status: number
  body: T
}

interface CallOptions {
  method?: string
  token?: string
  json?: unknown
  form?: FormData
  timeoutMs?: number
}

/** `path` part de l'API (« /articles ») ; l'entrée limite les écritures, d'où les reprises sur 429. */
export async function call<T = unknown>(path: string, options: CallOptions = {}): Promise<Answer<T>> {
  const { method = 'GET', token, json, form, timeoutMs = 30_000 } = options
  const url = `${env.publicUrl}${path.startsWith('/api/') ? '' : '/api'}${path}`
  for (let attempt = 1; ; attempt++) {
    const response = await fetch(url, {
      method,
      signal: AbortSignal.timeout(timeoutMs),
      headers: {
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
        ...(json === undefined ? {} : { 'Content-Type': 'application/json' }),
      },
      body: json === undefined ? form : JSON.stringify(json),
    })
    if (response.status === 429 && attempt < ATTEMPTS) {
      await pause(1000)
      continue
    }
    const text = await response.text()
    const isJson = /json/.test(response.headers.get('content-type') ?? '')
    return { status: response.status, body: (isJson ? JSON.parse(text) : undefined) as T }
  }
}

export function articleForm(draft: Partial<Draft>, photos: Photo[]): FormData {
  const form = new FormData()
  form.append('article', new Blob([JSON.stringify(draft)], { type: 'application/json' }))
  for (const photo of photos) {
    form.append('photos', new Blob([new Uint8Array(photo.buffer)], { type: photo.mimeType }), photo.name)
  }
  return form
}

/** Deux petites photos valides, différentes l'une de l'autre. */
export const samplePhotos = (count = 2): Photo[] =>
  Array.from({ length: count }, (_, index) => ({
    name: `photo-${index + 1}.png`,
    mimeType: 'image/png',
    buffer: png(320, 320, index),
  }))

/** Un article qui passe toutes les règles, au titre unique. */
export const draft = (label: string, changes: Partial<Draft> = {}): Draft => ({
  title: `Essai ${label} ${letters()}`,
  description: 'Objet de collection conservé dans sa boîte, quelques traces du temps visibles sur les photos.',
  categoryCode: 'FIGURINE',
  price: 80,
  shippingCost: 6.5,
  ...changes,
})

export async function submit(token: string, article: Draft, photos = samplePhotos()): Promise<SellerArticle> {
  const answer = await call<SellerArticle>('/articles', { method: 'POST', token, form: articleForm(article, photos) })
  if (answer.status !== 201) throw new Error(`Dépôt de « ${article.title} » refusé : statut ${answer.status}`)
  return answer.body
}

export async function myArticle(token: string, id: string): Promise<SellerArticle> {
  const answer = await call<SellerArticle>(`/me/articles/${id}`, { token })
  if (answer.status !== 200) throw new Error(`Lecture de l'article ${id} : statut ${answer.status}`)
  return answer.body
}

/** Attend le verdict du contrôle. `session.token` est relu à chaque fois : un jeton dure 5 minutes. */
export async function waitForVerdict(
  session: { token: () => Promise<string> },
  id: string,
  timeoutMs = 60_000,
): Promise<SellerArticle> {
  const deadline = Date.now() + timeoutMs
  for (;;) {
    const article = await myArticle(await session.token(), id)
    if (article.status !== 'PENDING_SCREENING') return article
    if (Date.now() > deadline) throw new Error(`Article ${id} toujours en contrôle après ${timeoutMs / 1000} s`)
    await pause(500)
  }
}
