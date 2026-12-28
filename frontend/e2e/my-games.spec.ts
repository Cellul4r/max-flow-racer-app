import { expect, test, type Page } from '@playwright/test'
import { mockHostLogin } from './auth-helpers'
import { contrastFailures, theme } from './theme-helpers'

// Fixture-backed: page.route answers the API, so these check My games in a real browser
// (layout, contrast, preview modal, pagination), not the backend's behaviour.

function graph(nodeCount: number, connections: number[][]) {
  return {
    nodes: Array.from({ length: nodeCount }, (_, index) => ({
      id: index + 1,
      label: index === 0 ? 'S' : index === nodeCount - 1 ? 'T' : String(index + 1),
    })),
    edges: connections.map(([from, to, capacity], index) => ({ id: index + 1, from, to, capacity })),
    source: 1,
    sink: nodeCount,
  }
}

const easy = graph(5, [[1, 2, 9], [2, 3, 3], [3, 4, 4], [4, 5, 9], [2, 4, 7], [3, 5, 7]])
const medium = graph(7, [[1, 2, 4], [2, 3, 12], [3, 4, 10], [4, 5, 2], [5, 6, 3], [6, 7, 5], [1, 5, 1], [1, 6, 4], [2, 7, 7], [2, 5, 15]])

const games = Array.from({ length: 8 }, (_, index) => {
  const id = index + 1
  const day = String(20 - index).padStart(2, '0')
  return {
    id,
    revision: 0,
    title: id === 1 ? 'Graph basics' : `Practice game ${id}`,
    description: id === 1 ? 'Warm-up for week 3' : undefined,
    difficulty: id % 2 === 0 ? 'MEDIUM' : 'EASY',
    mode: id % 2 === 0 ? 'CHALLENGE' : 'GUIDED',
    penaltiesEnabled: id % 2 === 0,
    spectatingEnabled: true,
    createdAt: `2026-11-${day}T12:00:00Z`,
    updatedAt: `2026-12-${day}T12:00:00Z`,
    rounds: id === 1
      ? [{ roundNumber: 1, timeLimitMinutes: 8, problemId: 1 }, { roundNumber: 2, timeLimitMinutes: 10, problemId: 2 }]
      : [{ roundNumber: 1, timeLimitMinutes: 10, problemId: 1 }],
  }
})

async function serveApi(page: Page) {
  await mockHostLogin(page)
  await page.route('**/api/game-configurations', route => route.fulfill({ json: games }))
  await page.route('**/api/problems/*', route => {
    const id = Number(route.request().url().split('/').pop())
    return route.fulfill({
      json: {
        id,
        difficulty: id === 2 ? 'MEDIUM' : 'EASY',
        generatorVersion: 'dag-v1',
        requestedSeed: String(id),
        graph: id === 2 ? medium : easy,
        createdAt: '2026-11-20T12:00:00Z',
      },
    })
  })
}

async function settled(page: Page) {
  await page.waitForFunction(() => document.getAnimations().every(animation => animation.playState === 'finished'))
}

for (const width of [390, 1440]) {
  test(`My games previews rounds, shows more games, and passes contrast at ${width}px`, async ({ page, browserName }, testInfo) => {
    await page.setViewportSize({ width, height: 900 })
    await page.emulateMedia({ reducedMotion: 'reduce' })
    await serveApi(page)
    await page.goto('/host/games')

    await expect(page.getByRole('article')).toHaveCount(6, { timeout: 15_000 })
    await expect(page.getByText('Showing 6 of 8 games')).toBeVisible()
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)

    const header = page.getByRole('banner')
    if (width === 1440) {
      await expect(header.getByRole('link', { name: 'My games' })).toHaveAttribute('aria-current', 'page')
      await expect(header.getByRole('button', { name: 'Open navigation menu' })).toBeHidden()
    } else {
      const openMenu = header.getByRole('button', { name: 'Open navigation menu' })
      await expect(openMenu).toBeVisible()
      const headingTop = async () => (await page.getByRole('heading', { name: 'My games' }).boundingBox())!.y
      const before = await headingTop()
      await openMenu.click()
      const menu = page.getByTestId('mobile-nav-menu')
      expect(await headingTop()).toBe(before)
      await expect(menu.getByRole('link', { name: 'My games' })).toHaveAttribute('aria-current', 'page')
      for (const dark of [false, true]) {
        await theme(page, dark)
        await settled(page)
        expect(await contrastFailures(menu.locator('a'))).toEqual([])
        if (browserName === 'chromium' && !dark) {
          await page.screenshot({ path: testInfo.outputPath('my-games-mobile-menu-light.png') })
        }
      }
      await theme(page, false)
      await page.keyboard.press('Escape')
      await expect(menu).toBeHidden()
      await expect(openMenu).toBeFocused()
    }

    for (const dark of [false, true]) {
      await theme(page, dark)
      await settled(page)
      expect(await contrastFailures(page.locator('h1, h2, header a, header button, main p, main li, main a, main button:not(:disabled)'))).toEqual([])
      if (browserName === 'chromium') {
        await page.screenshot({ path: testInfo.outputPath(`my-games-${dark ? 'dark' : 'light'}-${width}.png`), fullPage: true })
      }
    }
    await theme(page, false)

    const previewButton = page.getByRole('button', { name: 'Preview Graph basics' })
    await previewButton.click()
    const dialog = page.getByRole('dialog', { name: 'Graph basics' })
    await expect(dialog.getByText('Penalties')).toBeHidden()
    await expect(dialog.getByRole('img', { name: 'Network with 5 nodes and 6 edges' })).toBeVisible()
    await dialog.getByRole('tab', { name: 'Round 2 (10 min)' }).click()
    await expect(dialog.getByRole('img', { name: 'Network with 7 nodes and 10 edges' })).toBeVisible()

    for (const dark of [false, true]) {
      await theme(page, dark)
      await settled(page)
      expect(await contrastFailures(dialog.locator('h2, p, dt, dd, button, a'))).toEqual([])
      if (browserName === 'chromium' && width === 1440) {
        await page.screenshot({ path: testInfo.outputPath(`my-games-preview-${dark ? 'dark' : 'light'}.png`) })
      }
    }
    await theme(page, false)

    await dialog.getByRole('button', { name: 'Close' }).click()
    await expect(previewButton).toBeFocused()

    await page.getByRole('button', { name: 'Preview Practice game 2' }).click()
    const challengeDialog = page.getByRole('dialog', { name: 'Practice game 2' })
    await expect(challengeDialog.getByText('Penalties')).toBeVisible()
    await expect(challengeDialog.getByText('On (−50 pts)')).toBeVisible()
    await challengeDialog.getByRole('button', { name: 'Close' }).click()

    await page.getByRole('button', { name: 'Show more' }).click()
    await expect(page.getByRole('article')).toHaveCount(8)
    await expect(page.getByText('Showing 8 of 8 games')).toBeVisible()
    await expect(page.getByRole('button', { name: 'Show more' })).toBeHidden()
  })
}

test('toggles dark and light mode from the navbar and remembers the choice across reloads', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await serveApi(page)
  await page.goto('/host/games')

  const header = page.getByRole('banner')
  await expect(page.locator('html')).toHaveCSS('color-scheme', 'light')
  await header.getByRole('button', { name: 'Switch to dark mode' }).click()
  await expect(page.locator('html')).toHaveCSS('color-scheme', 'dark')
  await expect(header.getByRole('button', { name: 'Switch to light mode' })).toBeVisible()

  await page.reload()
  await expect(page.locator('html')).toHaveCSS('color-scheme', 'dark')
  await expect(page.getByRole('banner').getByRole('button', { name: 'Switch to light mode' })).toBeVisible()

  await page.getByRole('banner').getByRole('button', { name: 'Switch to light mode' }).click()
  await expect(page.locator('html')).toHaveCSS('color-scheme', 'light')
  await expect(page.getByRole('banner').getByRole('button', { name: 'Switch to dark mode' })).toBeVisible()
})

test('Host live keeps its blue look in both themes, at rest and on hover', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await serveApi(page)
  await page.goto('/host/games')
  const hostLive = page.getByRole('button', { name: 'Host live: Graph basics' })
  await expect(hostLive).toBeVisible()
  const colors = { false: ['rgb(239, 246, 255)', 'rgb(37, 99, 235)'], true: ['rgb(23, 47, 84)', 'rgb(96, 165, 250)'] }
  for (const dark of [false, true]) {
    const [rest, hovered] = colors[`${dark}`]
    await theme(page, dark)
    await page.mouse.move(0, 0)
    await expect(hostLive).toHaveCSS('background-color', rest)
    await hostLive.hover()
    await expect(hostLive).toHaveCSS('background-color', hovered)
    await settled(page)
    expect(await contrastFailures(hostLive)).toEqual([])
  }
})
