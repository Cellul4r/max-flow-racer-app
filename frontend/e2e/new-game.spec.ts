import { expect, test, type Page } from '@playwright/test'
import { mockHostLogin } from './auth-helpers'
import { contrastFailures, theme } from './theme-helpers'

// Fixture-backed: page.route answers the API, so these check the editor in a real browser
// (layout, focus, keyboard, colours), not the backend's behaviour.

const easyGraph = {
  nodes: [1, 2, 3, 4, 5].map(id => ({ id, label: id === 1 ? 'S' : id === 5 ? 'T' : String(id) })),
  edges: [[1, 2, 9], [2, 3, 3], [3, 4, 4], [4, 5, 9], [2, 4, 7], [3, 5, 7]]
    .map(([from, to, capacity], index) => ({ id: index + 1, from, to, capacity })),
  source: 1,
  sink: 5,
}

/** Answers previews and saves; returns the bodies the editor sent to POST /api/game-configurations. */
async function serveApi(page: Page) {
  await mockHostLogin(page)
  const saved: unknown[] = []
  let previews = 0
  await page.route('**/api/problem-previews', async route => {
    previews += 1
    const { difficulty } = route.request().postDataJSON() as { difficulty: string }
    await route.fulfill({ json: { difficulty, generatorVersion: 'dag-v1', requestedSeed: String(previews), graph: easyGraph } })
  })
  await page.route('**/api/game-configurations', async route => {
    if (route.request().method() === 'POST') {
      saved.push(route.request().postDataJSON())
      await route.fulfill({
        status: 201,
        json: {
          id: 7, revision: 0, title: 'Flow race', difficulty: 'EASY', mode: 'GUIDED', penaltiesEnabled: false,
          spectatingEnabled: true, createdAt: '2026-12-19T10:00:00Z', updatedAt: '2026-12-19T10:00:00Z',
          rounds: [{ roundNumber: 1, timeLimitMinutes: 12, problemId: 70 }],
        },
      })
      return
    }
    await route.fulfill({ json: saved.length > 0 ? [{
      id: 7, revision: 0, title: 'Flow race', difficulty: 'EASY', mode: 'GUIDED', penaltiesEnabled: false,
      spectatingEnabled: true, createdAt: '2026-12-19T10:00:00Z', updatedAt: '2026-12-19T10:00:00Z',
      rounds: [{ roundNumber: 1, timeLimitMinutes: 12, problemId: 70 }],
    }] : [] })
  })
  return saved
}

async function settled(page: Page) {
  await page.waitForFunction(() => document.getAnimations().every(animation => animation.playState === 'finished'))
}

for (const width of [390, 1440]) {
  test(`a host fixes the form's mistakes and saves a game at ${width}px`, async ({ page, browserName }, testInfo) => {
    await page.setViewportSize({ width, height: 900 })
    await page.emulateMedia({ reducedMotion: 'reduce' })
    const saved = await serveApi(page)
    await page.goto('/host/games/new')
    const round1 = page.getByRole('group', { name: 'Round 1' })
    await expect(round1.getByRole('img', { name: 'Network with 5 nodes and 6 edges' })).toBeVisible({ timeout: 15_000 })

    // Save stays in view at the bottom of the window, wherever the host has scrolled.
    const save = page.getByRole('button', { name: 'Save game' })
    await expect(save).toBeInViewport()

    await round1.getByRole('textbox', { name: 'Time limit for round 1' }).fill('0')
    await save.click()
    const summary = page.getByRole('region', { name: 'There are 2 problems with this form' })
    await expect(summary).toBeFocused()
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)

    for (const dark of [false, true]) {
      await theme(page, dark)
      await settled(page)
      // Text only: a switch has no text, and its track colour is checked with the colour tokens.
      expect(await contrastFailures(page.locator('h1, h2, h3, main label, main p, main a, main button:not(:disabled):not([role=switch])'))).toEqual([])
      expect(await contrastFailures(page.locator('main button[data-variant=outline]:not(:disabled)'), 'border-top-color', 3)).toEqual([])
      if (browserName === 'chromium') {
        await page.screenshot({ path: testInfo.outputPath(`new-game-errors-${dark ? 'dark' : 'light'}-${width}.png`), fullPage: true })
      }
    }
    await theme(page, false)

    await summary.getByRole('link', { name: 'Enter a title.' }).click()
    await expect(page.getByRole('textbox', { name: 'Title' })).toBeFocused()
    await page.keyboard.type('Flow race')
    await round1.getByRole('textbox', { name: 'Time limit for round 1' }).fill('12')
    await expect(summary).toBeHidden()

    await round1.getByRole('button', { name: 'Preview' }).click()
    const preview = page.getByRole('dialog', { name: 'Round 1 network' })
    await expect(preview.getByRole('img', { name: 'Network with 5 nodes and 6 edges' })).toBeVisible()
    expect(await contrastFailures(preview.locator('h2, p, button'))).toEqual([])
    if (browserName === 'chromium') {
      await page.screenshot({ path: testInfo.outputPath(`new-game-preview-${width}.png`) })
    }
    await preview.getByRole('button', { name: 'Close' }).click()
    await expect(round1.getByRole('button', { name: 'Preview' })).toBeFocused()

    await page.getByRole('button', { name: 'Add round' }).click()
    const round2 = page.getByRole('group', { name: 'Round 2' })
    await expect(round2.getByRole('img', { name: /^Network with/ })).toBeVisible()
    await round2.getByRole('button', { name: 'Regenerate' }).click()
    await expect(round2.getByRole('button', { name: 'Regenerate' })).toBeEnabled()

    await save.click()
    await expect(page.getByRole('heading', { level: 1, name: 'My games' })).toBeVisible()
    await expect(page.getByRole('status').filter({ hasText: 'Game saved' })).toBeVisible()
    await expect(page.getByRole('article', { name: 'Flow race' })).toBeVisible()
    expect(saved).toEqual([expect.objectContaining({
      title: 'Flow race',
      rounds: [
        { roundNumber: 1, timeLimitMinutes: 12, problem: { type: 'PREVIEW', generatorVersion: 'dag-v1', requestedSeed: '1' } },
        { roundNumber: 2, timeLimitMinutes: 10, problem: { type: 'PREVIEW', generatorVersion: 'dag-v1', requestedSeed: '3' } },
      ],
    })])
  })
}

for (const width of [390, 1920]) {
  test(`the editor sits in the middle of the screen and its Save bar runs the full width at ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height: 900 })
    await page.emulateMedia({ reducedMotion: 'reduce' })
    await serveApi(page)
    await page.goto('/host/games/new')
    await expect(page.getByRole('button', { name: 'Preview' })).toBeVisible({ timeout: 15_000 })

    const screenWidth = await page.evaluate(() => document.documentElement.clientWidth)
    const title = (await page.getByRole('textbox', { name: 'Title' }).boundingBox())!
    const leftGap = title.x
    const rightGap = screenWidth - (title.x + title.width)
    expect(Math.abs(leftGap - rightGap)).toBeLessThanOrEqual(2)

    const save = page.getByRole('button', { name: 'Save game' })
    const bar = (await save.locator('xpath=ancestor::div[contains(@class, "sticky")]').boundingBox())!
    expect(bar.x).toBeLessThanOrEqual(0)
    expect(bar.x + bar.width).toBeGreaterThanOrEqual(screenWidth)
    // Cancel and Save line up with the form's right edge, not the screen's.
    const saveBox = (await save.boundingBox())!
    expect(Math.abs(saveBox.x + saveBox.width - (title.x + title.width))).toBeLessThanOrEqual(2)
    // The full-width bar must not make the page scroll sideways.
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(screenWidth)
  })
}

test('the header stays in view while the host scrolls, and never covers a field scrolled to the top', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 600 })
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await serveApi(page)
  await page.goto('/host/games/new')
  await expect(page.getByRole('button', { name: 'Preview' })).toBeVisible({ timeout: 15_000 })

  await page.mouse.wheel(0, 5000)
  await expect.poll(() => page.evaluate(() => window.scrollY)).toBeGreaterThan(300)
  const header = page.getByRole('banner')
  await expect(header.getByRole('link', { name: 'My games' })).toBeInViewport()
  const headerBox = (await header.boundingBox())!
  expect(headerBox.y).toBe(0)

  // A field scrolled to the top (in-page links, keyboard focus in some browsers) lands below the header, not under it.
  await page.getByRole('textbox', { name: 'Title' }).evaluate(field => field.scrollIntoView({ block: 'start' }))
  const title = (await page.getByRole('textbox', { name: 'Title' }).boundingBox())!
  expect(title.y).toBeGreaterThanOrEqual(headerBox.y + headerBox.height)
})

test('a switch keeps an even gap around its thumb, on and off', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await serveApi(page)
  await page.goto('/host/games/new')
  const watching = page.getByRole('switch', { name: /Players who finish can watch others/ })
  await expect(watching).toBeVisible({ timeout: 15_000 })

  async function gaps() {
    const track = (await watching.boundingBox())!
    const thumb = (await watching.locator('[data-slot=switch-thumb]').boundingBox())!
    return {
      left: thumb.x - track.x,
      right: track.x + track.width - (thumb.x + thumb.width),
      top: thumb.y - track.y,
      bottom: track.y + track.height - (thumb.y + thumb.height),
    }
  }

  const on = await gaps()
  expect(on.top).toBeGreaterThan(0)
  expect(Math.abs(on.top - on.bottom)).toBeLessThanOrEqual(0.5)
  expect(Math.abs(on.right - on.top)).toBeLessThanOrEqual(0.5)
  await watching.click()
  await expect(watching).not.toBeChecked()
  await settled(page) // the thumb slides across
  const off = await gaps()
  expect(Math.abs(off.left - off.top)).toBeLessThanOrEqual(0.5)
})

test('an explanation closes once its "i" scrolls out of view, without pulling the page back', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 600 })
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await serveApi(page)
  await page.goto('/host/games/new')
  await expect(page.getByRole('button', { name: 'Preview' })).toBeVisible({ timeout: 15_000 })
  await page.getByRole('radio', { name: /Challenge/ }).click()
  const about = page.getByRole('button', { name: 'About penalties' })
  const explanation = page.getByRole('dialog', { name: 'About penalties' })
  await about.evaluate(button => button.scrollIntoView({ block: 'center' }))
  await about.click()
  await expect(explanation).toBeVisible()
  await page.mouse.move(1300, 300)

  // A small scroll keeps the "i" in view, so the explanation stays with it.
  await page.mouse.wheel(0, 100)
  await expect.poll(() => about.evaluate(button => button.getBoundingClientRect().top)).toBeLessThan(250)
  await expect(explanation).toBeVisible()

  // Scrolled under the sticky header: closed, and the page stays where the host scrolled it.
  await page.mouse.wheel(0, 400)
  await expect(explanation).toBeHidden()
  const scrolled = await page.evaluate(() => window.scrollY)
  await page.waitForTimeout(300)
  expect(await page.evaluate(() => window.scrollY)).toBe(scrolled)
  await expect(about).not.toBeFocused()

  // Coming back doesn't reopen it.
  await page.mouse.wheel(0, -500)
  await expect(about).toBeInViewport()
  await expect(explanation).toBeHidden()
})

test('the keyboard reaches every choice, and arrow keys move between the option cards', async ({ page }) => {
  await serveApi(page)
  await page.goto('/host/games/new')
  // The dev server compiles the editor on first use, which can take a while.
  await expect(page.getByRole('group', { name: 'Round 1' }).getByRole('img')).toBeVisible({ timeout: 15_000 })

  // A key held for a moment, as a person presses it: the radio group checks the card it moves to while the key is down.
  await page.getByRole('radio', { name: /Easy/ }).focus()
  await page.keyboard.press('ArrowRight', { delay: 50 })
  await expect(page.getByRole('radio', { name: /Medium/ })).toBeChecked()
  await expect(page.getByRole('radio', { name: /Medium/ })).toBeFocused()
  await expect(page.getByRole('status').filter({ hasText: 'Each round has a new Medium problem.' })).toBeVisible()

  await page.keyboard.press('Tab')
  await expect(page.getByRole('radio', { name: /Guided/ })).toBeFocused()
  await page.keyboard.press('ArrowRight', { delay: 50 })
  await expect(page.getByRole('radio', { name: /Challenge/ })).toBeChecked()

  // Each setting's "i" comes just before its switch; Enter opens it and Escape returns to it.
  await page.keyboard.press('Tab')
  const about = page.getByRole('button', { name: 'About penalties' })
  await expect(about).toBeFocused()
  await page.keyboard.press('Enter')
  await expect(page.getByRole('dialog', { name: 'About penalties' })).toBeVisible()
  await page.keyboard.press('Escape')
  await expect(about).toBeFocused()

  await page.keyboard.press('Tab')
  const penalties = page.getByRole('switch', { name: /Penalty for incorrect final answers/ })
  await expect(penalties).toBeFocused()
  await page.keyboard.press('Space')
  await expect(penalties).toBeChecked()
})
