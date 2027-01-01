import { defineConfig, devices } from '@playwright/test'

const reports = '../../reports/acceptance'

export default defineConfig({
  testDir: './tests',
  // Un seul à la fois : US1.4 arrête le contrôle, dont tous les autres ont besoin.
  workers: 1,
  fullyParallel: false,
  forbidOnly: Boolean(process.env.CI),
  retries: 0,
  timeout: 120_000,
  expect: { timeout: 15_000 },
  outputDir: `${reports}/artifacts`,
  reporter: [
    ['list'],
    ['html', { outputFolder: `${reports}/html`, open: 'never' }],
    ['./lib/markdown-reporter.ts', { outputFile: `${import.meta.dirname}/${reports}/results.md` }],
  ],
  use: {
    ...devices['Desktop Chrome'],
    baseURL: process.env.PUBLIC_URL,
    locale: 'fr-FR',
    // Autorité de certification propre au cluster, que le navigateur ne connaît pas. Les appels
    // directs à l'API, eux, la vérifient (NODE_EXTRA_CA_CERTS).
    ignoreHTTPSErrors: true,
    // Une trace enregistre les jetons.
    trace: 'off',
    video: 'off',
    screenshot: 'only-on-failure',
  },
})
