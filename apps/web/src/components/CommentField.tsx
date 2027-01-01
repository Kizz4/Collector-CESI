import { useId } from 'react'
import { messages } from '../messages.fr'

interface CommentFieldProps {
  label: string
  hint: string
  value: string
  /** Les refus de l'API sur ce champ. */
  codes: string[]
  onChange: (value: string) => void
}

/** Le motif qu'écrit l'administrateur, pour un refus comme pour un retrait. */
export function CommentField({ label, hint, value, codes, onChange }: CommentFieldProps) {
  const id = useId()
  return (
    <div className={codes.length > 0 ? 'field field-invalid' : 'field'}>
      <label htmlFor={id}>{label}</label>
      <p className="hint" id={`${id}-hint`}>
        {hint}
      </p>
      <textarea
        id={id}
        rows={2}
        maxLength={500}
        value={value}
        aria-invalid={codes.length > 0}
        aria-describedby={codes.length > 0 ? `${id}-hint ${id}-error` : `${id}-hint`}
        onChange={(event) => onChange(event.target.value)}
      />
      {codes.length > 0 && (
        <p className="field-error" id={`${id}-error`} role="alert">
          {codes.map(messages.fieldError).join(' ')}
        </p>
      )}
    </div>
  )
}
