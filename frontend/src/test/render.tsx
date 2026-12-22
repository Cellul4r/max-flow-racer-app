import type { ReactElement } from 'react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render } from '@testing-library/react'
import { MemoryRouter, type InitialEntry } from 'react-router'
import { afterEach, beforeEach, vi } from 'vitest'

/** The origin page tests send API requests to; MSW handlers listen on it. */
export const testOrigin = 'http://localhost:3000'

/** Points apiFetch at testOrigin for every test in the calling file, because Node's fetch needs absolute URLs. */
export function useTestApiOrigin() {
  beforeEach(() => vi.stubEnv('VITE_API_BASE_URL', testOrigin))
  afterEach(() => vi.unstubAllEnvs())
}

/**
 * Renders a page the way main.tsx does, with a fresh QueryClient per test so no cache leaks
 * between tests, and no retries so an error response shows at once.
 */
export function renderWithProviders(ui: ReactElement, { route = '/' }: { route?: InitialEntry | InitialEntry[] } = {}) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  // Several routes give a browser history: the last one is shown and the earlier ones are behind it.
  const entries = Array.isArray(route) ? route : [route]
  const result = render(
    <MemoryRouter initialEntries={entries} initialIndex={entries.length - 1}>
      <QueryClientProvider client={queryClient}>{ui}</QueryClientProvider>
    </MemoryRouter>,
  )
  return { ...result, queryClient }
}
