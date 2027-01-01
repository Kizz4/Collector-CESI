// US5. Consulter le catalogue, sans compte.
import { expect, test } from '@playwright/test'
import { call, draft, submit, waitForVerdict, type Draft } from '../lib/api.ts'
import { ACCOUNTS } from '../lib/env.ts'
import { openSession, type Session } from '../lib/keycloak.ts'
import { expectLoaded } from './site.ts'

let seller: Session

test.beforeAll(async () => {
  seller = await openSession(ACCOUNTS.seller)
})

async function screened(article: Draft) {
  const created = await submit(await seller.token(), article)
  return waitForVerdict(seller, created.id)
}

interface Page {
  items: { title: string }[]
  totalPages: number
}

async function allOnlineTitles(): Promise<string[]> {
  const titles: string[] = []
  for (let page = 0, total = 1; page < total; page++) {
    const { body } = await call<Page>(`/articles?page=${page}&size=50`)
    titles.push(...body.items.map((item) => item.title))
    total = body.totalPages
  }
  return titles
}

test('US5.1 un visiteur voit seulement les articles « en ligne »', async ({ page }) => {
  const online = await screened(draft('vitrine'))
  const rejected = await screened(draft('vitrine-refuse', { description: 'Trop court.' }))
  const doubtful = await screened(draft('vitrine-a-verifier', { price: 900 }))

  await page.goto('/')
  await page.getByRole('navigation', { name: 'Filtrer par catégorie' }).getByRole('link', { name: 'Figurines' }).click()

  await expect(page.getByRole('heading', { name: online.title })).toBeVisible()
  await expect(page.getByRole('heading', { name: rejected.title })).toHaveCount(0)
  await expect(page.getByRole('heading', { name: doubtful.title })).toHaveCount(0)
  const titles = await allOnlineTitles()
  expect(titles).toContain(online.title)
  expect(titles).not.toContain(rejected.title)
  expect(titles).not.toContain(doubtful.title)
})

test('US5.2 un visiteur ouvre un article : photos, description, prix et frais de port', async ({ page }) => {
  const article = draft('fiche')
  await screened(article)

  await page.goto('/')
  await page.getByRole('link', { name: article.title }).click()

  await expect(page.getByRole('heading', { name: article.title })).toBeVisible()
  await expect(page.getByText(article.description)).toBeVisible()
  await expect(page.getByText(/^80,00\s€$/)).toBeVisible()
  await expect(page.getByText(/^6,50\s€$/)).toBeVisible()
  await expectLoaded(page.getByRole('img', { name: `${article.title}, photo 1` }))
  await page.getByRole('button', { name: 'Afficher la photo 2' }).click()
  await expectLoaded(page.getByRole('img', { name: `${article.title}, photo 2` }))
})

test('US5.3 l’adresse d’un article qui n’est pas en ligne répond « introuvable »', async ({ page }) => {
  const rejected = await screened(draft('cache-refuse', { description: 'Trop court.' }))
  const doubtful = await screened(draft('cache-a-verifier', { price: 900 }))

  for (const article of [rejected, doubtful]) {
    expect((await call(`/articles/${article.id}`)).status).toBe(404)
    expect((await call(article.photoUrls[0])).status).toBe(404)
    await page.goto(`/articles/${article.id}`)
    await expect(page.getByRole('heading', { name: 'Article introuvable' })).toBeVisible()
  }
})
