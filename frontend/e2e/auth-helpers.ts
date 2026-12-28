import type { Page } from '@playwright/test'
import type { LoginResponse } from '../src/api/generated/models'

/** Stubs an authenticated host session for fixture-backed Playwright host specs. */
export async function mockHostLogin(page: Page, overrides: Partial<LoginResponse> = {}) {
  await page.route('**/api/accounts/me', route => route.fulfill({
    json: {
      email: 'ann@school.com',
      emailConfirmed: true,
      hasPassword: true,
      loginEndsAt: '2026-12-27T18:00:00Z',
      canExtend: true,
      serverTime: '2026-12-27T10:00:00Z',
      ...overrides,
    },
  }))
  await page.route('**/api/logout', route => route.fulfill({ status: 204 }))
}
