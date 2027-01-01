import type { ReactNode } from 'react'
import { messages } from '../messages.fr'

export function Loading({ label = messages.common.loading }: { label?: string }) {
  return (
    <p className="loading" role="status">
      {label}
    </p>
  )
}

export function ErrorMessage({ error, onRetry }: { error: Error; onRetry?: () => void }) {
  return (
    <div className="error-box" role="alert">
      <p>{error.message}</p>
      {onRetry && (
        <button type="button" className="button button-secondary" onClick={onRetry}>
          {messages.common.retry}
        </button>
      )}
    </div>
  )
}

/** Page vide, introuvable ou refusée : un titre, une phrase et au plus une action. */
export function Notice({ title, text, children }: { title?: string; text: string; children?: ReactNode }) {
  return (
    <div className="notice">
      {title && <h1>{title}</h1>}
      <p>{text}</p>
      {children}
    </div>
  )
}
