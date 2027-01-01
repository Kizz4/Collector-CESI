import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { useAuth } from '../auth/authContext'
import { ErrorMessage, Loading } from '../components/feedback'
import { messages } from '../messages.fr'

export function CallbackPage() {
  const { completeLogin } = useAuth()
  const navigate = useNavigate()
  const [failed, setFailed] = useState(false)

  useEffect(() => {
    completeLogin().then(
      (returnTo) => navigate(returnTo, { replace: true }),
      () => setFailed(true),
    )
  }, [completeLogin, navigate])

  if (!failed) return <Loading label={messages.auth.returning} />
  return (
    <>
      <ErrorMessage error={new Error(messages.auth.failed)} />
      <Link to="/">{messages.article.back}</Link>
    </>
  )
}
