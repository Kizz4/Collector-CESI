import { screen, within } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { seedArticles } from '../mock/fixtures'
import { renderApp } from '../test/renderApp'

const [tape, poster] = seedArticles().filter((article) => article.status === 'NEEDS_REVIEW')

describe('Trancher un cas douteux (US3)', () => {
  it('US3.1 montre à l’admin les seuls articles à vérifier, avec la raison', async () => {
    renderApp('/a-verifier', { as: 'admin-collector' })

    const titles = await screen.findAllByRole('heading', { level: 2 })
    // Du plus ancien au plus récent.
    expect(titles.map((title) => title.textContent)).toEqual([poster.title, tape.title])
    expect(screen.getAllByText('Le prix dépasse le plafond de la catégorie.')).toHaveLength(2)
  })

  it('US3.2 accepte un article, qui quitte la liste', async () => {
    const { user } = renderApp('/a-verifier', { as: 'admin-collector' })

    await user.click(await screen.findByRole('button', { name: `Accepter ${tape.title}` }))

    expect(await screen.findByText(`${tape.title} est en ligne.`)).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: tape.title })).not.toBeInTheDocument()
  })

  it('US3.2 exige un motif pour refuser', async () => {
    const { user, calls } = renderApp('/a-verifier', { as: 'admin-collector' })
    const card = (await screen.findByRole('heading', { name: poster.title })).closest('li')!
    const refuse = within(card).getByRole('button', { name: `Refuser ${poster.title}` })

    await user.click(refuse)
    expect(await within(card).findByRole('alert')).toHaveTextContent('Ce champ est obligatoire.')
    expect(within(card).getByLabelText('Motif du refus')).toBeInvalid()

    await user.type(within(card).getByLabelText('Motif du refus'), 'Prix hors marché.')
    await user.click(refuse)
    expect(await screen.findByText(`${poster.title} est refusé.`)).toBeInTheDocument()
    expect(calls.map((call) => call.body).filter(Boolean)).toContain('{"outcome":"REJECT","comment":"Prix hors marché."}')
  })

  it('dit qu’un article a déjà été traité ailleurs et relit la liste', async () => {
    const articles = seedArticles()
    const { user } = renderApp('/a-verifier', { as: 'admin-collector', articles })
    const accept = await screen.findByRole('button', { name: `Accepter ${tape.title}` })
    articles.find((article) => article.id === tape.id)!.status = 'REJECTED'

    await user.click(accept)

    expect(await screen.findByRole('alert')).toHaveTextContent('Cet article a déjà été traité.')
    expect(screen.queryByRole('heading', { name: tape.title })).not.toBeInTheDocument()
  })

  it('dit qu’il n’y a rien à vérifier', async () => {
    renderApp('/a-verifier', { as: 'admin-collector', articles: [] })

    expect(await screen.findByText(/Rien à vérifier/)).toBeInTheDocument()
  })
})
