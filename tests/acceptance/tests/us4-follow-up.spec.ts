// US4. Suivre et corriger ses articles.
import { expect, test } from '@playwright/test'
import { articleForm, call, draft, myArticle, samplePhotos, submit, waitForVerdict } from '../lib/api.ts'
import { ACCOUNTS } from '../lib/env.ts'
import { openSession, type Session } from '../lib/keycloak.ts'
import { accessToken, entry, sendForm, signIn } from './site.ts'

let seller: Session

test.beforeAll(async () => {
  seller = await openSession(ACCOUNTS.seller)
})

const SHORT = 'Trop court.'

async function screened(session: Session, article: ReturnType<typeof draft>) {
  const created = await submit(await session.token(), article)
  return waitForVerdict(session, created.id)
}

test('US4.1 le vendeur voit ses articles, leur état et le motif d’un refus', async ({ page }) => {
  const online = await screened(seller, draft('suivi-en-ligne'))
  const rejected = await screened(seller, draft('suivi-refuse', { description: SHORT }))

  await signIn(page, ACCOUNTS.seller)
  await page.goto('/mes-articles')

  await expect(entry(page, online.title)).toContainText('En ligne')
  await expect(entry(page, rejected.title)).toContainText('Refusé')
  await expect(entry(page, rejected.title)).toContainText('La description fait moins de 50 caractères.')
})

test('US4.2 un article refusé et corrigé repasse « en contrôle »', async ({ page }) => {
  const rejected = await screened(seller, draft('a-corriger', { description: SHORT }))
  await signIn(page, ACCOUNTS.seller)
  await page.goto('/mes-articles')

  await entry(page, rejected.title).getByRole('link', { name: 'Corriger' }).click()
  await page
    .getByLabel('Description', { exact: true })
    .fill('Description complétée : objet conservé dans sa boîte, quelques traces du temps visibles.')
  await page.locator('input[type=file]').setInputFiles(samplePhotos())
  const response = await sendForm(page, 'Renvoyer au contrôle')

  expect(response.status()).toBe(200)
  expect(await response.json()).toMatchObject({ status: 'PENDING_SCREENING', revision: 2, reasons: [] })
  expect((await waitForVerdict(seller, rejected.id)).status).toBe('ONLINE')
})

test('US4.3 un vendeur ne peut ni suivre ni modifier l’article d’un autre', async ({ page }) => {
  const other = await openSession(ACCOUNTS.otherSeller)
  const theirs = await screened(other, draft('autre-vendeur', { description: SHORT }))

  await signIn(page, ACCOUNTS.seller)
  await page.goto(`/mes-articles/${theirs.id}/corriger`)
  await expect(page.getByRole('alert')).toContainText('Cet article appartient à un autre vendeur.')
  await page.goto('/mes-articles')
  await expect(page.getByRole('heading', { name: 'Mes articles' })).toBeVisible()
  await expect(entry(page, theirs.title)).toHaveCount(0)

  const token = await accessToken(page)
  expect((await call(`/me/articles/${theirs.id}`, { token })).status).toBe(403)
  const change = await call(`/me/articles/${theirs.id}`, {
    method: 'PUT',
    token,
    form: articleForm(draft('usurpation'), samplePhotos()),
  })
  expect(change.status).toBe(403)
  expect(await myArticle(await other.token(), theirs.id)).toMatchObject({
    title: theirs.title,
    status: 'REJECTED',
    revision: 1,
  })
})
