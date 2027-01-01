// Données inventées pour le développement et les tests. Les images sont dessinées ici : aucune image protégée.
import type { components } from '../api/generated/catalog'

type Schemas = components['schemas']

export interface MockArticle {
  id: string
  seller: string
  title: string
  description: string
  categoryCode: string
  price: number
  shippingCost: number
  status: Schemas['ArticleStatus']
  revision: number
  reasons: Schemas['ReasonCode'][]
  reviewComment?: string
  submittedAt: string
  publishedAt?: string
  photos: { id: string; content: string | Blob; type: string }[]
}

export const CATEGORIES: (Schemas['Category'] & { ceiling: number })[] = [
  { code: 'SNEAKERS', label: 'Baskets', ceiling: 800 },
  { code: 'VIDEOTAPE', label: 'Cassettes vidéo', ceiling: 150 },
  { code: 'FIGURINE', label: 'Figurines', ceiling: 500 },
  { code: 'POSTER', label: 'Posters', ceiling: 300 },
]

export const MOCK_ACCOUNTS: Record<string, string[]> = {
  camille: ['BUYER', 'SELLER'],
  lou: ['SELLER'],
  sacha: ['BUYER'],
  'admin-collector': ['ADMIN'],
}

/** Un jeton non signé, de la forme de ceux de Keycloak : le site y lit les rôles, le faux serveur le nom. */
export function mockToken(username: string): string {
  const claims = { preferred_username: username, realm_access: { roles: MOCK_ACCOUNTS[username] ?? [] } }
  return `simule.${btoa(JSON.stringify(claims))}.sans-signature`
}

const DRAWINGS: Record<string, string> = {
  FIGURINE:
    '<circle cx="200" cy="105" r="45"/><path d="M150 165h100l20 100h-35v80h-28v-70h-14v70h-28v-80h-35z"/>',
  SNEAKERS:
    '<path d="M60 250V170h60l40 45 120 30q60 12 60 45H60z"/><path fill="none" stroke="#fffcf4" stroke-width="8" d="M60 270h280M165 210l25-18M195 220l25-18"/>',
  POSTER:
    '<path d="M95 45h210v310H95z"/><path fill="#fffcf4" d="M115 65h170v190H115z"/><circle cx="200" cy="160" r="55"/><path stroke="#fffcf4" stroke-width="10" d="M125 290h150M145 320h110"/>',
  VIDEOTAPE:
    '<path d="M50 110h300v180H50z"/><path fill="#fffcf4" d="M80 140h240v70H80z"/><circle cx="135" cy="175" r="22"/><circle cx="265" cy="175" r="22"/><path fill="#fffcf4" d="M120 250h160v18H120z"/>',
}
const GROUNDS = ['#e9dfc9', '#d9e0d2', '#efd9c3', '#d5dde0']
const INKS = ['#a8321a', '#211c16', '#2f5d62', '#6b4c1e']

export function drawing(categoryCode: string, variant: number): string {
  return (
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 400 400">' +
    `<rect width="400" height="400" fill="${GROUNDS[variant % 4]}"/>` +
    `<g fill="${INKS[(variant + 1) % 4]}" transform="rotate(${((variant % 5) - 2) * 3} 200 200)">` +
    `${DRAWINGS[categoryCode] ?? ''}</g></svg>`
  )
}

type Seed = [seller: string, categoryCode: string, price: number, shippingCost: number, title: string]

const ONLINE: Seed[] = [
  ['camille', 'FIGURINE', 80, 6.5, 'Chevalier de l’espace, figurine 1983'],
  ['lou', 'SNEAKERS', 145, 9.9, 'Baskets montantes rouges, pointure 42'],
  ['lou', 'POSTER', 35, 0, 'Affiche de cinéma de quartier, 1978'],
  ['camille', 'VIDEOTAPE', 18, 4, 'Cassette vidéo d’un film d’aventures'],
  ['lou', 'FIGURINE', 42, 5, 'Robot à remontoir en tôle'],
  ['camille', 'POSTER', 60, 7, 'Poster de tournée, sérigraphie deux tons'],
  ['lou', 'VIDEOTAPE', 9.5, 3.5, 'Dessins animés du mercredi, volume 2'],
  ['camille', 'SNEAKERS', 220, 0, 'Baskets de course en daim, jamais portées'],
  ['lou', 'FIGURINE', 15, 3, 'Petit dinosaure articulé'],
  ['camille', 'VIDEOTAPE', 25, 4, 'Coffret de trois cassettes documentaires'],
  ['lou', 'POSTER', 28, 5, 'Carte murale scolaire des volcans'],
  ['camille', 'FIGURINE', 130, 8, 'Pilote de course et sa voiture miniature'],
  ['lou', 'SNEAKERS', 95, 9.9, 'Tennis blanches à bande verte'],
  ['camille', 'POSTER', 44, 6, 'Affiche de fête foraine, tirage ancien'],
]

const DESCRIPTION =
  'Objet gardé dans sa boîte d’origine pendant des années.\nQuelques traces du temps visibles sur les photos, rien de cassé.'

const uuid = (n: number) => `00000000-0000-4000-8000-${String(n).padStart(12, '0')}`

function article(index: number, [seller, categoryCode, price, shippingCost, title]: Seed): MockArticle {
  // Un article par heure en remontant : l'ordre d'affichage est stable.
  const date = new Date(Date.UTC(2026, 11, 20, 12) - index * 3_600_000).toISOString()
  return {
    id: uuid(index + 1),
    seller,
    title,
    description: DESCRIPTION,
    categoryCode,
    price,
    shippingCost,
    status: 'ONLINE',
    revision: 1,
    reasons: [],
    submittedAt: date,
    publishedAt: date,
    photos: [0, 1, 2].map((n) => ({
      id: uuid(1000 + index * 10 + n),
      content: drawing(categoryCode, index + n),
      type: 'image/svg+xml',
    })),
  }
}

export function seedArticles(): MockArticle[] {
  const online = ONLINE.map((seed, index) => article(index, seed))
  const held = (index: number, seed: Seed, changes: Partial<MockArticle>): MockArticle => ({
    ...article(index, seed),
    publishedAt: undefined,
    ...changes,
  })
  return [
    ...online,
    held(20, ['camille', 'VIDEOTAPE', 390, 4, 'Cassette d’un concert, édition limitée'], {
      status: 'NEEDS_REVIEW',
      reasons: ['PRICE_ABOVE_CEILING'],
    }),
    held(21, ['camille', 'FIGURINE', 55, 5, 'Lot de soldats de plomb'], {
      status: 'REJECTED',
      reasons: ['PHONE_FOUND', 'DESCRIPTION_TOO_SHORT'],
      description: 'Appelez au 06 12 34 56 78.',
    }),
    held(22, ['lou', 'POSTER', 450, 0, 'Grande affiche entoilée'], {
      status: 'NEEDS_REVIEW',
      reasons: ['PRICE_ABOVE_CEILING'],
    }),
    held(23, ['camille', 'SNEAKERS', 75, 6, 'Baskets de salle bleues'], {
      status: 'REJECTED',
      reasons: ['PRICE_ABOVE_CEILING'],
      reviewComment: 'Les photos ne montrent pas les semelles.',
    }),
  ]
}
