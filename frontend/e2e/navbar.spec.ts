import { expect, test } from '@playwright/test'
import { mockHostLogin } from './auth-helpers'
import { contrastFailures, theme } from './theme-helpers'

// Fixture-backed: page.route answers the HTTP API.
for (const width of [320, 390, 640, 1440]) {
  test(`Join game fits in every navbar at ${width}px`, async ({ page, browserName }, testInfo) => {
    await page.setViewportSize({ width, height: 700 })
    await page.emulateMedia({ reducedMotion: 'reduce' })
    await mockHostLogin(page)
    await page.route('**/api/game-configurations*', route => route.fulfill({ json: [] }))
    await page.route('**/api/seats/me', route => route.fulfill({ status: 401, json: { message: 'Not in a game' } }))

    for (const path of ['/', '/no-such-page', '/host/games']) {
      await page.goto(path)
      const header = page.getByRole('banner')
      const menu = page.getByRole('button', { name: 'Open navigation menu' })
      await expect(header).toBeVisible()
      if (await menu.isVisible()) await menu.click()
      const join = header.getByRole('link', { name: 'Join game' })
      await expect(join).toBeInViewport({ ratio: 1 })
      if (path === '/host/games') {
        // Right beside My games, or right below it in a phone's menu.
        const [games, next] = await Promise.all([header.getByRole('link', { name: 'My games' }).boundingBox(), join.boundingBox()])
        if (width < 640) expect(next!.y - (games!.y + games!.height)).toBeLessThan(12)
        else expect(next!.x - (games!.x + games!.width)).toBeLessThan(12)
      }
      expect((await join.boundingBox())!.height).toBeGreaterThanOrEqual(44)
      const logo = await header.getByTestId('brand-mark').evaluate(async (image: HTMLImageElement) => {
        await image.decode()
        const box = image.getBoundingClientRect()
        return { drawn: box.width / box.height, own: image.naturalWidth / image.naturalHeight }
      })
      expect(Math.abs(logo.drawn - logo.own)).toBeLessThan(0.05)
      // The name beside the logo is never cut off to make room.
      expect(await header.locator('.brand > span').evaluate(name => name.scrollWidth <= name.clientWidth)).toBe(true)
      expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
      for (const dark of [false, true]) {
        await theme(page, dark)
        await page.waitForFunction(() => document.getAnimations().every(animation => animation.playState === 'finished'))
        expect(await contrastFailures(header.getByRole('link', { name: 'Join game' }))).toEqual([])
        if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath(`nav-${path.replaceAll('/', '_')}-${dark ? 'dark' : 'light'}-${width}.png`), clip: { x: 0, y: 0, width, height: 180 } })
      }
    }
    await page.getByRole('banner').getByRole('link', { name: 'Join game' }).click()
    await expect(page).toHaveURL(/\/join$/)
    await expect(page.getByRole('textbox', { name: 'Game PIN' })).toBeVisible()
  })
}
