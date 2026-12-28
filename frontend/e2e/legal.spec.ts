import { expect, test } from '@playwright/test'
import { contrastFailures, theme } from './theme-helpers'

test.describe('Privacy policy & Terms of use pages', () => {
  test('home, login, and register link to /privacy and /terms cleanly', async ({ page }) => {
    await page.route('**/api/accounts/me', route => route.fulfill({ status: 401, json: { message: 'Please log in first.' } }))
    await page.route('**/api/login/methods', route => route.fulfill({ json: { google: false } }))

    await page.goto('/')
    const footer = page.getByRole('contentinfo')
    await expect(footer.getByRole('link', { name: 'Privacy policy' })).toHaveAttribute('href', '/privacy')
    await expect(footer.getByRole('link', { name: 'Terms of use' })).toHaveAttribute('href', '/terms')

    await footer.getByRole('link', { name: 'Privacy policy' }).click()
    await expect(page).toHaveURL(/\/privacy$/)
    await expect(page.getByRole('heading', { name: 'Privacy Policy' })).toBeVisible()

    await page.getByRole('link', { name: 'Terms of use' }).click()
    await expect(page).toHaveURL(/\/terms$/)
    await expect(page.getByRole('heading', { name: 'Terms of Use' })).toBeVisible()

    await page.goto('/login')
    await expect(page.getByRole('navigation', { name: 'Legal' }).getByRole('link', { name: 'Privacy policy' })).toHaveAttribute('href', '/privacy')
    await expect(page.getByRole('navigation', { name: 'Legal' }).getByRole('link', { name: 'Terms of use' })).toHaveAttribute('href', '/terms')

    await page.goto('/register')
    await expect(page.getByRole('navigation', { name: 'Legal' }).getByRole('link', { name: 'Privacy policy' })).toHaveAttribute('href', '/privacy')
    await expect(page.getByRole('navigation', { name: 'Legal' }).getByRole('link', { name: 'Terms of use' })).toHaveAttribute('href', '/terms')
  })

  for (const width of [320, 390, 1440]) {
    test(`/privacy and /terms pass contrast and fit without horizontal scroll at ${width}px`, async ({ page }) => {
      await page.setViewportSize({ width, height: 844 })
      await page.emulateMedia({ reducedMotion: 'reduce' })

      for (const path of ['/privacy', '/terms']) {
        await page.goto(path)
        await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
        expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)

        for (const dark of [false, true]) {
          await theme(page, dark)
          await page.waitForFunction(() => document.getAnimations().every(animation => animation.playState === 'finished'))
          expect(await contrastFailures(page.locator('h1, h2, main p, main li, main a, footer a'))).toEqual([])
        }
        await theme(page, false)
      }
    })
  }
})
