import { expect, test } from '@playwright/test'
import { contrastFailures, theme } from './theme-helpers'

// The not-found page needs no backend: these check its layout and colors in a real browser.
const longAddress = '/host/games/123/edit/some-very-long-address-that-was-pasted-from-an-old-email'

for (const { width, direction } of [
  { width: 320, direction: 'column' },
  { width: 390, direction: 'column' },
  { width: 768, direction: 'row' },
  { width: 1440, direction: 'row' },
]) {
  test(`a long address fits at ${width}px with the drawing laid out as a ${direction}`, async ({ page, browserName }, testInfo) => {
    await page.setViewportSize({ width, height: 900 })
    await page.emulateMedia({ reducedMotion: 'reduce' })
    await page.goto(longAddress)

    await expect(page.getByRole('heading', { level: 1, name: 'Page not found' })).toBeVisible()
    await expect(page.getByText(longAddress)).toBeVisible()
    await expect(page.getByTestId('no-path-drawing')).toHaveCSS('flex-direction', direction)
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)

    for (const dark of [false, true]) {
      await theme(page, dark)
      // Buttons fade their colors on a theme change; measure the settled colors, not a frame mid-fade.
      await page.waitForFunction(() => document.getAnimations().every(animation => animation.playState === 'finished'))
      expect(await contrastFailures(page.locator('header a, header button, h1, main p, main a, main button'))).toEqual([])
      if (browserName === 'chromium') {
        await page.screenshot({ path: testInfo.outputPath(`not-found-${dark ? 'dark' : 'light'}-${width}.png`), fullPage: true })
      }
    }
  })
}

test('the reached edge grows out of S once, then the zero edge fades in, and nothing moves when motion is reduced', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'no-preference' })
  await page.goto('/no-such-page')
  const edges = page.getByTestId('no-path-drawing').locator(':scope > div')
  const reachedLine = edges.first().locator('span')
  // Transforms and opacity only, so the browser can run it off the main thread.
  await expect(reachedLine).toHaveCSS('animation-name', 'draw-edge-x')
  await expect(edges.first().locator('svg')).toHaveCSS('animation-name', 'edge-arrive')
  await expect(edges.last()).toHaveCSS('animation-name', 'zero-edge')
  await expect(edges.last()).toHaveCSS('opacity', '1')

  await page.emulateMedia({ reducedMotion: 'reduce' })
  await page.reload()
  await expect(reachedLine).toHaveCSS('animation-name', 'none')
  await expect(edges.last()).toHaveCSS('animation-name', 'none')
  await expect(edges.last()).toHaveCSS('opacity', '1')
})

test('a player sees the start page first and the host link below, all centered on the page', async ({ page, browserName }, testInfo) => {
  await page.setViewportSize({ width: 1440, height: 900 })
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await page.goto('/hots/games')

  for (const part of [
    page.getByRole('heading', { level: 1 }),
    page.getByTestId('no-path-drawing'),
    page.getByText('There’s no page at this address. Check it for a typo.'),
    page.getByRole('link', { name: 'Go to the start page' }),
    page.getByText('Hosting a game?'),
  ]) {
    const box = (await part.boundingBox())!
    expect(Math.abs(box.x + box.width / 2 - 720)).toBeLessThan(2)
  }
  if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath('not-found-player-1440.png') })
})
