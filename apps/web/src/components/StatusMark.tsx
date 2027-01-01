import type { SellerArticle } from '../api/catalog'
import { messages } from '../messages.fr'

// Chaque état a son dessin et son cadre (voir styles.css) : reconnaissable sans la couleur.
const shapes: Record<SellerArticle['status'], string> = {
  PENDING_SCREENING: 'M3 2h10M3 14h10M4 2c0 4 8 8 8 12M12 2c0 4-8 8-8 12',
  ONLINE: 'M2 8.5l4 4L14 3.5',
  REJECTED: 'M3 3l10 10M13 3L3 13',
  NEEDS_REVIEW: 'M8 1.5L15 14H1zM8 6v3.5M8 11.5v.5',
}

export function StatusMark({ status }: { status: SellerArticle['status'] }) {
  return (
    <span className={`status status-${status.toLowerCase().replace('_', '-')}`}>
      <svg viewBox="0 0 16 16" aria-hidden="true" focusable="false">
        <path d={shapes[status]} />
      </svg>
      {messages.statuses[status]}
    </span>
  )
}
