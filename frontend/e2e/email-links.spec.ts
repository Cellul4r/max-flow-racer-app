import { expect, test } from '@playwright/test'
import { mockHostLogin } from './auth-helpers'

test.describe('Email reset & confirmation journeys (WEB-12e)', () => {
  test('requests a reset link from /login Forgot password? and shows neutral confirmation', async ({ page }) => {
    await page.route('**/api/accounts/me', route => route.fulfill({ status: 401, json: { message: 'Please log in first.' } }))
    await page.route('**/api/login/methods', route => route.fulfill({ json: { google: false } }))
    await page.route('**/api/forgot-password', async route => {
      expect(route.request().postDataJSON()).toEqual({ email: 'ann@school.com' })
      await route.fulfill({ status: 204 })
    })

    await page.goto('/login')
    await page.getByLabel('Email').fill('ann@school.com')
    await page.getByRole('link', { name: 'Forgot password?' }).click()

    await expect(page).toHaveURL(/\/forgot-password$/)
    await expect(page.getByLabel('Email')).toHaveValue('ann@school.com')
    await page.getByRole('button', { name: 'Send reset link' }).click()

    await expect(
      page.getByText('If an account exists for ann@school.com, we sent a link to choose a new password. Check your inbox.'),
    ).toBeVisible()
  })

  test('strips #token on /new-password, resets password to /login, and handles expired 410 links', async ({ page }) => {
    let tokenSeen: string | null = null
    await page.route('**/api/accounts/me', route => route.fulfill({ status: 401, json: { message: 'Please log in first.' } }))
    await page.route('**/api/login/methods', route => route.fulfill({ json: { google: false } }))
    await page.route('**/api/new-password', async route => {
      const body = route.request().postDataJSON() as { token: string; newPassword: string }
      tokenSeen = body.token
      if (body.token === 'expired-token') {
        await route.fulfill({ status: 410, json: { message: 'This link expired.' } })
        return
      }
      await route.fulfill({ status: 204 })
    })

    await page.goto('/new-password#fresh-reset-token')
    await expect(page.getByRole('heading', { name: 'Choose a new password' })).toBeVisible()
    await expect.poll(() => new URL(page.url()).hash).toBe('')

    await page.getByLabel('New password', { exact: true }).fill('Strong-pass-9!')
    await page.getByRole('button', { name: 'Save new password' }).click()

    await expect(page).toHaveURL(/\/login$/)
    await expect(
      page.getByText('Password updated. All devices were logged out. Log in with your new password.'),
    ).toBeVisible()
    expect(tokenSeen).toBe('fresh-reset-token')

    await page.goto('/new-password#expired-token')
    await expect(page.getByRole('heading', { name: 'Choose a new password' })).toBeVisible()
    await page.getByLabel('New password', { exact: true }).fill('Strong-pass-9!')
    await page.getByRole('button', { name: 'Save new password' }).click()

    await expect(page.getByRole('heading', { name: "This link doesn't work anymore" })).toBeVisible()
    await expect(page.getByRole('link', { name: 'Request a new link' })).toBeVisible()
  })

  test('never confirms /confirm-email on open and works without a login once clicked', async ({ page }) => {
    let confirmCalls = 0
    await page.route('**/api/accounts/me', route => route.fulfill({ status: 401, json: { message: 'Please log in first.' } }))
    await page.route('**/api/confirm-email', async route => {
      confirmCalls += 1
      expect(route.request().postDataJSON()).toEqual({ token: 'confirm-secret' })
      await route.fulfill({ status: 204 })
    })

    await page.goto('/confirm-email#confirm-secret')
    const confirmButton = page.getByRole('button', { name: 'Confirm my email' })
    await expect(confirmButton).toBeVisible()
    await expect.poll(() => new URL(page.url()).hash).toBe('')
    expect(confirmCalls).toBe(0)

    await confirmButton.click()
    await expect(page.getByText("Your email is confirmed. You're all set.")).toBeVisible()
    expect(confirmCalls).toBe(1)
  })

  test('shows unconfirmed-email reminder on /host/games, lets host fix mistyped email, and hides it on projector screen', async ({ page }) => {
    await mockHostLogin(page, { email: 'annn@school.com', emailConfirmed: false, hasPassword: true })
    await page.route('**/api/game-configurations', route => route.fulfill({ json: [] }))
    await page.route('**/api/accounts/me/email', async route => {
      const body = route.request().postDataJSON() as { email: string; currentPassword: string }
      await route.fulfill({
        json: {
          email: body.email,
        },
      })
    })
    await page.route('**/api/sessions/10', route => route.fulfill({
      json: {
        id: 10,
        joinCode: '039465',
        title: 'Classroom Race',
        state: 'LOBBY',
        launchedAt: '2026-12-27T10:00:00Z',
        mode: 'GUIDED',
        difficulty: 'EASY',
        penaltiesEnabled: false,
        spectatingEnabled: true,
        rounds: [{ roundNumber: 1, timeLimitMinutes: 5, state: 'PENDING' }],
        serverTime: '2026-12-27T10:00:00Z',
        openUntil: '2026-12-27T18:00:00Z',
      },
    }))
    await page.routeWebSocket('**/api/live', ws => {
      ws.onMessage(raw => {
        if (typeof raw === 'string' && raw.startsWith('CONNECT')) {
          ws.send('CONNECTED\nversion:1.2\nheart-beat:0,0\n\n\0')
        }
      })
    })
    await page.route('**/api/sessions/10/players', route => route.fulfill({ json: [] }))

    await page.goto('/host/games')
    const banner = page.getByTestId('unconfirmed-email-banner')
    await expect(banner).toBeVisible()
    await expect(banner).toContainText('annn@school.com')

    await page.getByRole('button', { name: 'Correct email' }).click()
    await page.getByLabel('New email').fill('ann@school.com')
    await page.getByLabel('Current password', { exact: true }).fill('Right-pass-1!')
    await page.getByRole('button', { name: 'Save email' }).click()

    await expect(page.getByText('Email updated to ann@school.com. We sent a confirmation link there.')).toBeVisible()
    await expect(banner).toContainText('ann@school.com')

    await page.goto('/host/sessions/10')
    await expect(page.getByText('039 465')).toBeVisible()
    await expect(page.getByTestId('unconfirmed-email-banner')).toHaveCount(0)
  })
})
