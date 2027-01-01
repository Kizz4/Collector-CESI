import { useEffect, useRef, useState } from 'react'
import { Link, useLocation } from 'react-router'
import { catalogApi, type SellerArticle } from '../api/catalog'
import { useApiData } from '../api/useApiData'
import { useAccount } from '../auth/authContext'
import { ErrorMessage, Loading, Notice } from '../components/feedback'
import { PrivatePhoto } from '../components/PrivatePhoto'
import { Reasons } from '../components/Reasons'
import { StatusMark } from '../components/StatusMark'
import { formatDate, formatPrice } from '../format'
import { messages } from '../messages.fr'

const isPending = (article: SellerArticle) => article.status === 'PENDING_SCREENING'

/** Phrase à annoncer quand un article change d'état pendant que la page est ouverte. */
function useStatusAnnouncement(articles: SellerArticle[] | null) {
  const known = useRef(new Map<string, string>())
  const [announcement, setAnnouncement] = useState('')

  useEffect(() => {
    for (const article of articles ?? []) {
      const before = known.current.get(article.id)
      if (before && before !== article.status) {
        setAnnouncement(messages.mine.changed(article.title, messages.statuses[article.status]))
      }
      known.current.set(article.id, article.status)
    }
  }, [articles])

  return announcement
}

function Row({ article, token }: { article: SellerArticle; token: string }) {
  return (
    <li className="row">
      <span className="mat">
        <PrivatePhoto url={article.photoUrls[0]} token={token} alt="" />
      </span>
      <div className="row-body">
        <div className="row-head">
          <h2 className="card-title">{article.title}</h2>
          <StatusMark status={article.status} />
        </div>
        <p className="muted">
          {article.category.label} · {formatPrice(article.price)} ·{' '}
          {messages.mine.submittedAt(formatDate(article.submittedAt))}
          {article.revision > 1 && ` · ${messages.mine.attempt(article.revision)}`}
        </p>
        {isPending(article) && <p className="pending-note">{messages.mine.checking}</p>}
        {article.status === 'NEEDS_REVIEW' && <p>{messages.mine.waitingReview}</p>}
        <Reasons article={article} title={messages.mine.reasons} />
        {article.status === 'REJECTED' && (
          <Link className="button" to={`/mes-articles/${article.id}/corriger`}>
            {messages.mine.correct}
          </Link>
        )}
        {article.status === 'ONLINE' && <Link to={`/articles/${article.id}`}>{messages.mine.see}</Link>}
      </div>
    </li>
  )
}

export function MyArticlesPage() {
  const { accessToken } = useAccount()
  const location = useLocation()
  const { data, error, loading, reload } = useApiData(
    'mine',
    () => catalogApi.myArticles(accessToken),
    (articles) => articles.some(isPending),
  )
  const announcement = useStatusAnnouncement(data)
  const justSubmitted = (location.state as { submitted?: boolean } | null)?.submitted

  return (
    <>
      <div className="page-head">
        <h1>{messages.mine.title}</h1>
        <Link className="button button-secondary" to="/vendre">
          {messages.form.sellTitle}
        </Link>
      </div>
      {justSubmitted && data?.some(isPending) && <p className="success">{messages.mine.submitted}</p>}
      <p className={announcement ? 'success' : 'visually-hidden'} role="status">
        {announcement}
      </p>
      {loading && <Loading />}
      {error && <ErrorMessage error={error} onRetry={reload} />}
      {data?.length === 0 && (
        <Notice text={messages.mine.empty}>
          <Link className="button" to="/vendre">
            {messages.mine.emptyAction}
          </Link>
        </Notice>
      )}
      <ul className="rows">
        {data?.map((article) => (
          <Row key={article.id} article={article} token={accessToken} />
        ))}
      </ul>
    </>
  )
}
