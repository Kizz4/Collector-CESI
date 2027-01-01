// US3. Trancher un cas douteux.
import { expect, test, type Page } from '@playwright/test'
import { call, draft, myArticle, submit, waitForVerdict, type SellerArticle } from '../lib/api.ts'
import { ACCOUNTS } from '../lib/env.ts'
import { openSession, type Session } from '../lib/keycloak.ts'
import { accessToken, entry, signIn } from './site.ts'

let seller: Session

test.beforeAll(async () => {
  seller = await openSession(ACCOUNTS.seller)
})

async function inReview(label: string): Promise<SellerArticle> {
  const created = await submit(await seller.token(), draft(label, { price: 900 }))
  const article = await waitForVerdict(seller, created.id)
  expect(article.status).toBe('NEEDS_REVIEW')
  return article
}

const openReviewList = async (page: Page) => {
  await signIn(page, ACCOUNTS.admin)
  await page.goto('/a-verifier')
}

test('US3.1 l’admin voit uniquement les articles « à vérifier », avec la raison', async ({ page }) => {
  const doubtful = await inReview('a-verifier')
  const online = await submit(await seller.token(), draft('deja-en-ligne'))
  await waitForVerdict(seller, online.id)

  await openReviewList(page)

  await expect(entry(page, doubtful.title)).toContainText('Le prix dépasse le plafond de la catégorie.')
  await expect(entry(page, online.title)).toHaveCount(0)
  const list = await call<SellerArticle[]>('/admin/articles/needs-review', { token: await accessToken(page) })
  expect(list.status).toBe(200)
  expect([...new Set(list.body.map((article) => article.status))]).toEqual(['NEEDS_REVIEW'])
})

test('US3.2 l’admin accepte, ou refuse avec un motif obligatoire', async ({ page }) => {
  const accepted = await inReview('a-accepter')
  const refused = await inReview('a-refuser')
  await openReviewList(page)

  await page.getByRole('button', { name: `Accepter ${accepted.title}` }).click()
  await expect(page.getByRole('status').filter({ hasText: `${accepted.title} est en ligne.` })).toBeVisible()

  await page.getByRole('button', { name: `Refuser ${refused.title}` }).click()
  await expect(entry(page, refused.title).getByRole('alert')).toContainText('obligatoire')
  expect((await myArticle(await seller.token(), refused.id)).status).toBe('NEEDS_REVIEW')

  const motive = 'Les photos ne montrent pas l’état réel.'
  await entry(page, refused.title).getByLabel('Motif du refus').fill(motive)
  await page.getByRole('button', { name: `Refuser ${refused.title}` }).click()
  await expect(page.getByRole('status').filter({ hasText: `${refused.title} est refusé.` })).toBeVisible()

  expect((await call(`/articles/${accepted.id}`)).status).toBe(200)
  expect(await myArticle(await seller.token(), refused.id)).toMatchObject({
    status: 'REJECTED',
    reviewComment: motive,
  })
})

test('US3.3 un vendeur ou un acheteur ne peut ni voir la liste ni trancher', async ({ browser }) => {
  const doubtful = await inReview('intouchable')

  for (const account of [ACCOUNTS.seller, ACCOUNTS.buyer]) {
    const context = await browser.newContext()
    const page = await context.newPage()
    await signIn(page, account)
    await page.goto('/a-verifier')
    await expect(page.getByText('Cette page est réservée à l’administration.')).toBeVisible()

    const token = await accessToken(page)
    expect((await call('/admin/articles/needs-review', { token })).status).toBe(403)
    const decision = await call(`/admin/articles/${doubtful.id}/decision`, {
      method: 'POST',
      token,
      json: { outcome: 'APPROVE' },
    })
    expect(decision.status).toBe(403)
    await context.close()
  }

  expect((await myArticle(await seller.token(), doubtful.id)).status).toBe('NEEDS_REVIEW')
})

test('US3.4 l’admin retire un article en ligne, avec un motif obligatoire', async ({ page }) => {
  const created = await submit(await seller.token(), draft('a-retirer'))
  const online = await waitForVerdict(seller, created.id)
  expect(online.status).toBe('ONLINE')
  await signIn(page, ACCOUNTS.admin)
  await page.goto(`/articles/${online.id}`)

  await page.getByRole('button', { name: 'Retirer de la vente' }).click()
  await expect(page.getByRole('alert')).toContainText('obligatoire')
  expect((await call(`/articles/${online.id}`)).status).toBe(200)

  const motive = 'Objet signalé comme une contrefaçon.'
  await page.getByLabel('Motif du retrait').fill(motive)
  await page.getByRole('button', { name: 'Retirer de la vente' }).click()
  await expect(page.getByRole('status').filter({ hasText: `${online.title} est retiré de la vente.` })).toBeVisible()

  await page.getByRole('link', { name: 'Retour au catalogue' }).click()
  // Le compte affiché dit que la liste est arrivée, même vide.
  await expect(page.getByText(/^\d+ articles?$/)).toBeVisible()
  await expect(page.getByRole('link', { name: online.title })).toHaveCount(0)
  expect((await call(`/articles/${online.id}`)).status).toBe(404)
  expect((await call(online.photoUrls[0])).status).toBe(404)
  expect(await myArticle(await seller.token(), online.id)).toMatchObject({ status: 'REJECTED', reviewComment: motive })
})
