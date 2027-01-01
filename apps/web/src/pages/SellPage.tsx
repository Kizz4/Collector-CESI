import { useNavigate } from 'react-router'
import { catalogApi } from '../api/catalog'
import { useAccount } from '../auth/authContext'
import { ArticleForm } from '../components/ArticleForm'
import { messages } from '../messages.fr'

export function SellPage() {
  const { accessToken } = useAccount()
  const navigate = useNavigate()

  return (
    <div className="narrow">
      <h1>{messages.form.sellTitle}</h1>
      <p className="lead">{messages.form.sellIntro}</p>
      <ArticleForm
        submitLabel={messages.form.submit}
        cancelTo="/mes-articles"
        onSubmit={async (input, photos) => {
          await catalogApi.submit(input, photos, accessToken)
          await navigate('/mes-articles', { state: { submitted: true } })
        }}
      />
    </div>
  )
}
