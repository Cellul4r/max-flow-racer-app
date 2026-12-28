import { expect, test, type Page } from '@playwright/test'
import { contrastFailures, theme } from './theme-helpers'

// Fixture-backed: page.route answers the auth API, checking redirects, form flows, Google branding/errors,
// in-app browser notice, and light/dark contrast at 390px and 1440px.

async function settled(page: Page) {
  await page.waitForFunction(() => document.getAnimations().every(animation => animation.playState === 'finished'))
}

test('unauthenticated host redirects to /login, registers, logs in back to destination, and logs out', async ({ page }) => {
  let loggedIn = false
  await page.route('**/api/accounts/me', route => {
    if (!loggedIn) {
      return route.fulfill({ status: 401, json: { message: 'Please log in first.' } })
    }
    return route.fulfill({
      json: {
        email: 'ann@school.com',
        emailConfirmed: true,
        hasPassword: true,
        loginEndsAt: '2026-12-27T18:00:00Z',
        canExtend: true,
        serverTime: '2026-12-27T10:00:00Z',
      },
    })
  })
  await page.route('**/api/login/methods', route => route.fulfill({ json: { google: false } }))
  await page.route('**/api/accounts', async route => {
    expect(route.request().postDataJSON()).toEqual({ email: 'ann@school.com', password: 'blue-river7' })
    await route.fulfill({ status: 201, json: { email: 'ann@school.com' } })
  })
  await page.route('**/api/login', async route => {
    expect(route.request().postDataJSON()).toEqual({ email: 'ann@school.com', password: 'blue-river7' })
    loggedIn = true
    await route.fulfill({
      json: {
        email: 'ann@school.com',
        emailConfirmed: true,
        hasPassword: true,
        loginEndsAt: '2026-12-27T18:00:00Z',
        canExtend: true,
        serverTime: '2026-12-27T10:00:00Z',
      },
    })
  })
  await page.route('**/api/logout', route => {
    loggedIn = false
    return route.fulfill({ status: 204 })
  })
  await page.route('**/api/problem-previews', route => route.fulfill({
    json: {
      difficulty: 'EASY',
      generatorVersion: 'dag-v1',
      requestedSeed: '1',
      graph: {
        nodes: [1, 2, 3, 4, 5].map(id => ({ id, label: id === 1 ? 'S' : id === 5 ? 'T' : String(id) })),
        edges: [[1, 2, 9], [2, 3, 3], [3, 4, 4], [4, 5, 9], [2, 4, 7], [3, 5, 7]]
          .map(([from, to, capacity], index) => ({ id: index + 1, from, to, capacity })),
        source: 1,
        sink: 5,
      },
    },
  }))

  await page.goto('/host/games/new')
  await expect(page).toHaveURL(/\/login$/)
  await expect(page.getByRole('heading', { level: 1, name: 'Log in' })).toBeVisible()
  await expect(page.getByRole('link', { name: 'Log in with Google' })).toHaveCount(0)

  await page.getByRole('link', { name: 'Create an account' }).click()
  await expect(page).toHaveURL(/\/register$/)
  await expect(page.getByRole('heading', { level: 1, name: 'Create an account' })).toBeVisible()

  await page.getByLabel('Email').fill(' Ann@School.com ')
  await page.getByLabel('Password', { exact: true }).fill('blue-river7')
  await page.getByRole('button', { name: 'Create account' }).click()

  await expect(page).toHaveURL(/\/login$/)
  await expect(page.getByRole('heading', { level: 1, name: 'Log in' })).toBeVisible()
  await expect(page.getByRole('status')).toContainText('Account created for ann@school.com.')
  await expect(page.getByLabel('Email')).toHaveValue('ann@school.com')

  await page.getByLabel('Password', { exact: true }).fill('blue-river7')
  await page.getByRole('button', { name: 'Log in' }).click()

  await expect(page).toHaveURL(/\/host\/games\/new$/)
  await expect(page.getByRole('heading', { level: 1, name: 'New game' })).toBeVisible({ timeout: 15_000 })

  await page.getByRole('button', { name: 'Log out' }).click()
  await expect(page).toHaveURL(/\/login$/)
  await expect(page.getByRole('status')).toContainText("You've been logged out.")
})

for (const width of [390, 1440]) {
  test(`login and register pages with Google button pass contrast and fit at ${width}px`, async ({ page, browserName }, testInfo) => {
    await page.setViewportSize({ width, height: 900 })
    await page.emulateMedia({ reducedMotion: 'reduce' })
    await page.route('**/api/accounts/me', route => route.fulfill({ status: 401, json: { message: 'Please log in first.' } }))
    await page.route('**/api/login/methods', route => route.fulfill({ json: { google: true } }))

    for (const [path, googleLabel] of [
      ['/login?google=use-password', 'Log in with Google'],
      ['/register', 'Continue with Google'],
    ] as const) {
      await page.goto(path)
      const googleLink = page.getByRole('link', { name: googleLabel })
      await expect(googleLink).toBeVisible()
      await expect(googleLink).toHaveAttribute('href', '/api/login/google')
      expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)

      for (const dark of [false, true]) {
        await theme(page, dark)
        await settled(page)
        expect(await contrastFailures(page.locator('main h1, main label, main p, main li, main button, main a'))).toEqual([])
        if (browserName === 'chromium') {
          const slug = path.replaceAll('/', '_').replaceAll('?', '_')
          await page.screenshot({ path: testInfo.outputPath(`auth${slug}-${dark ? 'dark' : 'light'}-${width}.png`) })
        }
      }
      if (path === '/register') {
        // Partially passed + unmet password checklist rows must also pass contrast in both themes.
        await page.getByLabel('Password', { exact: true }).fill('abcdefgh')
        await page.getByRole('button', { name: 'Create account' }).click()
        await expect(page.locator('[data-rule="minLength"]')).toHaveAttribute('data-state', 'passed')
        await expect(page.locator('[data-rule="hasNumber"]')).toHaveAttribute('data-state', 'failed')
        for (const dark of [false, true]) {
          await theme(page, dark)
          await settled(page)
          expect(await contrastFailures(page.locator('main h1, main label, main p, main li, main button, main a'))).toEqual([])
        }
      }
      await theme(page, false)
    }
  })
}

test('shows exact Google login reason messages and in-app browser warning', async ({ browser }) => {
  const desktop = await browser.newContext()
  const page = await desktop.newPage()
  await page.route('**/api/accounts/me', route => route.fulfill({ status: 401, json: { message: 'Please log in first.' } }))
  await page.route('**/api/login/methods', route => route.fulfill({ json: { google: true } }))

  await page.goto('/login?google=email-not-confirmed')
  await expect(page.getByRole('alert')).toContainText("Google hasn't confirmed your email yet. Please register with a password.")

  await page.goto('/login?google=failed')
  await expect(page.getByRole('alert')).toContainText("Logging in with Google didn't work. Please try again.")

  await page.goto('/login?google=cancelled')
  await expect(page.getByRole('alert')).toHaveCount(0)
  await desktop.close()

  const inApp = await browser.newContext({
    userAgent: 'Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 [FBAN/FBIOS]',
  })
  const inAppPage = await inApp.newPage()
  await inAppPage.route('**/api/accounts/me', route => route.fulfill({ status: 401, json: { message: 'Please log in first.' } }))
  await inAppPage.route('**/api/login/methods', route => route.fulfill({ json: { google: true } }))

  await inAppPage.goto('/login')
  await expect(inAppPage.getByText('Open this page in your normal browser.')).toBeVisible()
  await expect(inAppPage.getByRole('link', { name: 'Log in with Google' })).toHaveCount(0)
  await inApp.close()
})
