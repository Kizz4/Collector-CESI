import { screen, within } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { seedArticles } from '../mock/fixtures'
import { renderApp } from '../test/renderApp'

const waiting = seedArticles().find((article) => article.status === 'NEEDS_REVIEW')!

describe('Catalogue public (US5)', () => {
  it('US5.1 montre à un visiteur les seuls articles en ligne, 12 par page', async () => {
    const { user } = renderApp('/')

    expect(await screen.findByText('14 articles')).toBeInTheDocument()
    expect(screen.getAllByRole('heading', { level: 2 })).toHaveLength(12)
    expect(screen.queryByText(waiting.title)).not.toBeInTheDocument()

    await user.click(screen.getByRole('link', { name: 'Suivant' }))
    expect(await screen.findByText('Page 2 sur 2')).toBeInTheDocument()
    expect(screen.getAllByRole('heading', { level: 2 })).toHaveLength(2)
  })

  it('US5.1 filtre par catégorie', async () => {
    const { user, calls } = renderApp('/')

    await user.click(await screen.findByRole('link', { name: 'Figurines' }))

    expect(await screen.findByText('4 articles')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Figurines' })).toHaveAttribute('aria-current', 'true')
    expect(calls.map((call) => call.url)).toContain('/api/articles?page=0&size=12&category=FIGURINE')
  })

  it('dit qu’une catégorie est vide et propose de tout voir', async () => {
    renderApp('/?category=POSTER', { articles: [] })

    expect(await screen.findByText('Aucun article dans cette catégorie pour le moment.')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Voir tout le catalogue' })).toBeInTheDocument()
  })

  it('montre l’erreur du service et permet de réessayer', async () => {
    const { user } = renderApp('/')
    await screen.findByText('14 articles')
    vi.stubGlobal('fetch', () => Promise.reject(new TypeError('réseau coupé')))

    await user.click(screen.getByRole('link', { name: 'Posters' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Le service ne répond pas')
    expect(screen.getByRole('button', { name: 'Réessayer' })).toBeInTheDocument()
  })

  it('US5.2 montre photos, description, prix, port et vendeur d’un article en ligne', async () => {
    const article = seedArticles()[0]
    const { user } = renderApp(`/articles/${article.id}`)

    expect(await screen.findByRole('heading', { level: 1, name: article.title })).toBeInTheDocument()
    expect(screen.getByText('80,00 €')).toBeInTheDocument()
    expect(screen.getByText('6,50 €')).toBeInTheDocument()
    expect(screen.getByText('camille')).toBeInTheDocument()
    expect(screen.getByText(/boîte d’origine/)).toBeInTheDocument()
    const thumbnails = within(screen.getByRole('list', { name: 'Photos' })).getAllByRole('button')
    expect(thumbnails).toHaveLength(3)

    await user.click(thumbnails[1])
    expect(screen.getByRole('img', { name: `${article.title}, photo 2` })).toBeInTheDocument()
  })

  it('US5.3 répond « introuvable » pour un article qui n’est pas en ligne', async () => {
    renderApp(`/articles/${waiting.id}`)

    expect(await screen.findByRole('heading', { name: 'Article introuvable' })).toBeInTheDocument()
  })
})
