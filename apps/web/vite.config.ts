import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'
import { mockApiPlugin } from './src/mock/devServer.ts'

export default defineConfig(({ mode }) => ({
  // Le plugin de données simulées n'existe que pour « vite --mode mock » : rien n'en part au build.
  plugins: [react(), mode === 'mock' && mockApiPlugin()],
  server: { port: 5173, strictPort: true },
  // Aucune ressource en data: : la CSP ne l'autorise pas.
  build: { assetsInlineLimit: 0 },
  test: {
    environment: 'jsdom',
    environmentOptions: { jsdom: { url: 'http://localhost/' } },
    setupFiles: ['./src/test/setup.ts'],
    include: ['src/**/*.test.{ts,tsx}'],
    reporters: ['default', ['junit', { outputFile: 'test-results/vitest.xml' }]],
    coverage: {
      provider: 'v8',
      include: ['src/**/*.{ts,tsx}'],
      exclude: ['src/api/generated/**', 'src/**/*.test.{ts,tsx}', 'src/test/**', 'src/mock/devServer.ts', 'src/main.tsx'],
      reporter: ['text', 'lcovonly'],
      // Les mêmes seuils que les services (docs/process/test-strategy.md, §4).
      thresholds: { lines: 80, branches: 70 },
    },
  },
}))
