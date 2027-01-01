import { screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { seedArticles } from '../mock/fixtures'
import { renderApp } from '../test/renderApp'

const online = seedArticles()[0]
const page = `/articles/${online.id}`
const button = { name: 'Retirer de la vente' }

describe('Retirer un article de la vente (US3.4)', () => {
  it.each([undefined, 'camille', 'sacha'])('ne propose rien à qui n’est pas admin (%s)', async (as) => {
    renderApp(page, { as })

    expect(await screen.findByRole('heading', { level: 1, name: online.title })).toBeInTheDocument()
    expect(screen.queryByRole('button', button)).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Motif du retrait')).not.toBeInTheDocument()
  })

  it('US3.4 exige un motif, puis retire l’article du catalogue', async () => {
    const { user, calls } = renderApp(page, { as: 'admin-collector' })

    await user.click(await screen.findByRole('button', button))
    expect(await screen.findByRole('alert')).toHaveTextContent('Ce champ est obligatoire.')
    expect(screen.getByLabelText('Motif du retrait')).toBeInvalid()

    await user.type(screen.getByLabelText('Motif du retrait'), 'Contrefaçon signalée.')
    await user.click(screen.getByRole('button', button))
    expect(await screen.findByRole('status')).toHaveTextContent(`${online.title} est retiré de la vente.`)
    expect(calls.map((call) => call.body)).toContain('{"comment":"Contrefaçon signalée."}')

    await user.click(screen.getByRole('link', { name: 'Retour au catalogue' }))
    expect(await screen.findByText('13 articles')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: online.title })).not.toBeInTheDocument()
  })

  it('dit que l’article n’est déjà plus en vitrine', async () => {
    const articles = seedArticles()
    const { user } = renderApp(page, { as: 'admin-collector', articles })
    await user.type(await screen.findByLabelText('Motif du retrait'), 'Contrefaçon signalée.')
    articles.find((article) => article.id === online.id)!.status = 'REJECTED'

    await user.click(screen.getByRole('button', button))

    expect(await screen.findByRole('alert')).toHaveTextContent('Cet article n’est plus en vitrine.')
  })
})
