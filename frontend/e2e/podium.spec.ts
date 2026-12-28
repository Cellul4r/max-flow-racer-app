import { expect, test, type Page } from '@playwright/test'
import { mockHostLogin } from './auth-helpers'
import { serveLive } from './live-helpers'
import { contrastFailures, theme } from './theme-helpers'

// Fixture-backed: page.route answers the HTTP API and serveLive the WebSocket, checking the
// final-round live freeze, 2-stage between-rounds, last-round summary, and podium on Chromium.

const avatars = ['CIRCLE', 'SQUARE', 'TRIANGLE', 'DIAMOND', 'PENTAGON', 'HEXAGON', 'STAR', 'CROSS'] as const
const TEXTS = 'header p, header button, header a, h1, h2, th, td, td span, th span, li, main p, main button, main a, [role=timer]'
const noSidewaysScroll = (page: Page) => page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)
const settled = (page: Page) =>
  page.waitForFunction(() => document.getAnimations().every(animation => animation.playState === 'finished' || animation.effect?.getTiming().iterations === Infinity))

const standing = (playerId: number, nickname: string, avatar: string, rank: number, points: number[]) => ({
  playerId,
  nickname,
  avatar,
  rank,
  totalPoints: points.reduce((sum, value) => sum + value, 0),
  rounds: points.map((value, index) => ({ roundNumber: index + 1, points: value })),
})

const roundRow = (playerId: number, nickname: string, avatar: string, rank: number, points: number, millis: number) => ({
  playerId, nickname, avatar, rank, status: 'FINISHED', points, timeTakenMillis: millis, wrongFinalAnswers: 0,
})

async function serveFinishedGame(page: Page, { tiedLongNames = false, roundCount = 3 }: { tiedLongNames?: boolean; roundCount?: number } = {}) {
  await mockHostLogin(page)
  const now = new Date().toISOString()
  const players = tiedLongNames
    ? [
        standing(1, 'WWWWWWWWWWWWWWW', avatars[0], 1, [900, 800, 700]),
        standing(2, 'SpeedyFlow15Max', avatars[4], 1, [800, 900, 700]),
        standing(3, 'MinCutKingAAAAA', avatars[2], 3, [700, 600, 500]),
        standing(4, 'Alex', avatars[1], 4, [600, 500, 400]),
      ]
    : [
        standing(1, 'Mai', avatars[0], 1, [930, 820, 910]),
        standing(2, 'Alex', avatars[1], 2, [790, 735, 800]),
        standing(3, 'MinCutKing', avatars[4], 3, [650, 990, 610]),
        standing(4, 'Nora', avatars[2], 4, [700, 690, 500]),
        standing(5, 'Bottleneck', avatars[3], 5, [808, 500, 450]),
      ]

  await page.route('**/api/sessions/10', route => route.fulfill({
    json: {
      id: 10, joinCode: '042719', title: 'Graph basics', description: '', difficulty: 'MEDIUM', mode: 'CHALLENGE',
      penaltiesEnabled: true, spectatingEnabled: false, state: 'FINISHED', endReason: 'COMPLETED',
      sourceConfigurationId: 42, launchedAt: now, serverTime: now,
      rounds: Array.from({ length: roundCount }, (_, index) => ({
        roundNumber: index + 1, timeLimitMinutes: 10, problemId: index + 1, state: 'ENDED', endReason: 'ALL_FINISHED',
      })),
    },
  }))
  await page.route('**/api/sessions/10/players', route => route.fulfill({
    json: players.map(({ playerId, nickname, avatar }) => ({ playerId, nickname, avatar, connected: true })),
  }))
  await page.route('**/api/sessions/10/results', route => route.fulfill({
    json: {
      sessionId: 10,
      title: 'Graph basics',
      state: 'FINISHED',
      endedRounds: Array.from({ length: roundCount }, (_, index) => index + 1),
      standings: players,
    },
  }))
  for (let round = 1; round <= roundCount; round++) {
    await page.route(`**/api/sessions/10/rounds/${round}/results`, route => route.fulfill({
      json: {
        sessionId: 10, roundNumber: round, timeLimitMinutes: 10, endReason: 'ALL_FINISHED', endedAt: now,
        rows: players.map((p, index) => roundRow(p.playerId, p.nickname, p.avatar, index + 1, p.rounds[round - 1].points, (round === 2 && index === 2 ? 61_000 : 120_000 + index * 20_000))),
      },
    }))
  }
  await serveLive(page)
}

for (const { width, height } of [{ width: 1920, height: 1080 }, { width: 1280, height: 720 }, { width: 390, height: 844 }]) {
  test(`the podium fits, passes contrast, and jumps from last round at ${width} x ${height}`, async ({ page, browserName }, testInfo) => {
    test.slow()
    await page.setViewportSize({ width, height })
    await serveFinishedGame(page, { tiedLongNames: width === 1280 })
    await page.goto('/host/sessions/10')

    // Last-round spoiler-free view first (no totals).
    await expect(page.getByRole('heading', { name: 'Round 3 finished' })).toBeVisible()
    await expect(page.getByRole('columnheader', { name: 'Total' })).toHaveCount(0)
    if (width >= 768) await expect(page.getByRole('button', { name: 'Sound settings' })).toBeVisible()
    if (width >= 1280) expect(await page.evaluate(() => document.documentElement.scrollHeight - innerHeight)).toBeLessThanOrEqual(0)
    if (browserName === 'chromium' && width === 1920) {
      await settled(page)
      await page.screenshot({ path: testInfo.outputPath('last-round-summary-1920.png') })
    }

    await page.getByRole('button', { name: 'Show final results' }).click()
    await expect(page.getByRole('heading', { name: 'And the winners are…' })).toBeVisible()
    await expect(page.getByRole('button', { name: 'Full ranking' })).toHaveCount(0)

    const winner = width === 1280 ? 'WWWWWWWWWWWWWWW and SpeedyFlow15Max win!' : 'Mai wins!'
    await expect(page.getByRole('heading', { name: winner })).toBeVisible({ timeout: 10_000 })
    const thirdName = width === 1280 ? 'MinCutKingAAAAA' : 'MinCutKing'
    await expect(page.getByTestId('podium-step-3').getByText(thirdName)).toBeVisible()
    await expect(page.getByText(`${thirdName} was the fastest: 1:01 in round 2`)).toBeVisible()
    await expect(page.getByRole('button', { name: 'Full ranking' })).toBeVisible()
    expect(await noSidewaysScroll(page)).toBe(true)

    // Above-the-fold podium fits without scrolling on projector resolutions before scrolling to Full ranking.
    if (width >= 1280) {
      await expect(page.getByRole('button', { name: 'Full ranking' })).toBeInViewport({ ratio: 1 })
      const podiumBottom = await page.getByRole('region', { name: 'Podium' }).evaluate(el => el.getBoundingClientRect().bottom)
      expect(podiumBottom).toBeLessThanOrEqual(height + 2)
    }

    for (const dark of [false, true]) {
      await theme(page, dark)
      await settled(page)
      expect(await contrastFailures(page.locator(TEXTS))).toEqual([])
      if (browserName === 'chromium') {
        await page.screenshot({ path: testInfo.outputPath(`podium-${dark ? 'dark' : 'light'}-${width}.png`) })
      }
    }

    // Refresh keeps the finished podium immediately without replaying.
    await theme(page, false)
    await page.reload()
    await expect(page.getByRole('heading', { name: winner })).toBeVisible()
    await expect(page.getByTestId('podium-confetti')).toHaveCount(0)
  })
}

test('the podium shows immediately under reduced motion', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await page.setViewportSize({ width: 1280, height: 720 })
  await serveFinishedGame(page, { roundCount: 1 })
  await page.goto('/host/sessions/10')

  await expect(page.getByRole('heading', { name: 'Mai wins!' })).toBeVisible()
  await expect(page.getByTestId('podium-confetti')).toHaveCount(0)
  await expect(page.getByRole('table', { name: 'Ranking' })).toBeVisible()
})

test('the final round live board freezes totals to that round only', async ({ page, browserName }, testInfo) => {
  await mockHostLogin(page)
  await page.setViewportSize({ width: 1920, height: 1080 })
  const now = Date.now()
  const at = (seconds: number) => new Date(now + seconds * 1000).toISOString()
  await page.route('**/api/sessions/10', route => route.fulfill({
    json: {
      id: 10, joinCode: '042719', title: 'Graph basics', description: '', difficulty: 'MEDIUM', mode: 'CHALLENGE',
      penaltiesEnabled: true, spectatingEnabled: false, state: 'IN_ROUND', launchedAt: at(-1800), serverTime: at(0),
      rounds: [
        { roundNumber: 1, timeLimitMinutes: 10, problemId: 1, state: 'ENDED', endReason: 'TIME_UP' },
        { roundNumber: 2, timeLimitMinutes: 10, problemId: 2, state: 'ENDED', endReason: 'TIME_UP' },
        { roundNumber: 3, timeLimitMinutes: 10, problemId: 3, state: 'ACTIVE', startedAt: at(-120), deadlineAt: at(480) },
      ],
    },
  }))
  await page.route('**/api/sessions/10/players', route => route.fulfill({
    json: [
      { playerId: 1, nickname: 'Mai', avatar: 'CIRCLE', connected: true },
      { playerId: 2, nickname: 'Alex', avatar: 'SQUARE', connected: true },
    ],
  }))
  await page.route('**/api/sessions/10/rounds/3/scoreboard', route => route.fulfill({
    json: {
      sessionId: 10,
      roundNumber: 3,
      rows: [roundRow(1, 'Mai', 'CIRCLE', 1, 880, 120_000), { playerId: 2, nickname: 'Alex', avatar: 'SQUARE', rank: 2, status: 'RACING', points: 0, wrongFinalAnswers: 0 }],
      standings: [],
    },
  }))
  await serveLive(page)
  await page.goto('/host/sessions/10')

  await expect(page.getByText('Final round · Totals hidden')).toBeVisible()
  await expect(page.getByRole('columnheader', { name: 'Round 3' })).toBeVisible()
  await expect(page.getByRole('columnheader', { name: 'Total' })).toHaveCount(0)
  await settled(page)
  expect(await contrastFailures(page.locator(TEXTS))).toEqual([])
  if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath('final-round-freeze-1920.png') })
})
