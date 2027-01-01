import type { Plugin } from 'vite'

/** Répond à /api dans le serveur de développement (« vite --mode mock »). N'existe pas au build. */
export function mockApiPlugin(): Plugin {
  return {
    name: 'collector-mock-api',
    apply: 'serve',
    async configureServer(server) {
      const { createMockApi } = (await server.ssrLoadModule('/src/mock/mockApi.ts')) as typeof import('./mockApi')
      const handle = createMockApi()
      server.middlewares.use(async (req, res, next) => {
        if (!req.url?.startsWith('/api/')) return next()
        try {
          const chunks: Buffer[] = []
          for await (const chunk of req) chunks.push(chunk as Buffer)
          const contentType = req.headers['content-type'] ?? ''
          let body: FormData | string | null = null
          if (chunks.length > 0) {
            const raw = new Request('http://mock', {
              method: 'POST',
              headers: { 'content-type': contentType },
              body: new Uint8Array(Buffer.concat(chunks)),
            })
            body = contentType.startsWith('multipart/') ? await raw.formData() : await raw.text()
          }
          const response = await handle({
            method: req.method ?? 'GET',
            url: req.url,
            token: req.headers.authorization?.replace('Bearer ', ''),
            body,
          })
          res.statusCode = response.status
          res.setHeader('Content-Type', response.type)
          res.end(
            typeof response.body === 'string' ? response.body : Buffer.from(await response.body.arrayBuffer()),
          )
        } catch (error) {
          next(error)
        }
      })
    },
  }
}
