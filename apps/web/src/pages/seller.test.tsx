import { screen, waitFor, within } from '@testing-library/react'
import type { UserEvent } from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { seedArticles } from '../mock/fixtures'
import { renderApp } from '../test/renderApp'

const photo = (name: string, type = 'image/jpeg') => new File(['x'], name, { type })
const DESCRIPTION = 'Figurine complète avec son socle, gardée à l’abri de la lumière depuis 1985.'
const rejected = seedArticles().find((article) => article.reasons.includes('PHONE_FOUND'))!

async function fill(user: UserEvent, photos: File[]) {
  await screen.findByRole('option', { name: 'Figurines' })
  await user.type(screen.getByLabelText('Titre'), 'Astronaute articulé')
  await user.selectOptions(screen.getByLabelText('Catégorie'), 'FIGURINE')
  await user.type(screen.getByLabelText('Prix (€)'), '80,50')
  await user.type(screen.getByLabelText('Frais de port (€)'), '0')
  await user.type(screen.getByLabelText('Description'), DESCRIPTION)
  await user.upload(screen.getByLabelText('Photos'), photos)
}

describe('Dépôt d’un article (US1)', () => {
  it('US1.1 envoie le formulaire puis montre l’article en contrôle, et le verdict arrive sans recharger', async () => {
    const { user, calls } = renderApp('/vendre', { as: 'camille', screeningDelayMs: 1000 })

    await fill(user, [photo('face.jpg'), photo('dos.png', 'image/png')])
    expect(screen.getByRole('img', { name: 'Aperçu de face.jpg' })).toHaveAttribute('src', 'blob:apercu')
    await user.click(screen.getByRole('button', { name: 'Envoyer au contrôle' }))

    const title = await screen.findByRole('heading', { name: 'Astronaute articulé' })
    const row = title.closest('li')!
    expect(within(row).getByText('En contrôle')).toBeInTheDocument()

    await waitFor(() => expect(within(row).getByText('En ligne')).toBeInTheDocument(), { timeout: 5000 })
    expect(await screen.findByText('Astronaute articulé : En ligne.')).toHaveAttribute('role', 'status')
    const sent = calls.find((call) => call.method === 'POST')!.body as FormData
    expect(sent.getAll('photos')).toHaveLength(2)
  }, 10_000)

  it('US1.2 montre chaque erreur du contrat à côté de son champ', async () => {
    const { user } = renderApp('/vendre', { as: 'camille' })
    await user.upload(await screen.findByLabelText('Photos'), [photo('notice.pdf', 'application/pdf')])

    await user.click(screen.getByRole('button', { name: 'Envoyer au contrôle' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('7 erreurs à corriger.')
    expect(screen.getByLabelText('Titre')).toHaveAccessibleDescription('Ce champ est obligatoire.')
    expect(screen.getByLabelText('Titre')).toBeInvalid()
    expect(screen.getByLabelText('Photos')).toHaveAccessibleDescription(/Ajoutez au moins 2 photos\./)
    expect(screen.getByText('Ce fichier n’est pas une image JPEG ou PNG.')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Retirer notice.pdf' }))
    expect(screen.queryByText('Ce fichier n’est pas une image JPEG ou PNG.')).not.toBeInTheDocument()
  })

  it('refuse sur place un montant illisible', async () => {
    const { user, calls } = renderApp('/vendre', { as: 'camille' })
    await user.type(await screen.findByLabelText('Prix (€)'), 'douze')

    await user.click(screen.getByRole('button', { name: 'Envoyer au contrôle' }))

    expect(screen.getByLabelText('Prix (€)')).toHaveAccessibleDescription(/Saisissez un montant/)
    expect(calls.some((call) => call.method === 'POST')).toBe(false)
  })

  it('dit pourquoi un envoi trop lourd a échoué', async () => {
    const { user } = renderApp('/vendre', { as: 'camille' })
    await fill(user, [photo('a.jpg'), photo('b.jpg')])
    // La passerelle refuse avant le service, avec une page qui n'est pas du JSON.
    globalThis.fetch = async () => new Response('Request Entity Too Large', { status: 413 })

    await user.click(screen.getByRole('button', { name: 'Envoyer au contrôle' }))

    expect(await screen.findByText(/L’envoi est trop lourd/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Envoyer au contrôle' })).toBeEnabled()
  })
})

describe('Suivi et correction (US4)', () => {
  it('US4.1 montre au vendeur ses articles, leur état et le motif d’un refus', async () => {
    renderApp('/mes-articles', { as: 'camille' })

    const row = (await screen.findByRole('heading', { name: rejected.title })).closest('li')!
    expect(within(row).getByText('Refusé')).toBeInTheDocument()
    expect(within(row).getByText(/numéro de téléphone/)).toBeInTheDocument()
    expect(screen.getByText('Les photos ne montrent pas les semelles.')).toBeInTheDocument()
    expect(screen.getByText('À vérifier')).toBeInTheDocument()
    expect(screen.queryByText('Robot à remontoir en tôle')).not.toBeInTheDocument()
  })

  it('invite à déposer quand le vendeur n’a rien', async () => {
    renderApp('/mes-articles', { as: 'camille', articles: [] })

    expect(await screen.findByRole('link', { name: 'Déposer mon premier article' })).toBeInTheDocument()
  })

  it('US4.2 corrige un article refusé, qui repasse en contrôle', async () => {
    const { user, calls } = renderApp(`/mes-articles/${rejected.id}/corriger`, { as: 'camille' })

    const description = await screen.findByLabelText('Description')
    expect(screen.getByLabelText('Prix (€)')).toHaveValue('55')
    await user.clear(description)
    await user.type(description, DESCRIPTION)
    await user.upload(screen.getByLabelText('Photos'), [photo('a.jpg'), photo('b.jpg')])
    await user.click(screen.getByRole('button', { name: 'Renvoyer au contrôle' }))

    const row = (await screen.findByRole('heading', { name: rejected.title })).closest('li')!
    expect(within(row).getByText('En contrôle')).toBeInTheDocument()
    expect(within(row).getByText(/Envoi n° 2/)).toBeInTheDocument()
    expect(calls.some((call) => call.method === 'PUT' && call.url === `/api/me/articles/${rejected.id}`)).toBe(true)
  })

  it('US4.3 refuse la correction de l’article d’un autre vendeur', async () => {
    renderApp(`/mes-articles/${rejected.id}/corriger`, { as: 'lou' })

    expect(await screen.findByRole('alert')).toHaveTextContent('Cet article appartient à un autre vendeur.')
    expect(screen.queryByLabelText('Titre')).not.toBeInTheDocument()
  })

  it('ne propose pas de corriger un article qui n’est pas refusé', async () => {
    renderApp(`/mes-articles/${seedArticles()[0].id}/corriger`, { as: 'camille' })

    expect(await screen.findByText('Seul un article refusé peut être corrigé.')).toBeInTheDocument()
  })
})
