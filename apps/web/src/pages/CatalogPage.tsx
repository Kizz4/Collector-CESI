import { Link, useSearchParams } from 'react-router'
import { catalogApi, type ArticleSummary } from '../api/catalog'
import { useApiData } from '../api/useApiData'
import { ErrorMessage, Loading, Notice } from '../components/feedback'
import { formatPrice } from '../format'
import { messages } from '../messages.fr'

/** Adresse du catalogue ; la page 0 et « toutes catégories » n'y apparaissent pas. */
function catalogLink(category: string, page = 0) {
  const query = new URLSearchParams()
  if (category) query.set('category', category)
  if (page > 0) query.set('page', String(page + 1))
  return query.size > 0 ? `/?${query}` : '/'
}

function Card({ article }: { article: ArticleSummary }) {
  return (
    <li className="card">
      <span className="mat">
        <img className="photo" src={article.coverPhotoUrl} alt="" loading="lazy" />
      </span>
      <p className="eyebrow">{article.category.label}</p>
      <h2 className="card-title">
        <Link to={`/articles/${article.id}`}>{article.title}</Link>
      </h2>
      <p className="card-price">
        <span className="price">{formatPrice(article.price)}</span>
        <span className="muted">
          {article.shippingCost === 0
            ? messages.article.freeShipping
            : messages.article.shippingCost(formatPrice(article.shippingCost))}
        </span>
      </p>
    </li>
  )
}

export function CatalogPage() {
  const [searchParams] = useSearchParams()
  const category = searchParams.get('category') ?? ''
  const page = Math.max(0, (Number.parseInt(searchParams.get('page') ?? '1', 10) || 1) - 1)

  const categories = useApiData('categories', catalogApi.categories)
  const articles = useApiData(`articles:${category}:${page}`, () => catalogApi.onlineArticles(category, page))
  const result = articles.data

  return (
    <>
      <div className="page-head">
        <h1>{messages.catalog.title}</h1>
        {result && <p className="muted">{messages.catalog.count(result.totalItems)}</p>}
      </div>

      {categories.data && (
        <nav className="filters" aria-label={messages.catalog.filterLabel}>
          {[{ code: '', label: messages.catalog.all }, ...categories.data].map(({ code, label }) => (
            <Link key={code} to={catalogLink(code)} aria-current={code === category ? 'true' : undefined}>
              {label}
            </Link>
          ))}
        </nav>
      )}

      {articles.loading && <Loading />}
      {articles.error && <ErrorMessage error={articles.error} onRetry={articles.reload} />}
      {result && result.items.length === 0 && (
        <Notice text={category ? messages.catalog.emptyCategory : messages.catalog.empty}>
          {(category || page > 0) && <Link to="/">{messages.catalog.seeAll}</Link>}
        </Notice>
      )}
      {result && result.items.length > 0 && (
        <>
          <ul className="grid">
            {result.items.map((article) => (
              <Card key={article.id} article={article} />
            ))}
          </ul>
          {result.totalPages > 1 && (
            <nav className="pagination" aria-label={messages.catalog.pagination}>
              {page > 0 ? (
                <Link className="button button-secondary" to={catalogLink(category, page - 1)}>
                  {messages.catalog.previous}
                </Link>
              ) : (
                <span />
              )}
              <span>{messages.catalog.page(page + 1, result.totalPages)}</span>
              {page + 1 < result.totalPages ? (
                <Link className="button button-secondary" to={catalogLink(category, page + 1)}>
                  {messages.catalog.next}
                </Link>
              ) : (
                <span />
              )}
            </nav>
          )}
        </>
      )}
    </>
  )
}
