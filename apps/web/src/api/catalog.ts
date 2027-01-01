import type { components } from './generated/catalog'
import { request } from './http'

type Schemas = components['schemas']
export type Category = Schemas['Category']
export type ArticlePage = Schemas['ArticlePage']
export type ArticleSummary = Schemas['ArticleSummary']
export type Article = Schemas['Article']
export type SellerArticle = Schemas['SellerArticle']
export type ReviewArticle = Schemas['ReviewArticle']
export type ArticleInput = Schemas['ArticleInput']
export type Decision = Schemas['Decision']

export const PAGE_SIZE = 12

const article = (id: string) => encodeURIComponent(id)

function articleForm(input: Partial<ArticleInput>, photos: File[]): FormData {
  const form = new FormData()
  form.append('article', new Blob([JSON.stringify(input)], { type: 'application/json' }))
  photos.forEach((photo) => form.append('photos', photo))
  return form
}

export const catalogApi = {
  categories: () => request<Category[]>('/categories'),

  onlineArticles: (category: string, page: number) => {
    const query = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE) })
    if (category) query.set('category', category)
    return request<ArticlePage>(`/articles?${query}`)
  },

  onlineArticle: (id: string) => request<Article>(`/articles/${article(id)}`),

  myArticles: (token: string) => request<SellerArticle[]>('/me/articles', { token }),

  myArticle: (id: string, token: string) => request<SellerArticle>(`/me/articles/${article(id)}`, { token }),

  submit: (input: Partial<ArticleInput>, photos: File[], token: string) =>
    request<SellerArticle>('/articles', { method: 'POST', body: articleForm(input, photos), token }),

  correct: (id: string, input: Partial<ArticleInput>, photos: File[], token: string) =>
    request<SellerArticle>(`/me/articles/${article(id)}`, { method: 'PUT', body: articleForm(input, photos), token }),

  toReview: (token: string) => request<ReviewArticle[]>('/admin/articles/needs-review', { token }),

  decide: (id: string, decision: Decision, token: string) =>
    request<ReviewArticle>(`/admin/articles/${article(id)}/decision`, {
      method: 'POST',
      body: JSON.stringify(decision),
      headers: { 'Content-Type': 'application/json' },
      token,
    }),

  withdraw: (id: string, comment: string, token: string) =>
    request<ReviewArticle>(`/admin/articles/${article(id)}/withdrawal`, {
      method: 'POST',
      body: JSON.stringify({ comment }),
      headers: { 'Content-Type': 'application/json' },
      token,
    }),
}
