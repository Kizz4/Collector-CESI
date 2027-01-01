import { useCallback, useEffect, useId, useRef, useState, type FormEvent, type ReactNode } from 'react'
import { Link } from 'react-router'
import { catalogApi, type ArticleInput } from '../api/catalog'
import { ApiError, type FieldError } from '../api/http'
import { useApiData } from '../api/useApiData'
import { parseAmount } from '../format'
import { messages } from '../messages.fr'
import { ErrorMessage } from './feedback'

export interface FormValues {
  title: string
  categoryCode: string
  price: string
  shippingCost: string
  description: string
}

const EMPTY: FormValues = { title: '', categoryCode: '', price: '', shippingCost: '', description: '' }
const FIELDS = [...Object.keys(EMPTY), 'photos']

interface ControlProps {
  id: string
  'aria-invalid': boolean
  'aria-describedby': string | undefined
}

/** Un champ avec son libellé, son aide et ses erreurs, reliés pour les lecteurs d'écran. */
function Field({
  label,
  hint,
  codes,
  children,
}: {
  label: string
  hint?: string
  codes: string[]
  children: (control: ControlProps) => ReactNode
}) {
  const id = useId()
  const described = [hint && `${id}-hint`, codes.length > 0 && `${id}-error`].filter(Boolean).join(' ')
  return (
    <div className={codes.length > 0 ? 'field field-invalid' : 'field'}>
      <label htmlFor={id}>{label}</label>
      {hint && (
        <p className="hint" id={`${id}-hint`}>
          {hint}
        </p>
      )}
      {children({ id, 'aria-invalid': codes.length > 0, 'aria-describedby': described || undefined })}
      {codes.length > 0 && (
        <p className="field-error" id={`${id}-error`}>
          {codes.map(messages.fieldError).join(' ')}
        </p>
      )}
    </div>
  )
}

function Preview({ file, codes, onRemove }: { file: File; codes: string[]; onRemove: () => void }) {
  // L'adresse blob: vit aussi longtemps que la balise montre ce fichier.
  const showFile = useCallback(
    (image: HTMLImageElement) => {
      const url = URL.createObjectURL(file)
      image.src = url
      return () => URL.revokeObjectURL(url)
    },
    [file],
  )

  return (
    <li className={codes.length > 0 ? 'preview preview-invalid' : 'preview'}>
      <span className="mat">
        {file.type.startsWith('image/') ? (
          <img className="photo" ref={showFile} alt={messages.form.preview(file.name)} />
        ) : (
          <span className="photo no-preview">{messages.form.noPreview}</span>
        )}
      </span>
      <span className="preview-name">{file.name}</span>
      {codes.length > 0 && <span className="field-error">{codes.map(messages.fieldError).join(' ')}</span>}
      <button type="button" className="link-button" aria-label={messages.form.removePhoto(file.name)} onClick={onRemove}>
        {messages.form.remove}
      </button>
    </li>
  )
}

/** Les champs laissés vides ne sont pas envoyés : c'est l'API qui répond REQUIRED. */
function toInput(values: FormValues): { input: Partial<ArticleInput>; errors: FieldError[] } {
  const input: Partial<ArticleInput> = {}
  const errors: FieldError[] = []
  if (values.title.trim()) input.title = values.title.trim()
  if (values.categoryCode) input.categoryCode = values.categoryCode
  if (values.description.trim()) input.description = values.description.trim()
  for (const field of ['price', 'shippingCost'] as const) {
    if (!values[field].trim()) continue
    const amount = parseAmount(values[field])
    if (Number.isNaN(amount)) errors.push({ field, code: 'NOT_A_NUMBER' })
    else input[field] = amount
  }
  return { input, errors }
}

interface ArticleFormProps {
  initial?: FormValues
  submitLabel: string
  photosNote?: string
  cancelTo: string
  onSubmit: (input: Partial<ArticleInput>, photos: File[]) => Promise<void>
}

export function ArticleForm({ initial = EMPTY, submitLabel, photosNote, cancelTo, onSubmit }: ArticleFormProps) {
  const [values, setValues] = useState(initial)
  const [photos, setPhotos] = useState<File[]>([])
  const [errors, setErrors] = useState<FieldError[]>([])
  const [failure, setFailure] = useState<Error | null>(null)
  const [sending, setSending] = useState(false)
  const summary = useRef<HTMLDivElement>(null)
  const categories = useApiData('categories', catalogApi.categories)

  const [refusals, setRefusals] = useState(0)

  useEffect(() => {
    if (refusals > 0) summary.current?.focus()
  }, [refusals])

  const codes = (field: string) => errors.filter((error) => error.field === field).map((error) => error.code)
  const otherErrors = errors.filter((error) => !FIELDS.includes(error.field.replace(/\[\d+\]$/, '')))

  const text = (field: keyof FormValues) => ({
    value: values[field],
    onChange: (event: { target: { value: string } }) => {
      setValues({ ...values, [field]: event.target.value })
      // Une erreur ne reste pas affichée sous un champ que la personne vient de changer.
      setErrors((current) => current.filter((error) => error.field !== field))
    },
  })

  // Les rangs des erreurs (photos[1]) ne valent plus dès que la liste change.
  const changePhotos = (next: File[]) => {
    setPhotos(next)
    setErrors((current) => current.filter((error) => !error.field.startsWith('photos')))
  }

  async function submit(event: FormEvent) {
    event.preventDefault()
    const { input, errors: unreadable } = toInput(values)
    setFailure(null)
    setErrors(unreadable)
    if (unreadable.length > 0) {
      setRefusals((n) => n + 1)
      return
    }
    setSending(true)
    try {
      await onSubmit(input, photos)
    } catch (error) {
      if (error instanceof ApiError && error.fieldErrors.length > 0) {
        setErrors(error.fieldErrors)
        setRefusals((n) => n + 1)
      } else setFailure(error as Error)
      setSending(false)
    }
  }

  return (
    <form className="article-form" noValidate onSubmit={(event) => void submit(event)}>
      {errors.length > 0 && (
        <div className="error-box" role="alert" tabIndex={-1} ref={summary}>
          <p>{messages.form.summary(errors.length)}</p>
          {otherErrors.map((error) => (
            <p key={`${error.field}-${error.code}`}>
              {error.field} : {messages.fieldError(error.code)}
            </p>
          ))}
        </div>
      )}

      <Field label={messages.form.title} codes={codes('title')}>
        {(control) => <input {...control} {...text('title')} type="text" maxLength={120} required />}
      </Field>

      <Field label={messages.form.category} codes={codes('categoryCode')}>
        {(control) => (
          <select {...control} {...text('categoryCode')} required>
            <option value="">{messages.form.chooseCategory}</option>
            {categories.data?.map((category) => (
              <option key={category.code} value={category.code}>
                {category.label}
              </option>
            ))}
          </select>
        )}
      </Field>
      {categories.error && <ErrorMessage error={categories.error} onRetry={categories.reload} />}

      <div className="field-row">
        <Field label={messages.form.price} hint={messages.form.priceHint} codes={codes('price')}>
          {(control) => <input {...control} {...text('price')} type="text" inputMode="decimal" required />}
        </Field>
        <Field label={messages.form.shippingCost} hint={messages.form.shippingHint} codes={codes('shippingCost')}>
          {(control) => <input {...control} {...text('shippingCost')} type="text" inputMode="decimal" required />}
        </Field>
      </div>

      <Field label={messages.form.description} hint={messages.form.descriptionHint} codes={codes('description')}>
        {(control) => (
          <>
            <textarea {...control} {...text('description')} rows={6} maxLength={5000} required />
            <span className="counter">{messages.form.characters(values.description.trim().length)}</span>
          </>
        )}
      </Field>

      <Field
        label={messages.form.photos}
        hint={photosNote ? `${photosNote} ${messages.form.photosHint}` : messages.form.photosHint}
        codes={codes('photos')}
      >
        {(control) => (
          // Le champ natif, caché, garde le clavier ; son bouton est en français et ne dit pas « aucun fichier ».
          <>
            <input
              {...control}
              className="file-input visually-hidden"
              type="file"
              accept="image/jpeg,image/png"
              multiple
              onChange={(event) => {
                changePhotos([...photos, ...Array.from(event.target.files ?? [])])
                // Vidé pour que le même fichier puisse être choisi de nouveau après un retrait.
                event.target.value = ''
              }}
            />
            <label className="dropzone" htmlFor={control.id}>
              <span className="button button-secondary">{messages.form.photosAdd}</span>
            </label>
          </>
        )}
      </Field>
      {photos.length > 0 && (
        <>
          <p className="muted" role="status">
            {messages.form.selected(photos.length)}
          </p>
          <ul className="previews">
            {photos.map((file, index) => (
              <Preview
                key={`${file.name}-${file.lastModified}-${index}`}
                file={file}
                codes={codes(`photos[${index}]`)}
                onRemove={() => changePhotos(photos.filter((_, other) => other !== index))}
              />
            ))}
          </ul>
        </>
      )}

      {failure && <ErrorMessage error={failure} />}

      <div className="actions">
        <button type="submit" className="button" disabled={sending}>
          {sending ? messages.form.sending : submitLabel}
        </button>
        <Link to={cancelTo}>{messages.form.cancel}</Link>
      </div>
    </form>
  )
}
