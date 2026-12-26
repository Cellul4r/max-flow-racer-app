import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterAll, afterEach, beforeAll } from 'vitest'
import { server } from './server'

// jsdom has no ResizeObserver; Radix's switch and radio group measure themselves with it.
// Nothing is laid out in jsdom, so an observer that never reports is faithful enough.
globalThis.ResizeObserver ??= class {
  observe() {}
  unobserve() {}
  disconnect() {}
}

// Nor IntersectionObserver, which InfoTip uses to close once its "i" scrolls away. jsdom never
// scrolls, so an observer that never reports is faithful; the browser journeys test the closing.
globalThis.IntersectionObserver ??= class {
  readonly root = null
  readonly rootMargin = '0px'
  readonly scrollMargin = '0px'
  readonly thresholds = [0]
  observe() {}
  unobserve() {}
  disconnect() {}
  takeRecords() { return [] }
}

beforeAll(() => server.listen({ onUnhandledFrame: 'error' }))
afterEach(() => {
  cleanup()
  server.resetHandlers()
  document.documentElement.classList.remove('dark')
  localStorage.removeItem('mfr-theme')
  sessionStorage.removeItem('mfr-practice')
})
afterAll(() => server.close())
