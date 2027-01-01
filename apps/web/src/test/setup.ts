import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterEach, vi } from 'vitest'

// jsdom n'a pas les adresses blob:.
URL.createObjectURL = () => 'blob:apercu'
URL.revokeObjectURL = () => {}

// Sans les globales de Vitest, Testing Library ne démonte pas seul le rendu d'un test à l'autre.
afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
  sessionStorage.clear()
})
