// Faux catalog-service en mémoire, conforme au contrat : tests et « npm run dev » seulement.
import type { components } from '../api/generated/catalog'
import { CATEGORIES, drawing, seedArticles, type MockArticle } from './fixtures'

type Schemas = components['schemas']
type Errors = { field: string; code: string }[]

export interface MockRequest {
  method: string
  /** Chemin et paramètres, par exemple /api/articles?page=1 */
  url: string
  token?: string
  body?: FormData | string | null
}

export interface MockResponse {
  status: number
  type: string
  body: string | Blob
}

export interface MockOptions {
  /** Durée du contrôle simulé. */
  screeningDelayMs?: number
  now?: () => number
  articles?: MockArticle[]
}

const json = (status: number, value: unknown): MockResponse => ({
  status,
  type: status >= 400 ? 'application/problem+json' : 'application/json',
  body: JSON.stringify(value),
})

const problem = (status: number, code?: string, errors?: Errors) =>
  json(status, { title: code ?? 'Erreur', status, code, errors })

function caller(token?: string): { name: string; roles: string[] } | null {
  if (!token) return null
  const claims = JSON.parse(atob(token.split('.')[1]))
  return { name: claims.preferred_username, roles: claims.realm_access.roles }
}

// Les mêmes règles que moderation-service, en plus court.
function screen(article: MockArticle): Schemas['ReasonCode'][] {
  const text = `${article.title} ${article.description}`
  const reasons: Schemas['ReasonCode'][] = []
  if (/[\w.+-]+@[\w-]+\.\w+/.test(text)) reasons.push('EMAIL_FOUND')
  if (/(\+\d{2}|\b0)[1-9]([ .-]?\d{2}){4}\b/.test(text)) reasons.push('PHONE_FOUND')
  if (article.description.trim().length < 50) reasons.push('DESCRIPTION_TOO_SHORT')
  const ceiling = CATEGORIES.find((category) => category.code === article.categoryCode)?.ceiling
  if (ceiling !== undefined && article.price > ceiling) reasons.push('PRICE_ABOVE_CEILING')
  return reasons
}

async function readForm(form: FormData) {
  const part = form.get('article') as Blob
  const text = await new Promise<string>((resolve) => {
    if (typeof part.text === 'function') resolve(part.text())
    else {
      const reader = new FileReader()
      reader.onload = () => resolve(reader.result as string)
      reader.readAsText(part)
    }
  })
  const input = JSON.parse(text) as Partial<Schemas['ArticleInput']>
  const photos = form.getAll('photos') as File[]
  const errors: Errors = []
  const add = (field: string, code: string) => errors.push({ field, code })

  if (!input.title) add('title', 'REQUIRED')
  else if (input.title.length < 3) add('title', 'TOO_SHORT')
  if (!input.description) add('description', 'REQUIRED')
  if (!input.categoryCode) add('categoryCode', 'REQUIRED')
  else if (!CATEGORIES.some((category) => category.code === input.categoryCode)) add('categoryCode', 'UNKNOWN_CATEGORY')
  if (input.price === undefined) add('price', 'REQUIRED')
  else if (input.price <= 0 || input.price > 99999.99) add('price', 'OUT_OF_RANGE')
  if (input.shippingCost === undefined) add('shippingCost', 'REQUIRED')
  else if (input.shippingCost < 0 || input.shippingCost > 99999.99) add('shippingCost', 'OUT_OF_RANGE')
  if (photos.length < 2) add('photos', 'TOO_FEW_PHOTOS')
  if (photos.length > 6) add('photos', 'TOO_MANY_PHOTOS')
  photos.forEach((photo, index) => {
    if (photo.type !== 'image/jpeg' && photo.type !== 'image/png') add(`photos[${index}]`, 'NOT_AN_IMAGE')
    else if (photo.size > 5 * 1024 * 1024) add(`photos[${index}]`, 'FILE_TOO_LARGE')
  })
  return { input: input as Schemas['ArticleInput'], photos, errors }
}

export function createMockApi({ screeningDelayMs = 3000, now = Date.now, articles = seedArticles() }: MockOptions = {}) {
  const category = (code: string) => {
    const { label } = CATEGORIES.find((item) => item.code === code)!
    return { code, label }
  }
  const photoUrl = (article: MockArticle, photoId: string) => `/api/articles/${article.id}/photos/${photoId}`

  const summary = (a: MockArticle): Schemas['ArticleSummary'] => ({
    id: a.id,
    title: a.title,
    category: category(a.categoryCode),
    price: a.price,
    shippingCost: a.shippingCost,
    coverPhotoUrl: photoUrl(a, a.photos[0].id),
    publishedAt: a.publishedAt!,
  })

  const sellerView = (a: MockArticle) => ({
    id: a.id,
    title: a.title,
    description: a.description,
    category: category(a.categoryCode),
    price: a.price,
    shippingCost: a.shippingCost,
    photoUrls: a.photos.map((photo) => photoUrl(a, photo.id)),
    status: a.status,
    revision: a.revision,
    reasons: a.reasons,
    reviewComment: a.reviewComment,
    submittedAt: a.submittedAt,
    publishedAt: a.publishedAt,
    sellerName: a.seller,
  })

  const publish = (a: MockArticle) => {
    a.status = 'ONLINE'
    a.publishedAt = new Date(now()).toISOString()
  }

  /** Refus ou retrait : le même motif exigé. */
  function reject(a: MockArticle, comment = '') {
    if (comment.length < 5) {
      return problem(400, undefined, [{ field: 'comment', code: comment.length === 0 ? 'REQUIRED' : 'TOO_SHORT' }])
    }
    a.status = 'REJECTED'
    a.reviewComment = comment
    a.publishedAt = undefined
    return json(200, sellerView(a))
  }

  function applyScreening() {
    for (const a of articles) {
      if (a.status !== 'PENDING_SCREENING' || now() - Date.parse(a.submittedAt) < screeningDelayMs) continue
      a.reasons = screen(a)
      if (a.reasons.length === 0) publish(a)
      else a.status = a.reasons.some((r) => r !== 'PRICE_ABOVE_CEILING') ? 'REJECTED' : 'NEEDS_REVIEW'
    }
  }

  function save(a: MockArticle, input: Schemas['ArticleInput'], photos: File[]) {
    Object.assign(a, input, {
      status: 'PENDING_SCREENING',
      reasons: [],
      reviewComment: undefined,
      submittedAt: new Date(now()).toISOString(),
      photos: photos.map((photo) => ({ id: crypto.randomUUID(), content: photo, type: photo.type })),
    })
  }

  return async function handle({ method, url, token, body }: MockRequest): Promise<MockResponse> {
    applyScreening()
    const { pathname, searchParams } = new URL(url, 'http://mock')
    const path = pathname.replace(/^\/api/, '')
    const user = caller(token)
    const denied = (role: string) => (!user ? problem(401) : user.roles.includes(role) ? null : problem(403))
    let match: RegExpMatchArray | null

    if (path === '/categories') return json(200, CATEGORIES.map(({ code }) => category(code)))

    if (path === '/articles' && method === 'GET') {
      const wanted = searchParams.get('category')
      const page = Number(searchParams.get('page') ?? 0)
      const size = Number(searchParams.get('size') ?? 12)
      const online = articles
        .filter((a) => a.status === 'ONLINE' && (!wanted || a.categoryCode === wanted))
        .sort((a, b) => b.publishedAt!.localeCompare(a.publishedAt!))
      return json(200, {
        items: online.slice(page * size, (page + 1) * size).map(summary),
        page,
        size,
        totalItems: online.length,
        totalPages: Math.ceil(online.length / size),
      })
    }

    if (path === '/articles' && method === 'POST') {
      const refused = denied('SELLER')
      if (refused) return refused
      const { input, photos, errors } = await readForm(body as FormData)
      if (errors.length > 0) return problem(400, undefined, errors)
      const created = { id: crypto.randomUUID(), seller: user!.name, revision: 1 } as MockArticle
      save(created, input, photos)
      articles.push(created)
      return json(201, sellerView(created))
    }

    if ((match = path.match(/^\/articles\/([^/]+)\/photos\/([^/]+)$/))) {
      const a = articles.find((item) => item.id === match![1])
      const photo = a?.photos.find((item) => item.id === match![2])
      const visible = a && (a.status === 'ONLINE' || a.seller === user?.name || user?.roles.includes('ADMIN'))
      if (!photo || !visible) return problem(404, 'ARTICLE_NOT_FOUND')
      return { status: 200, type: photo.type, body: photo.content || drawing(a.categoryCode, 0) }
    }

    if ((match = path.match(/^\/articles\/([^/]+)$/))) {
      const a = articles.find((item) => item.id === match![1] && item.status === 'ONLINE')
      if (!a) return problem(404, 'ARTICLE_NOT_FOUND')
      return json(200, {
        ...summary(a),
        coverPhotoUrl: undefined,
        description: a.description,
        photoUrls: sellerView(a).photoUrls,
        sellerName: a.seller,
      })
    }

    if (path === '/me/articles') {
      const mine = () =>
        articles.filter((a) => a.seller === user!.name).sort((a, b) => b.submittedAt.localeCompare(a.submittedAt))
      return denied('SELLER') ?? json(200, mine().map(sellerView))
    }

    if ((match = path.match(/^\/me\/articles\/([^/]+)$/))) {
      const refused = denied('SELLER')
      if (refused) return refused
      const a = articles.find((item) => item.id === match![1])
      if (!a) return problem(404, 'ARTICLE_NOT_FOUND')
      if (a.seller !== user!.name) return problem(403, 'NOT_ARTICLE_OWNER')
      if (method === 'GET') return json(200, sellerView(a))
      if (a.status !== 'REJECTED') return problem(409, 'ARTICLE_NOT_REJECTED')
      const { input, photos, errors } = await readForm(body as FormData)
      if (errors.length > 0) return problem(400, undefined, errors)
      a.revision += 1
      save(a, input, photos)
      return json(200, sellerView(a))
    }

    if (path === '/admin/articles/needs-review') {
      const waiting = () =>
        articles.filter((a) => a.status === 'NEEDS_REVIEW').sort((a, b) => a.submittedAt.localeCompare(b.submittedAt))
      return denied('ADMIN') ?? json(200, waiting().map(sellerView))
    }

    if ((match = path.match(/^\/admin\/articles\/([^/]+)\/decision$/))) {
      const refused = denied('ADMIN')
      if (refused) return refused
      const a = articles.find((item) => item.id === match![1])
      if (!a) return problem(404, 'ARTICLE_NOT_FOUND')
      if (a.status !== 'NEEDS_REVIEW') return problem(409, 'ARTICLE_NOT_IN_REVIEW')
      const decision = JSON.parse(body as string) as Schemas['Decision']
      if (decision.outcome === 'APPROVE') publish(a)
      else return reject(a, decision.comment)
      return json(200, sellerView(a))
    }

    if ((match = path.match(/^\/admin\/articles\/([^/]+)\/withdrawal$/))) {
      const refused = denied('ADMIN')
      if (refused) return refused
      const a = articles.find((item) => item.id === match![1])
      if (!a) return problem(404, 'ARTICLE_NOT_FOUND')
      if (a.status !== 'ONLINE') return problem(409, 'ARTICLE_NOT_ONLINE')
      return reject(a, (JSON.parse(body as string) as Schemas['Withdrawal']).comment)
    }

    return problem(404)
  }
}
