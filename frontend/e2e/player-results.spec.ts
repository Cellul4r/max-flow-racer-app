import { expect, test, type Page } from '@playwright/test'
import { serveLive } from './live-helpers'
import { contrastFailures, theme } from './theme-helpers'

// Fixture-backed: page.route answers the HTTP API and serveLive plays the STOMP broker, verifying
// player phone results (WEB-11c / WEB-11e) in Chromium across phone and desktop viewports.

const settled = (page: Page) =>
  page.waitForFunction(() => document.getAnimations().every(animation => animation.playState === 'finished'))
const noSidewaysScroll = (page: Page) => page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)
const SELECTORS = 'header p, header button, main h1, main h2, main p, main span, main th, main td, main button, main a'

const standing = (playerId: number, nickname: string, avatar: string, rank: number, points: number[]) => ({
  playerId,
  nickname,
  avatar,
  rank,
  totalPoints: points.reduce((sum, value) => sum + value, 0),
  rounds: points.map((value, index) => ({ roundNumber: index + 1, points: value })),
})

async function servePlayerResults(page: Page, {
  state,
  endReason,
  roundCount = 3,
}: {
  state: 'BETWEEN_ROUNDS' | 'FINISHED'
  endReason?: 'COMPLETED' | 'ENDED_BY_HOST' | 'HOST_LEFT' | 'OPEN_TOO_LONG'
  roundCount?: number
}) {
  const now = new Date().toISOString()
  const finishedRounds = state === 'BETWEEN_ROUNDS' ? roundCount - 1 : roundCount
  const rounds = Array.from({ length: roundCount }, (_, index) => ({
    roundNumber: index + 1,
    timeLimitMinutes: 10,
    state: index < finishedRounds ? 'ENDED' : 'PENDING',
  }))
  const players = [
    standing(1, 'Mai', 'CIRCLE', 1, [920, 910, 900].slice(0, finishedRounds)),
    standing(2, 'WWWWWWWWWWWWWWW', 'STAR', 2, [850, 820, 800].slice(0, finishedRounds)),
    standing(3, 'Nora', 'TRIANGLE', 3, [670, 780, 950].slice(0, finishedRounds)),
    standing(4, 'Alex', 'SQUARE', 4, [600, 500, 400].slice(0, finishedRounds)),
  ]
  const sorted = players.toSorted((a, b) => b.totalPoints - a.totalPoints)
    .map((p, index) => ({ ...p, rank: index + 1 }))

  await page.route('**/api/seats/me', route => route.fulfill({
    json: {
      sessionId: 10,
      title: 'Graph basics',
      state,
      endReason,
      serverTime: now,
      me: { playerId: 3, sessionId: 10, nickname: 'Nora', avatar: 'TRIANGLE' },
      players: sorted.map(({ playerId, nickname, avatar }) => ({ playerId, nickname, avatar })),
      rounds,
    },
  }))

  await page.route('**/api/seats/me/rounds/*/attempt', route => route.fulfill({ status: 404, json: { message: 'none' } }))
  await page.route('**/api/seats/me/rounds/*/results', route => {
    const roundNumber = Number(route.request().url().match(/rounds\/(\d+)\/results/)?.[1] ?? 2)
    return route.fulfill({
      json: {
        sessionId: 10,
        roundNumber,
        timeLimitMinutes: 10,
        endReason: 'ALL_FINISHED',
        endedAt: now,
        myPlayerId: 3,
        rows: [
          { playerId: 1, nickname: 'Mai', avatar: 'CIRCLE', rank: 1, status: 'FINISHED', points: 910, timeTakenMillis: 105_000, wrongFinalAnswers: 0 },
          { playerId: 3, nickname: 'Nora', avatar: 'TRIANGLE', rank: 2, status: 'FINISHED', points: 780, timeTakenMillis: 132_000, wrongFinalAnswers: 0 },
          { playerId: 2, nickname: 'WWWWWWWWWWWWWWW', avatar: 'STAR', rank: 3, status: 'FINISHED', points: 700, timeTakenMillis: 150_000, wrongFinalAnswers: 1 },
          { playerId: 4, nickname: 'Alex', avatar: 'SQUARE', rank: 4, status: 'TIMEOUT', points: 0, wrongFinalAnswers: 0 },
        ],
      },
    })
  })

  await page.route('**/api/seats/me/results', route => route.fulfill({
    json: {
      sessionId: 10,
      title: 'Graph basics',
      state,
      myPlayerId: 3,
      endedRounds: Array.from({ length: finishedRounds }, (_, index) => index + 1),
      standings: sorted,
    },
  }))

  await serveLive(page)
}

for (const { width, height } of [
  { width: 390, height: 844 },
  { width: 320, height: 640 },
  { width: 1440, height: 900 },
]) {
  test(`between rounds shows place, total, round outcome, and ranking with zero contrast errors at ${width} x ${height}`, async ({ page, browserName }, testInfo) => {
    await page.setViewportSize({ width, height })
    await page.emulateMedia({ reducedMotion: 'reduce' })
    await servePlayerResults(page, { state: 'BETWEEN_ROUNDS' })
    await page.goto('/lobby')

    await expect(page.getByRole('heading', { name: 'Round 2 finished' })).toBeVisible()
    await expect(page.getByText(/Round 3 starts soon/)).toBeInViewport({ ratio: 1 })
    await expect(page.getByText("You're in 3rd place")).toBeInViewport({ ratio: 1 })
    await expect(page.getByText('1450 pts')).toBeInViewport({ ratio: 1 })
    await expect(page.getByText('+780 points, solved in 2:12')).toBeInViewport({ ratio: 1 })

    const table = page.getByRole('table', { name: 'Ranking' })
    const myRow = table.getByRole('row', { name: /Nora/ })
    await expect(myRow).toBeVisible()
    await expect(myRow).toHaveAttribute('aria-current', 'true')
    expect(await noSidewaysScroll(page)).toBe(true)

    for (const dark of [false, true]) {
      await theme(page, dark)
      await settled(page)
      expect(await contrastFailures(page.locator(SELECTORS))).toEqual([])
      if (browserName === 'chromium' && width === 390) {
        await page.screenshot({ path: testInfo.outputPath(`phone-between-rounds-${dark ? 'dark' : 'light'}-390.png`) })
      }
    }
  })
}

for (const { width, height } of [{ width: 390, height: 844 }, { width: 320, height: 640 }]) {
  test(`after last round hides winners until See final results is clicked at ${width} x ${height}`, async ({ page, browserName }, testInfo) => {
    await page.setViewportSize({ width, height })
    await page.emulateMedia({ reducedMotion: 'reduce' })
    await servePlayerResults(page, { state: 'FINISHED', endReason: 'COMPLETED' })
    await page.goto('/lobby')

    await expect(page.getByRole('heading', { name: 'This game has ended' })).toBeVisible()
    await expect(page.getByText('+780 points, solved in 2:12')).toBeVisible()
    await expect(page.getByText('Look at the big screen for the winners')).toBeVisible()
    await expect(page.getByRole('table')).toHaveCount(0)
    expect(await noSidewaysScroll(page)).toBe(true)

    for (const dark of [false, true]) {
      await theme(page, dark)
      await settled(page)
      expect(await contrastFailures(page.locator(SELECTORS))).toEqual([])
    }
    await theme(page, false)
    if (browserName === 'chromium' && width === 390) {
      await page.screenshot({ path: testInfo.outputPath('phone-last-round-light-390.png') })
    }

    await page.getByRole('button', { name: 'See final results' }).click()
    await expect(page.getByText('You finished 3rd!')).toBeVisible()
    await expect(page.getByText('2400 pts')).toBeVisible()
    await expect(page.getByRole('table', { name: 'Ranking' }).getByRole('row', { name: /Nora/ })).toHaveAttribute('aria-current', 'true')
    expect(await noSidewaysScroll(page)).toBe(true)

    for (const dark of [false, true]) {
      await theme(page, dark)
      await settled(page)
      expect(await contrastFailures(page.locator(SELECTORS))).toEqual([])
      if (browserName === 'chromium' && width === 390) {
        await page.screenshot({ path: testInfo.outputPath(`phone-final-results-${dark ? 'dark' : 'light'}-390.png`) })
      }
    }
  })
}

test('auto-closed games show reason and final ranking immediately at 390 x 844', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await servePlayerResults(page, { state: 'FINISHED', endReason: 'HOST_LEFT', roundCount: 2 })
  await page.goto('/lobby')

  await expect(page.getByText("The host didn't come back, so the game closed.")).toBeVisible()
  await expect(page.getByRole('table', { name: 'Ranking' })).toBeVisible()
  expect(await noSidewaysScroll(page)).toBe(true)
  for (const dark of [false, true]) {
    await theme(page, dark)
    await settled(page)
    expect(await contrastFailures(page.locator(SELECTORS))).toEqual([])
  }
})
