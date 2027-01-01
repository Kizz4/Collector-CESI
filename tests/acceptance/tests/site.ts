// Les gestes sur le site, communs aux critères qui parlent d'un écran.
import { expect, type Locator, type Page } from '@playwright/test'
import type { Draft, Photo } from '../lib/api.ts'
import { env } from '../lib/env.ts'

const CATEGORY_LABELS: Record<string, string> = {
  FIGURINE: 'Figurines',
  SNEAKERS: 'Baskets',
  POSTER: 'Posters',
  VIDEOTAPE: 'Cassettes vidéo',
}

export const categoryLabel = (code: string) => CATEGORY_LABELS[code]

/** Connexion par la vraie page de Keycloak. */
export async function signIn(page: Page, username: string): Promise<void> {
  await page.goto('/')
  await page.getByRole('button', { name: 'Se connecter' }).click()
  await page.locator('#username').fill(username)
  // Pas fill() : le rapport recopierait le mot de passe dans le titre de l'étape.
  await page.locator('#password').evaluate((input, password) => {
    ;(input as HTMLInputElement).value = password
  }, env.passwordOf(username))
  await page.locator('#kc-login').click()
  await expect(page.getByRole('button', { name: 'Se déconnecter' })).toBeVisible()
}

/** Le jeton du compte connecté, tel que le site le garde dans l'onglet. */
export async function accessToken(page: Page): Promise<string> {
  const token = await page.evaluate(() => {
    const key = Object.keys(sessionStorage).find((name) => name.startsWith('oidc.user:'))
    return key ? (JSON.parse(sessionStorage.getItem(key)!) as { access_token: string }).access_token : null
  })
  if (!token) throw new Error('Aucun jeton dans l’onglet')
  return token
}

export async function fillForm(page: Page, article: Draft, photos: Photo[]): Promise<void> {
  await page.getByLabel('Titre', { exact: true }).fill(article.title)
  await page.getByLabel('Catégorie', { exact: true }).selectOption({ label: categoryLabel(article.categoryCode) })
  await page.getByLabel('Prix (€)').fill(String(article.price).replace('.', ','))
  await page.getByLabel('Frais de port (€)').fill(String(article.shippingCost).replace('.', ','))
  await page.getByLabel('Description', { exact: true }).fill(article.description)
  await page.locator('input[type=file]').setInputFiles(photos)
}

/** L'envoi du formulaire et la réponse de l'API qui le suit. */
export async function sendForm(page: Page, button: 'Envoyer au contrôle' | 'Renvoyer au contrôle') {
  const [response] = await Promise.all([
    page.waitForResponse((r) => r.url().includes('/api/') && ['POST', 'PUT'].includes(r.request().method())),
    page.getByRole('button', { name: button }).click(),
  ])
  return response
}

/** La ligne (mes articles) ou le dossier (à vérifier) d'un article, retrouvé par son titre. */
export const entry = (page: Page, title: string): Locator =>
  page.getByRole('listitem').filter({ has: page.getByRole('heading', { name: title, exact: true }) })

/** Vrai quand l'image a été reçue et décodée. */
export async function expectLoaded(image: Locator): Promise<void> {
  await expect.poll(() => image.evaluate((element) => (element as HTMLImageElement).naturalWidth)).toBeGreaterThan(0)
}
