// Tableau « critère → résultat → durée ». Sans les messages d'erreur : ils sont dans le rapport HTML.
import type { FullResult, Reporter, TestCase, TestResult } from '@playwright/test/reporter'
import { mkdirSync, writeFileSync } from 'node:fs'
import { dirname } from 'node:path'

const CRITERIA = [
  'US1.1', 'US1.2', 'US1.3', 'US1.4', 'US2.1', 'US2.2', 'US2.3', 'US2.4', 'US3.1', 'US3.2', 'US3.3', 'US3.4',
  'US4.1', 'US4.2', 'US4.3', 'US5.1', 'US5.2', 'US5.3',
]

const LABELS: Record<TestResult['status'], string> = {
  passed: 'réussi',
  failed: 'échoué',
  timedOut: 'échoué (délai dépassé)',
  skipped: 'non joué',
  interrupted: 'interrompu',
}

export default class MarkdownReporter implements Reporter {
  private readonly file: string
  private readonly results = new Map<string, { title: string; result: TestResult }>()

  constructor(options: { outputFile: string }) {
    this.file = options.outputFile
  }

  onTestEnd(test: TestCase, result: TestResult) {
    this.results.set(test.title.split(' ')[0], { title: test.title, result })
  }

  onEnd(run: FullResult) {
    // Aucun test joué (« --list ») : ne pas écraser le dernier tableau.
    if (this.results.size === 0) return
    const rows = CRITERIA.map((criterion) => {
      const found = this.results.get(criterion)
      if (!found) return `| ${criterion} | | non joué | |`
      const seconds = (found.result.duration / 1000).toFixed(1)
      return `| ${criterion} | ${found.title.slice(criterion.length + 1)} | ${LABELS[found.result.status]} | ${seconds} s |`
    })
    const passed = CRITERIA.filter((criterion) => this.results.get(criterion)?.result.status === 'passed').length
    mkdirSync(dirname(this.file), { recursive: true })
    writeFileSync(
      this.file,
      [
        '# Tests d’acceptation',
        '',
        `Date : ${new Date().toISOString()}. Adresse : ${process.env.PUBLIC_URL}. Résultat de la série : ${run.status}.`,
        '',
        `**${passed} critères réussis sur ${CRITERIA.length}.**`,
        '',
        '| Critère | Test | Résultat | Durée |',
        '|---|---|---|---|',
        ...rows,
        '',
      ].join('\n'),
    )
  }
}
