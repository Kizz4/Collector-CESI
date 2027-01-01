import { Link, Route, Routes } from 'react-router'
import { RequireRole } from './auth/RequireRole'
import { Notice } from './components/feedback'
import { Layout } from './components/Layout'
import { CALLBACK_PATH } from './config'
import { messages } from './messages.fr'
import { ArticlePage } from './pages/ArticlePage'
import { CallbackPage } from './pages/CallbackPage'
import { CatalogPage } from './pages/CatalogPage'
import { EditArticlePage } from './pages/EditArticlePage'
import { MyArticlesPage } from './pages/MyArticlesPage'
import { ReviewPage } from './pages/ReviewPage'
import { SellPage } from './pages/SellPage'

export function App() {
  return (
    <Routes>
      <Route element={<Layout />}>
        <Route index element={<CatalogPage />} />
        <Route path="/articles/:articleId" element={<ArticlePage />} />
        <Route path={CALLBACK_PATH} element={<CallbackPage />} />
        <Route element={<RequireRole need="SELLER" />}>
          <Route path="/vendre" element={<SellPage />} />
          <Route path="/mes-articles" element={<MyArticlesPage />} />
          <Route path="/mes-articles/:articleId/corriger" element={<EditArticlePage />} />
        </Route>
        <Route element={<RequireRole need="ADMIN" />}>
          <Route path="/a-verifier" element={<ReviewPage />} />
        </Route>
        <Route
          path="*"
          element={
            <Notice title={messages.notFound.title} text={messages.notFound.text}>
              <Link to="/">{messages.article.back}</Link>
            </Notice>
          }
        />
      </Route>
    </Routes>
  )
}
