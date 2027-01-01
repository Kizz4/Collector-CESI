import type { SellerArticle } from '../api/catalog'
import { messages } from '../messages.fr'

/** Les raisons du contrôle, puis le motif écrit par l'administrateur. */
export function Reasons({ article, title }: { article: SellerArticle; title: string }) {
  if (article.reasons.length === 0 && !article.reviewComment) return null
  return (
    <div className="reasons">
      {article.reasons.length > 0 && (
        <>
          <p className="reasons-title">{title}</p>
          <ul>
            {article.reasons.map((reason) => (
              <li key={reason}>{messages.reasons[reason]}</li>
            ))}
          </ul>
        </>
      )}
      {article.reviewComment && (
        <>
          <p className="reasons-title">{messages.mine.adminComment}</p>
          <blockquote>{article.reviewComment}</blockquote>
        </>
      )}
    </div>
  )
}
