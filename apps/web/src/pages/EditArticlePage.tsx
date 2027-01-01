import { Link, useNavigate, useParams } from 'react-router'
import { catalogApi } from '../api/catalog'
import { useApiData } from '../api/useApiData'
import { useAccount } from '../auth/authContext'
import { ArticleForm } from '../components/ArticleForm'
import { ErrorMessage, Loading, Notice } from '../components/feedback'
import { PrivatePhoto } from '../components/PrivatePhoto'
import { Reasons } from '../components/Reasons'
import { messages } from '../messages.fr'

const amountText = (amount: number) => String(amount).replace('.', ',')

export function EditArticlePage() {
  const { articleId = '' } = useParams()
  const { accessToken } = useAccount()
  const navigate = useNavigate()
  const { data: article, error, loading, reload } = useApiData(articleId, () =>
    catalogApi.myArticle(articleId, accessToken),
  )
  const back = <Link to="/mes-articles">{messages.nav.mine}</Link>

  if (loading) return <Loading />
  if (!article) {
    return (
      <>
        <ErrorMessage error={error!} onRetry={reload} />
        {back}
      </>
    )
  }
  if (article.status !== 'REJECTED') {
    return (
      <Notice title={article.title} text={messages.form.notRejected}>
        {back}
      </Notice>
    )
  }

  return (
    <div className="narrow">
      <h1>{messages.form.editTitle}</h1>
      <Reasons article={article} title={messages.form.refusedBecause} />
      <h2>{messages.form.currentPhotos}</h2>
      <ul className="previews">
        {article.photoUrls.map((url, index) => (
          <li className="preview" key={url}>
            <span className="mat">
              <PrivatePhoto url={url} token={accessToken} alt={messages.article.photoAlt(article.title, index + 1)} />
            </span>
          </li>
        ))}
      </ul>
      <ArticleForm
        initial={{
          title: article.title,
          categoryCode: article.category.code,
          price: amountText(article.price),
          shippingCost: amountText(article.shippingCost),
          description: article.description,
        }}
        photosNote={messages.form.photosReplace}
        submitLabel={messages.form.resubmit}
        cancelTo="/mes-articles"
        onSubmit={async (input, photos) => {
          await catalogApi.correct(article.id, input, photos, accessToken)
          await navigate('/mes-articles', { state: { submitted: true } })
        }}
      />
    </div>
  )
}
