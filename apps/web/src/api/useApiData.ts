import { useCallback, useEffect, useState } from 'react'
import { SCREENING_POLL_MS } from '../config'
import { ApiError } from './http'

interface State<T> {
  key: string
  data: T | null
  error: ApiError | null
}

/**
 * Charge une donnée de l'API. `key` dit ce qui est demandé : quand elle change, l'ancienne donnée disparaît ; une relecture
 * de la même clé (ou un jeton renouvelé) la garde à l'écran. `pollWhile` relit tant que la donnée le demande.
 */
export function useApiData<T>(
  key: string,
  load: () => Promise<T>,
  pollWhile?: (data: T) => boolean,
) {
  const [state, setState] = useState<State<T>>({ key, data: null, error: null })
  const [attempt, setAttempt] = useState(0)
  const current = state.key === key ? state : { key, data: null, error: null }

  useEffect(() => {
    let active = true
    load().then(
      (data) => active && setState({ key, data, error: null }),
      (error: ApiError) =>
        active && setState((previous) => ({ key, data: previous.key === key ? previous.data : null, error })),
    )
    return () => {
      active = false
    }
    // load change à chaque rendu : la clé et le numéro d'essai disent quand relire.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key, attempt])

  const reload = useCallback(() => setAttempt((n) => n + 1), [])
  const polling = current.data !== null && !!pollWhile?.(current.data)

  useEffect(() => {
    if (!polling) return
    // Dépend de l'état entier : chaque réponse, même en erreur, programme la suivante.
    const timer = setTimeout(reload, SCREENING_POLL_MS)
    return () => clearTimeout(timer)
  }, [polling, state, reload])

  return { data: current.data, error: current.error, loading: current.data === null && current.error === null, reload }
}
