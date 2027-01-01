// US2. Contrôler automatiquement un article.
import { expect, test } from '@playwright/test'
import { call, draft, submit, waitForVerdict, type Draft } from '../lib/api.ts'
import { ACCOUNTS } from '../lib/env.ts'
import { openSession, type Session } from '../lib/keycloak.ts'

let seller: Session

test.beforeAll(async () => {
  seller = await openSession(ACCOUNTS.seller)
})

async function screened(article: Draft) {
  const created = await submit(await seller.token(), article)
  return waitForVerdict(seller, created.id)
}

test('US2.1 un email ou un téléphone dans le titre ou la description fait refuser l’article', async () => {
  const email = await screened(
    draft('email', {
      description: 'Figurine en très bon état, écrivez-moi à collectionneur@example.com pour les détails.',
    }),
  )
  const phone = await screened(draft('telephone', { title: `${draft('telephone').title} 06 12 34 56 78` }))

  expect(email).toMatchObject({ status: 'REJECTED', reasons: ['EMAIL_FOUND'] })
  expect(phone).toMatchObject({ status: 'REJECTED', reasons: ['PHONE_FOUND'] })
})

test('US2.2 une description de moins de 50 caractères fait refuser l’article', async () => {
  const article = await screened(draft('description-courte', { description: 'x'.repeat(49) }))

  expect(article).toMatchObject({ status: 'REJECTED', reasons: ['DESCRIPTION_TOO_SHORT'] })
})

test('US2.3 un prix au-dessus du plafond, seul défaut, met l’article « à vérifier »', async () => {
  // Plafond des figurines : 500 € (backlog, règles de contrôle).
  const article = await screened(draft('prix-haut', { price: 500.01 }))

  expect(article).toMatchObject({ status: 'NEEDS_REVIEW', reasons: ['PRICE_ABOVE_CEILING'] })
})

test('US2.4 un article conforme passe « en ligne » sans action humaine', async () => {
  // Les deux bornes : 50 caractères, et le prix du plafond lui-même.
  const article = await screened(draft('conforme', { description: 'x'.repeat(50), price: 500 }))

  expect(article).toMatchObject({ status: 'ONLINE', reasons: [] })
  expect((await call(`/articles/${article.id}`)).status).toBe(200)
})
