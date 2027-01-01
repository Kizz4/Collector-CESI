import { useEffect, useState } from 'react'
import { send } from '../api/http'

/**
 * Photo d'un article qui n'est pas en ligne : l'API ne la donne qu'avec le jeton, qu'une balise <img> n'envoie pas.
 * Elle est donc lue par fetch puis montrée par une adresse blob:.
 */
export function PrivatePhoto({ url, token, alt }: { url: string; token: string; alt: string }) {
  const [source, setSource] = useState<string>()

  useEffect(() => {
    let active = true
    let created: string | undefined
    send(url, { token })
      .then((response) => response.blob())
      .then((blob) => {
        if (!active) return
        created = URL.createObjectURL(blob)
        setSource(created)
      })
      .catch(() => {})
    return () => {
      active = false
      if (created) URL.revokeObjectURL(created)
    }
    // Un jeton renouvelé ne change pas la photo : ne pas la relire.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [url])

  return source ? (
    <img className="photo" src={source} alt={alt} />
  ) : (
    <span className="photo photo-missing" role="img" aria-label={alt} />
  )
}
