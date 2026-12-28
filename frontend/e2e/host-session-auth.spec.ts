import { expect, test } from '@playwright/test'
import { mockHostLogin } from './auth-helpers'

const easyGraph = {
  nodes: [1, 2, 3, 4, 5].map(id => ({ id, label: id === 1 ? 'S' : id === 5 ? 'T' : String(id) })),
  edges: [[1, 2, 9], [2, 3, 3], [3, 4, 4], [4, 5, 9], [2, 4, 7], [3, 5, 7]]
    .map(([from, to, capacity], index) => ({ id: index + 1, from, to, capacity })),
  source: 1,
  sink: 5,
}

const savedConfig = {
  id: 41,
  revision: 0,
  title: 'Flow Draft Kept',
  difficulty: 'EASY',
  mode: 'GUIDED',
  penaltiesEnabled: false,
  spectatingEnabled: true,
  createdAt: '2026-12-27T10:00:00Z',
  updatedAt: '2026-12-27T10:00:00Z',
  rounds: [{ roundNumber: 1, timeLimitMinutes: 12, problemId: 70 }],
}

test.describe('Host session resilience & account management (WEB-12b, WEB-12c, WEB-12d)', () => {
  test('recovers mid-edit on 401 without losing typed game title', async ({ page }) => {
    await mockHostLogin(page)
    await page.route('**/api/problem-previews', route => route.fulfill({
      json: { difficulty: 'EASY', generatorVersion: 'dag-v1', requestedSeed: '1', graph: easyGraph },
    }))
    await page.route('**/api/problems/70', route => route.fulfill({
      json: { id: 70, difficulty: 'EASY', generatorVersion: 'dag-v1', graph: easyGraph },
    }))

    let createAttempts = 0
    let postedTitle: string | null = null
    await page.route('**/api/game-configurations', route => {
      if (route.request().method() !== 'POST') {
        return route.fulfill({ json: createAttempts >= 2 ? [savedConfig] : [] })
      }
      createAttempts += 1
      if (createAttempts === 1) {
        return route.fulfill({ status: 401, json: { message: 'Please log in first.' } })
      }
      const body = route.request().postDataJSON() as { title?: string }
      postedTitle = body.title ?? null
      return route.fulfill({ status: 201, json: savedConfig })
    })
    await page.route('**/api/game-configurations/41', route => route.fulfill({ json: savedConfig }))
    await page.route('**/api/login', route => route.fulfill({
      json: {
        email: 'ann@school.com',
        emailConfirmed: true,
        hasPassword: true,
        loginEndsAt: '2026-12-27T18:00:00Z',
        canExtend: true,
        serverTime: '2026-12-27T10:00:00Z',
      },
    }))

    await page.goto('/host/games/new')
    const titleInput = page.getByLabel('Title')
    await expect(titleInput).toBeVisible()
    await titleInput.fill('Flow Draft Kept')
    await page.getByRole('button', { name: 'Save' }).click()

    await expect(page.getByRole('heading', { name: 'Log in again to continue' })).toBeVisible()
    await expect(titleInput).toHaveValue('Flow Draft Kept')

    await page.getByRole('dialog').getByLabel('Password', { exact: true }).fill('Correct-pass-1!')
    await page.getByRole('button', { name: 'Log in and continue' }).click()

    await expect(page).toHaveURL(/\/host\/games$/)
    await expect(page.getByText('Flow Draft Kept')).toBeVisible()
    expect(postedTitle).toBe('Flow Draft Kept')
    expect(createAttempts).toBe(2)
  })

  test('lets the host Cancel or Go to log in from ReauthDialog', async ({ page }) => {
    await mockHostLogin(page)
    await page.route('**/api/problem-previews', route => route.fulfill({
      json: { difficulty: 'EASY', generatorVersion: 'dag-v1', requestedSeed: '1', graph: easyGraph },
    }))
    await page.route('**/api/game-configurations', route => {
      if (route.request().method() === 'POST') {
        return route.fulfill({ status: 401, json: { message: 'Please log in first.' } })
      }
      return route.fulfill({ json: [] })
    })

    await page.goto('/host/games/new')
    const titleInput = page.getByLabel('Title')
    await expect(titleInput).toBeVisible()
    await titleInput.fill('Unsaved Title Still Here')
    await page.getByRole('button', { name: 'Save' }).click()

    await expect(page.getByRole('heading', { name: 'Log in again to continue' })).toBeVisible()
    await page.getByRole('button', { name: 'Cancel' }).click()
    await expect(page.getByRole('heading', { name: 'Log in again to continue' })).toBeHidden()
    await expect(titleInput).toHaveValue('Unsaved Title Still Here')

    await page.getByRole('button', { name: 'Save' }).click()
    await expect(page.getByRole('heading', { name: 'Log in again to continue' })).toBeVisible()
    await page.getByRole('button', { name: 'Go to log in' }).click()
    await expect(page).toHaveURL(/\/login$/)
  })

  test('warns within 10 minutes of expiry and extends login on Stay logged in', async ({ page }) => {
    const now = Date.now()
    await mockHostLogin(page, {
      serverTime: new Date(now).toISOString(),
      loginEndsAt: new Date(now + 6 * 60_000).toISOString(),
      canExtend: true,
    })
    await page.route('**/api/game-configurations', route => route.fulfill({ json: [] }))
    await page.route('**/api/login/extend', route => route.fulfill({
      json: {
        email: 'ann@school.com',
        emailConfirmed: true,
        hasPassword: true,
        serverTime: new Date(now).toISOString(),
        loginEndsAt: new Date(now + 120 * 60_000).toISOString(),
        canExtend: false,
      },
    }))

    await page.goto('/host/games')
    const banner = page.getByTestId('login-expiry-notice')
    await expect(banner).toBeVisible()

    await page.getByRole('button', { name: 'Stay logged in' }).click()
    await expect(banner).toBeHidden()
  })

  test('opens /host/account from header and changes password for password hosts', async ({ page }) => {
    await mockHostLogin(page)
    await page.route('**/api/game-configurations', route => route.fulfill({ json: [] }))
    await page.route('**/api/accounts/me/password', route => route.fulfill({
      json: {
        email: 'ann@school.com',
        emailConfirmed: true,
        hasPassword: true,
        loginEndsAt: '2026-12-27T18:00:00Z',
        canExtend: true,
        serverTime: '2026-12-27T10:00:00Z',
      },
    }))

    await page.goto('/host/games')
    await page.getByRole('link', { name: 'Account' }).click()
    await expect(page).toHaveURL(/\/host\/account$/)
    await expect(page.getByRole('heading', { name: 'Account' })).toBeVisible()

    await page.getByLabel('Current password').fill('Old-pass-1!')
    await page.getByLabel('New password').fill('New-strong-pass-2!')
    await page.getByRole('button', { name: 'Update password' }).click()

    await expect(page.getByText('Password updated. Other devices have been logged out.')).toBeVisible()
  })

  test('lets a Google-only host request a Choose a password link on /host/account', async ({ page }) => {
    await mockHostLogin(page, {
      email: 'google-host@school.com',
      hasPassword: false,
    })
    await page.route('**/api/forgot-password', async route => {
      expect(route.request().postDataJSON()).toEqual({ email: 'google-host@school.com' })
      await route.fulfill({ status: 204 })
    })

    await page.goto('/host/account')
    await expect(page.getByRole('heading', { name: 'Account' })).toBeVisible()
    await expect(page.getByLabel('Current password')).toHaveCount(0)

    await page.getByRole('button', { name: 'Choose a password' }).click()
    await expect(
      page.getByText('We sent a link to google-host@school.com to choose a password. Check your inbox.'),
    ).toBeVisible()
  })
})
