import { useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router'
import { catalogApi, type Article } from '../api/catalog'
import type { ApiError } from '../api/http'
import { useApiData } from '../api/useApiData'
import { useAuth } from '../auth/authContext'
import { CommentField } from '../components/CommentField'
import { ErrorMessage, Loading, Notice } from '../components/feedback'
import { formatDate, formatPrice } from '../format'
import { messages } from '../messages.fr'

function Gallery({ article }: { article: Article }) {
  const [selected, setSelected] = useState(0)
  return (
    <div className="gallery">
      <span className="mat">
        <img
          className="photo"
          src={article.photoUrls[selected]}
          alt={messages.article.photoAlt(article.title, selected + 1)}
        />
      </span>
      <ul className="thumbnails" aria-label={messages.article.photos}>
        {article.photoUrls.map((url, index) => (
          <li key={url}>
            <button
              type="button"
              aria-label={messages.article.showPhoto(index + 1)}
              aria-pressed={index === selected}
              onClick={() => setSelected(index)}
            >
              <img className="photo" src={url} alt="" />
            </button>
          </li>
        ))}
      </ul>
    </div>
  )
}

/** US3.4 : le recours de l'admin contre ce que le contrôle a laissé passer. */
function WithdrawalForm({ articleId, token, onWithdrawn }: { articleId: string; token: string; onWithdrawn: () => void }) {
  const [comment, setComment] = useState('')
  const [codes, setCodes] = useState<string[]>([])
  const [failure, setFailure] = useState<ApiError | null>(null)
  const [sending, setSending] = useState(false)

  async function withdraw(event: FormEvent) {
    event.preventDefault()
    setSending(true)
    setCodes([])
    setFailure(null)
    try {
      await catalogApi.withdraw(articleId, comment.trim(), token)
      onWithdrawn()
    } catch (error) {
      const refusal = error as ApiError
      const onComment = refusal.fieldErrors.filter((field) => field.field === 'comment').map((field) => field.code)
      if (onComment.length > 0) setCodes(onComment)
      else setFailure(refusal)
      setSending(false)
    }
  }

  return (
    <form className="narrow" noValidate onSubmit={(event) => void withdraw(event)}>
      <h2>{messages.withdrawal.title}</h2>
      <CommentField
        label={messages.withdrawal.comment}
        hint={messages.withdrawal.commentHint}
        value={comment}
        codes={codes}
        onChange={setComment}
      />
      {failure && <ErrorMessage error={failure} />}
      <div className="actions">
        <button type="submit" className="button button-secondary" disabled={sending}>
          {messages.withdrawal.submit}
        </button>
      </div>
    </form>
  )
}

export function ArticlePage() {
  const { articleId = '' } = useParams()
  const { account } = useAuth()
  const { data: article, error, loading, reload } = useApiData(articleId, () => catalogApi.onlineArticle(articleId))
  const [withdrawnId, setWithdrawnId] = useState('')
  const back = (
    <Link className="back" to="/">
      {messages.article.back}
    </Link>
  )

  if (loading) return <Loading />
  // Un identifiant mal écrit donne 400 : pour le visiteur, c'est le même article introuvable.
  if (error && (error.status === 404 || error.status === 400)) {
    return (
      <Notice title={messages.article.notFound} text={messages.article.notFoundText}>
        {back}
      </Notice>
    )
  }
  if (!article) return <ErrorMessage error={error!} onRetry={reload} />
  if (withdrawnId === article.id) {
    return (
      <>
        <p className="success" role="status">
          {messages.withdrawal.done(article.title)}
        </p>
        {back}
      </>
    )
  }

  return (
    <>
      {back}
      <article className="detail">
        <Gallery key={article.id} article={article} />
        <div>
          <p className="eyebrow">{article.category.label}</p>
          <h1>{article.title}</h1>
          <dl className="ticket">
            <div>
              <dt>{messages.article.price}</dt>
              <dd className="price">{formatPrice(article.price)}</dd>
            </div>
            <div>
              <dt>{messages.article.shipping}</dt>
              <dd>
                {article.shippingCost === 0 ? messages.article.freeShipping : formatPrice(article.shippingCost)}
              </dd>
            </div>
            <div>
              <dt>{messages.article.seller}</dt>
              <dd>{article.sellerName}</dd>
            </div>
          </dl>
          <h2>{messages.article.description}</h2>
          <p className="description">{article.description}</p>
          <p className="muted">{messages.article.publishedAt(formatDate(article.publishedAt))}</p>
        </div>
      </article>
      {account?.roles.includes('ADMIN') && (
        <WithdrawalForm
          key={article.id}
          articleId={article.id}
          token={account.accessToken}
          onWithdrawn={() => setWithdrawnId(article.id)}
        />
      )}
    </>
  )
}
