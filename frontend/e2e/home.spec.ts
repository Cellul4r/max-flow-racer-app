import { expect, test } from '@playwright/test'
import { contrastFailures, theme } from './theme-helpers'

for (const width of [320, 390, 768, 1440]) {
  test(`the introduction fits and stays readable at ${width}px`, async ({ page, browserName }, testInfo) => {
    await page.setViewportSize({ width, height: width < 768 ? 780 : 900 })
    await page.emulateMedia({ reducedMotion: 'reduce' })
    await page.goto('/')
    const join = page.getByRole('main').getByRole('link', { name: 'Join a game' })
    await expect(join).toBeInViewport({ ratio: 1 })
    expect((await join.boundingBox())!.height).toBeGreaterThanOrEqual(44)
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
    for (const dark of [false, true]) {
      await theme(page, dark)
      await page.waitForFunction(() => document.getAnimations().every(animation => animation.playState === 'finished'))
      expect(await contrastFailures(page.locator('header a, h1, main p, main a, main dt, main dd'))).toEqual([])
      if (browserName === 'chromium') {
        await page.screenshot({ path: testInfo.outputPath(`home-${dark ? 'dark' : 'light'}-${width}.png`), fullPage: true })
      }
    }
  })
}

test('flow moves through the network, but not when motion is reduced', async ({ page }) => {
  await page.goto('/')
  const flow = page.getByTestId('edge-flow').first()
  await expect(flow).toHaveCSS('animation-name', 'network-flow')
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await expect(flow).toHaveCSS('animation-name', 'none')
})

test('a visitor can go straight to the practice playground', async ({ page }) => {
  await page.goto('/')
  await page.getByRole('link', { name: 'Try it yourself in the playground' }).click()
  await expect(page).toHaveURL(/\/playground$/)
  await expect(page.getByTestId('node-S')).toBeVisible()
})
