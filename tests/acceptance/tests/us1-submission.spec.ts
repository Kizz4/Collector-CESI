// US1. Déposer un article.
import { expect, test } from '@playwright/test'
import { articleForm, call, draft, myArticle, samplePhotos, waitForVerdict } from '../lib/api.ts'
import { countArticles, startModeration, stopModeration } from '../lib/cluster.ts'
import { ACCOUNTS, pause } from '../lib/env.ts'
import { openSession } from '../lib/keycloak.ts'
import { png } from '../lib/png.ts'
import { accessToken, entry, fillForm, sendForm, signIn } from './site.ts'

test('US1.1 un vendeur connecté dépose un article complet, enregistré « en contrôle »', async ({ page }) => {
  await signIn(page, ACCOUNTS.seller)
  await page.goto('/vendre')
  const article = draft('depot', { shippingCost: 0 })
  await fillForm(page, article, samplePhotos(2))

  const response = await sendForm(page, 'Envoyer au contrôle')

  expect(response.status()).toBe(201)
  expect(await response.json()).toMatchObject({ title: article.title, status: 'PENDING_SCREENING', shippingCost: 0 })
  await expect(page).toHaveURL(/\/mes-articles$/)
  await expect(entry(page, article.title)).toBeVisible()

  // La borne haute : six photos.
  const six = await call<{ photoUrls: string[] }>('/articles', {
    method: 'POST',
    token: await accessToken(page),
    form: articleForm(draft('six-photos'), samplePhotos(6)),
  })
  expect(six.status).toBe(201)
  expect(six.body.photoUrls).toHaveLength(6)
})

test('US1.2 un champ manquant ou un fichier refusé est rejeté, avec chaque erreur indiquée', async ({ page }) => {
  await signIn(page, ACCOUNTS.seller)
  await page.goto('/vendre')

  await sendForm(page, 'Envoyer au contrôle')
  await expect(page.getByRole('alert')).toContainText('à corriger')
  for (const label of ['Titre', 'Catégorie', 'Prix (€)', 'Frais de port (€)', 'Description']) {
    await expect(page.getByLabel(label, { exact: true })).toHaveAccessibleDescription(/obligatoire/)
  }
  await expect(page.getByText('Ajoutez au moins 2 photos.')).toBeVisible()

  const article = draft('fichiers-refuses')
  await fillForm(page, article, [
    { name: 'texte.png', mimeType: 'image/png', buffer: Buffer.from('Ceci est un texte, pas une image.') },
    // Environ 5,9 Mo : au-dessus des 5 Mo permis.
    { name: 'trop-lourde.png', mimeType: 'image/png', buffer: png(1400, 1400, 0, 0) },
  ])
  const response = await sendForm(page, 'Envoyer au contrôle')

  expect(response.status()).toBe(400)
  await expect(page.getByText('Ce fichier n’est pas une image JPEG ou PNG.')).toBeVisible()
  await expect(page.getByText('Ce fichier dépasse 5 Mo.')).toBeVisible()
  expect(await countArticles(article.title)).toBe(0)
})

test('US1.3 sans connexion ou sans le rôle vendeur, le dépôt est refusé et rien n’est enregistré', async ({ page }) => {
  const article = draft('refus-depot')
  const attempt = (token?: string) =>
    call('/articles', { method: 'POST', token, form: articleForm(article, samplePhotos()) })

  await page.goto('/vendre')
  await expect(page.getByRole('heading', { name: 'Connexion nécessaire' })).toBeVisible()
  await expect(page.getByLabel('Titre', { exact: true })).toHaveCount(0)
  expect((await attempt()).status).toBe(401)

  await signIn(page, ACCOUNTS.buyer)
  await page.goto('/vendre')
  await expect(page.getByText('Cette page est réservée aux vendeurs.')).toBeVisible()
  expect((await attempt(await accessToken(page))).status).toBe(403)

  expect(await countArticles(article.title)).toBe(0)
})

test('US1.4 contrôle arrêté : le dépôt est accepté, puis contrôlé au redémarrage', async ({ page }) => {
  test.setTimeout(10 * 60_000)
  const seller = await openSession(ACCOUNTS.seller)
  const article = draft('controle-arrete')
  let id: string
  try {
    await stopModeration()
    await signIn(page, ACCOUNTS.seller)
    await page.goto('/vendre')
    await fillForm(page, article, samplePhotos())
    const response = await sendForm(page, 'Envoyer au contrôle')
    expect(response.status()).toBe(201)
    id = ((await response.json()) as { id: string }).id

    // Personne ne contrôle : l'article doit le rester.
    await pause(5000)
    expect((await myArticle(await seller.token(), id)).status).toBe('PENDING_SCREENING')
  } finally {
    await startModeration()
  }
  expect((await waitForVerdict(seller, id, 180_000)).status).toBe('ONLINE')
})
