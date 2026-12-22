import { expect, test, type Page } from '@playwright/test'
import { contrastFailures, theme } from './theme-helpers'

// Fixture-backed: page.route answers the HTTP API.
const pinRefusal = 'No open game with this PIN. Check the PIN on the screen.'

async function serveApi(page: Page, seat?: object) {
  await page.route('**/api/seats/me', route => seat
    ? route.fulfill({ json: seat })
    : route.fulfill({ status: 401, json: { message: 'Not in a game', errors: [] } }))
  await page.route('**/api/join-codes/*', route => route.request().url().endsWith('/042719')
    ? route.fulfill({ status: 204 })
    : route.fulfill({ status: 404, json: { message: pinRefusal, errors: [{ field: 'joinCode', message: pinRefusal }] } }))
}

const settled = (page: Page) =>
  page.waitForFunction(() => document.getAnimations().every(animation => animation.playState === 'finished'))

for (const width of [320, 390, 1440]) {
  test(`both join steps fit and stay readable at ${width}px`, async ({ page, browserName }, testInfo) => {
    await page.setViewportSize({ width, height: 700 })
    await page.emulateMedia({ reducedMotion: 'reduce' })
    await serveApi(page, {
      sessionId: 9, title: 'Graph basics for the third week', state: 'LOBBY', serverTime: new Date().toISOString(), rounds: [],
      me: { playerId: 1, sessionId: 9, nickname: 'SpeedyFlow15', avatar: 'STAR' }, players: [],
    })
    await page.goto('/join')

    const check = async (name: string) => {
      expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
      for (const dark of [false, true]) {
        await theme(page, dark)
        await settled(page)
        expect(await contrastFailures(page.locator('main h1, main p, main label, main a, main button'))).toEqual([])
        if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath(`${name}-${dark ? 'dark' : 'light'}-${width}.png`) })
      }
      await theme(page, false)
    }

    await expect(page.getByRole('link', { name: 'Return to game' })).toBeVisible()
    const pin = page.getByRole('textbox', { name: 'Game PIN' })
    await pin.fill('111111')
    await pin.press('Enter')
    await expect(page.getByText(pinRefusal)).toBeVisible()
    await check('join-pin')

    // The whole journey works from the keyboard.
    await pin.fill('042719')
    await pin.press('Enter')
    const nickname = page.getByRole('textbox', { name: 'Your nickname' })
    await expect(nickname).toBeFocused()
    await nickname.press('Enter')
    await expect(page.getByText('Enter a nickname.')).toBeVisible()
    await check('join-nickname')
  })
}
