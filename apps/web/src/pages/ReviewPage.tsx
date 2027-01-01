import { useState } from 'react'
import { catalogApi, type Decision, type ReviewArticle } from '../api/catalog'
import { ApiError } from '../api/http'
import { useApiData } from '../api/useApiData'
import { useAccount } from '../auth/authContext'
import { CommentField } from '../components/CommentField'
import { ErrorMessage, Loading, Notice } from '../components/feedback'
import { PrivatePhoto } from '../components/PrivatePhoto'
import { Reasons } from '../components/Reasons'
import { StatusMark } from '../components/StatusMark'
import { formatDate, formatPrice } from '../format'
import { messages } from '../messages.fr'

interface CaseProps {
  article: ReviewArticle
  token: string
  onDecided: (announcement: string) => void
  onFailed: (error: ApiError) => void
}

function ReviewCase({ article, token, onDecided, onFailed }: CaseProps) {
  const [comment, setComment] = useState('')
  const [codes, setCodes] = useState<string[]>([])
  const [sending, setSending] = useState(false)

  async function decide(outcome: Decision['outcome']) {
    setSending(true)
    setCodes([])
    const motive = comment.trim()
    try {
      // Le motif ne part qu'avec un refus.
      await catalogApi.decide(article.id, outcome === 'REJECT' && motive ? { outcome, comment: motive } : { outcome }, token)
      onDecided((outcome === 'APPROVE' ? messages.review.approved : messages.review.rejected)(article.title))
    } catch (error) {
      const failure = error as ApiError
      const onComment = failure.fieldErrors.filter((field) => field.field === 'comment').map((field) => field.code)
      if (onComment.length > 0) setCodes(onComment)
      else onFailed(failure)
      setSending(false)
    }
  }

  return (
    <li className="case">
      <div className="row-head">
        <h2 className="card-title">{article.title}</h2>
        <StatusMark status={article.status} />
      </div>
      <p className="muted">
        {messages.review.seller(article.sellerName)} · {messages.mine.submittedAt(formatDate(article.submittedAt))}
      </p>
      <ul className="previews">
        {article.photoUrls.map((url, index) => (
          <li className="preview" key={url}>
            <span className="mat">
              <PrivatePhoto url={url} token={token} alt={messages.article.photoAlt(article.title, index + 1)} />
            </span>
          </li>
        ))}
      </ul>
      <p className="case-price">
        <span className="price">{formatPrice(article.price)}</span> {article.category.label}
        {article.shippingCost > 0 && ` · ${messages.article.shippingCost(formatPrice(article.shippingCost))}`}
      </p>
      <p className="description">{article.description}</p>
      <Reasons article={article} title={messages.review.reasons} />
      <CommentField
        label={messages.review.comment}
        hint={messages.review.commentHint}
        value={comment}
        codes={codes}
        onChange={setComment}
      />
      <div className="actions">
        <button
          type="button"
          className="button"
          disabled={sending}
          aria-label={messages.review.approveLabel(article.title)}
          onClick={() => void decide('APPROVE')}
        >
          {messages.review.approve}
        </button>
        <button
          type="button"
          className="button button-secondary"
          disabled={sending}
          aria-label={messages.review.rejectLabel(article.title)}
          onClick={() => void decide('REJECT')}
        >
          {messages.review.reject}
        </button>
      </div>
    </li>
  )
}

export function ReviewPage() {
  const { accessToken } = useAccount()
  const { data, error, loading, reload } = useApiData('to-review', () => catalogApi.toReview(accessToken))
  const [announcement, setAnnouncement] = useState('')
  const [failure, setFailure] = useState<ApiError | null>(null)

  return (
    <div className="narrow">
      <h1>{messages.review.title}</h1>
      <p className="lead">{messages.review.intro}</p>
      <p className={announcement ? 'success' : 'visually-hidden'} role="status">
        {announcement}
      </p>
      {failure && <ErrorMessage error={failure} />}
      {loading && <Loading />}
      {error && <ErrorMessage error={error} onRetry={reload} />}
      {data?.length === 0 && <Notice text={messages.review.empty} />}
      <ul className="cases">
        {data?.map((article) => (
          <ReviewCase
            key={article.id}
            article={article}
            token={accessToken}
            onDecided={(text) => {
              setFailure(null)
              setAnnouncement(text)
              reload()
            }}
            onFailed={(problem) => {
              setAnnouncement('')
              setFailure(problem)
              reload()
            }}
          />
        ))}
      </ul>
    </div>
  )
}
