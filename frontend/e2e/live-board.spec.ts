import { expect, test, type Page, type Route } from '@playwright/test'
import { mockHostLogin } from './auth-helpers'
import { serveLive } from './live-helpers'
import { contrastFailures, theme } from './theme-helpers'

// Fixture-backed: page.route answers the HTTP API and serveLive the WebSocket, so these check how
// the host's big screen looks and moves in a real browser, from a round's network to how the round
// changed the ranking. No round is really played.

const avatars = ['CIRCLE', 'SQUARE', 'TRIANGLE', 'DIAMOND', 'PENTAGON', 'HEXAGON', 'STAR', 'CROSS'] as const
const nicknames = [
  'Mai', 'Alex', 'Nora', 'SpeedyFlow15', 'MinCutKing', 'SigmaPipe', 'Bottleneck', 'PathFinder', 'ZeroEdge', 'TurboS',
  'SinkMaster', 'BackwardEdg', 'FlowChef', 'AugmentPro', 'GraphWiz', 'WWWWWWWWWWWWWWW', 'Linh', 'Tomás', 'Aisha', 'Kenji',
  'Residual Rita', 'Bo', 'Priya', 'Oskar', 'An', 'Sofia', 'Mateo', 'Yuki', 'Zoe', 'Ravi',
]
type Racer = {
  playerId: number
  nickname: string
  avatar: string
  first: number
  second?: { points: number; timeTakenMillis: number }
  wrong?: number
}

/** Round 1 is over; the first `finishers` players in the list have finished round 2 of 3. */
const racers = (count: number, finishers: number): Racer[] => nicknames.slice(0, count).map((nickname, index) => ({
  playerId: index + 1,
  nickname,
  avatar: avatars[index % avatars.length],
  first: index % 6 === 5 ? 0 : 930 - ((index * 137) % 700),
  second: index < finishers ? { points: 780 - index * 45, timeTakenMillis: 132_000 + index * 27_000 } : undefined,
}))

function boardOf(players: Racer[]) {
  const total = (racer: Racer) => racer.first + (racer.second?.points ?? 0)
  const player = ({ playerId, nickname, avatar }: Racer) => ({ playerId, nickname, avatar })
  const sorted = players.toSorted((a, b) => total(b) - total(a))
  return {
    sessionId: 10,
    roundNumber: 2,
    rows: players.map(racer => ({
      ...player(racer),
      rank: 1,
      wrongFinalAnswers: racer.wrong ?? 0,
      ...(racer.second ? { status: 'FINISHED', ...racer.second } : { status: 'RACING', points: 0 }),
    })),
    standings: sorted.map(racer => ({
      ...player(racer),
      rank: 1 + sorted.findIndex(other => total(other) === total(racer)),
      totalPoints: total(racer),
      rounds: [{ roundNumber: 1, points: racer.first }, { roundNumber: 2, points: racer.second?.points ?? 0 }],
    })),
  }
}

const connections: [number, number, number][] = [
  [1, 2, 4], [2, 3, 12], [3, 4, 10], [4, 5, 2], [5, 6, 3], [6, 7, 5], [1, 5, 1], [1, 6, 4], [2, 7, 7], [2, 5, 15],
]
const graph = {
  nodes: [1, 2, 3, 4, 5, 6, 7].map(id => ({ id, label: id === 1 ? 'S' : id === 7 ? 'T' : String(id) })),
  edges: connections.map(([from, to, capacity], index) => ({ id: index + 1, from, to, capacity })),
  source: 1,
  sink: 7,
}

type Stage = 'countdown' | 'ranking' | 'changes'

/** Opens the host's page in round 2 of 3, or before or after it. */
async function openHost(page: Page, players: Racer[], stage: Stage, secondsLeft = 320) {
  await mockHostLogin(page)
  const now = Date.now()
  const at = (seconds: number) => new Date(now + seconds * 1000).toISOString()
  const round = (roundNumber: number, more: object) => ({ roundNumber, timeLimitMinutes: 10, problemId: roundNumber, ...more })
  const ended = { state: 'ENDED', endReason: 'TIME_UP' }
  const countdown = { state: 'COUNTDOWN', countdownStartedAt: at(0), startedAt: at(5), deadlineAt: at(605) }
  const running = { state: 'ACTIVE', startedAt: at(secondsLeft - 600), deadlineAt: at(secondsLeft) }
  const second = { countdown, ranking: running, changes: ended }[stage]
  const inRound = stage === 'countdown' || stage === 'ranking'
  await page.route('**/api/sessions/10', route => route.fulfill({
    json: {
      id: 10, joinCode: '042719', title: 'Graph basics', description: '', difficulty: 'MEDIUM', mode: 'CHALLENGE',
      penaltiesEnabled: true, spectatingEnabled: false, state: inRound ? 'IN_ROUND' : 'BETWEEN_ROUNDS',
      launchedAt: at(-1_800), serverTime: at(0),
      rounds: [round(1, ended), round(2, second), round(3, { state: 'PENDING' })],
    },
  }))
  await page.route('**/api/sessions/10/players', route => route.fulfill({
    json: players.map(({ playerId, nickname, avatar }) => ({ playerId, nickname, avatar, connected: playerId !== 4 })),
  }))
  await page.route('**/api/sessions/10/rounds/2/scoreboard', route => route.fulfill({ json: boardOf(players) }))
  await page.route('**/api/sessions/10/results', route => route.fulfill({
    json: {
      sessionId: 10, title: 'Graph basics', state: 'BETWEEN_ROUNDS', endedRounds: stage === 'changes' ? [1, 2] : [1],
      standings: boardOf(players).standings,
    },
  }))
  await page.route('**/api/sessions/10/rounds/2/results', route => route.fulfill({
    json: {
      sessionId: 10, roundNumber: 2, timeLimitMinutes: 10, endReason: 'TIME_UP', endedAt: at(0),
      rows: boardOf(players).rows.map(row => row.status === 'RACING' ? { ...row, status: 'TIMEOUT' } : row),
    },
  }))
  // Every round's: the page loads the next one before its countdown.
  await page.route('**/api/problems/*', route => route.fulfill({
    json: { id: 2, difficulty: 'MEDIUM', generatorVersion: 'dag-v1', requestedSeed: '2', createdAt: '2026-12-20T12:00:00Z', graph },
  }))
  const live = await serveLive(page)
  // The countdown stays at 5 while a test looks at it.
  if (stage === 'countdown') await page.clock.setFixedTime(now)
  await page.goto('/host/sessions/10')
  if (stage === 'ranking') await expect(page.getByRole('table', { name: 'Ranking' })).toBeVisible()
  await expect.poll(() => live.topics()).toContain('/topic/games/10/host')
  return live
}

/** Answers 'Start round 3' and 'Start now' like the server, for a page opened after round 2. */
async function serveRoundThree(page: Page, players: Racer[]) {
  const board = boardOf(players)
  const rows = board.rows.map(row => ({ ...row, status: 'RACING', points: 0, wrongFinalAnswers: 0 }))
  await page.route('**/api/sessions/10/rounds/3/scoreboard', route => route.fulfill({ json: { ...board, roundNumber: 3, rows } }))
  const startIn = (seconds: number) => async (route: Route) => {
    const now = Date.now()
    const at = (offset: number) => new Date(now + offset * 1000).toISOString()
    const round = (roundNumber: number, more: object) => ({ roundNumber, timeLimitMinutes: 10, problemId: roundNumber, ...more })
    const ended = { state: 'ENDED', endReason: 'TIME_UP' }
    const third = { state: seconds > 0 ? 'COUNTDOWN' : 'ACTIVE', countdownStartedAt: at(Math.min(0, seconds - 5)), startedAt: at(seconds), deadlineAt: at(seconds + 600) }
    const session = {
      id: 10, joinCode: '042719', title: 'Graph basics', description: '', difficulty: 'MEDIUM', mode: 'CHALLENGE',
      penaltiesEnabled: true, spectatingEnabled: false, state: 'IN_ROUND', launchedAt: at(-1_800), serverTime: at(0),
      rounds: [round(1, ended), round(2, ended), round(3, third)],
    }
    await page.route('**/api/sessions/10', again => again.fulfill({ json: { ...session, serverTime: new Date().toISOString() } }))
    await route.fulfill({ json: session })
  }
  await page.route('**/api/sessions/10/rounds/3/start', startIn(5))
  await page.route('**/api/sessions/10/rounds/3/skip-countdown', startIn(0))
}

const network = (page: Page) => page.getByRole('img', { name: 'Network with 7 nodes and 10 edges' })
const noSidewaysScroll = (page: Page) => page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)
const TEXTS = 'h1, th, td, td span, th span, li, main p, button, [role=timer]'

/** Colors fade when the theme changes. */
const settled = (page: Page) =>
  page.waitForFunction(() => document.getAnimations().every(animation => animation.playState === 'finished' || animation.effect?.getTiming().iterations === Infinity))

const names = (page: Page) => page.getByRole('table', { name: 'Ranking' }).getByRole('rowheader').allTextContents()

for (const { width, height, count } of [
  { width: 1920, height: 1080, count: 30 },
  { width: 1366, height: 768, count: 30 },
  { width: 1024, height: 768, count: 6 },
  { width: 768, height: 1024, count: 30 },
  { width: 390, height: 844, count: 30 },
  { width: 320, height: 640, count: 6 },
]) {
  test(`the ranking of ${count} players at ${width} x ${height}`, async ({ page, browserName }, testInfo) => {
    await page.setViewportSize({ width, height })
    await openHost(page, racers(count, Math.min(count - 2, 9)), 'ranking')
    const shot = async (name: string, fullPage = false) => {
      if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath(`${name}-${width}.png`), fullPage })
    }

    await expect(page.getByRole('rowheader')).toHaveCount(count)
    // The time is on top, in the middle, with the ranking under it.
    const timer = (await page.getByTestId('round-timer').boundingBox())!
    const table = (await page.getByRole('table').boundingBox())!
    expect(Math.abs(timer.x + timer.width / 2 - width / 2)).toBeLessThanOrEqual(8)
    expect(timer.y + timer.height).toBeLessThanOrEqual(table.y)
    expect(await noSidewaysScroll(page)).toBe(true)
    // The leader's name is the largest, and names stay on one line; only 15 letters as wide as W may take a second one.
    const names = await page.getByRole('rowheader').evaluateAll(cells => cells.map(cell => {
      const name = [...cell.querySelectorAll('span span')].find(span => span.textContent && !span.classList.contains('sr-only'))!
      const size = parseFloat(getComputedStyle(name).fontSize)
      return { name: name.textContent!, size, lines: name.getBoundingClientRect().height / size }
    }))
    expect(names[0].size).toBeGreaterThan(names.at(-1)!.size)
    if (width >= 768) expect(names.filter(({ name, lines }) => lines > 1.5 && !name.startsWith('WWW'))).toEqual([])

    for (const dark of [false, true]) {
      await theme(page, dark)
      await settled(page)
      expect(await contrastFailures(page.locator('main').locator(TEXTS))).toEqual([])
      await shot(`ranking-${dark ? 'dark' : 'light'}`)
    }
    await theme(page, false)
    await settled(page)
    await shot('ranking-whole', true)

    // Further down the ranking, the time is still in view.
    const pinned = page.getByTestId('pinned-timer')
    await expect(pinned).toHaveCount(0)
    await page.getByRole('rowheader').last().scrollIntoViewIfNeeded()
    if (count === 30) {
      await expect(pinned).toBeInViewport({ ratio: 1 })
      await expect(pinned).toHaveText(/^5:\d\d$/)
      await shot('ranking-scrolled')
    }
  })
}

for (const { width, height } of [{ width: 1920, height: 1080 }, { width: 1280, height: 720 }, { width: 390, height: 844 }]) {
  test(`the countdown over the network, and the changes at ${width} x ${height}`, async ({ page, browserName }, testInfo) => {
    test.slow()
    await page.setViewportSize({ width, height })
    const players = racers(8, 5).map((racer, index) => index === 4 || index === 6
      ? { ...racer, second: { points: index === 4 ? 990 : 500, timeTakenMillis: index === 4 ? 61_000 : 305_000 } }
      : racer)
    for (const stage of ['changes', 'countdown'] as const) {
      await openHost(page, players, stage)
      if (stage === 'countdown') {
        await expect(page.getByTestId('round-countdown')).toHaveText('5')
        await expect(network(page)).toBeInViewport({ ratio: 1 })
        await expect(page.getByRole('button', { name: 'Start now' })).toBeInViewport({ ratio: 1 })
      }
      if (stage === 'changes') {
        await expect(page.getByText(/climbed the most/)).toBeVisible()
        await expect(page.getByText('MinCutKing was the fastest!')).toBeInViewport({ ratio: 1 })
        await expect(page.getByRole('timer')).toHaveText(/^Next round in \d$/)
        await page.waitForTimeout(700)
        expect(await contrastFailures(page.locator('main').locator(TEXTS))).toEqual([])
        if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath(`changes-counting-${width}.png`) })
        // So the page stays while the test looks at it.
        await page.getByRole('button', { name: 'Pause' }).click()
        await expect(page.getByRole('timer')).toHaveText('Paused')
      }
      for (const dark of [false, true]) {
        await theme(page, dark)
        await settled(page)
        expect(await contrastFailures(page.locator('main').locator(TEXTS))).toEqual([])
        expect(await noSidewaysScroll(page)).toBe(true)
        if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath(`${stage}-${dark ? 'dark' : 'light'}-${width}.png`) })
      }
      // The class sees all of it at once, and the host's button too.
      if (width >= 1280) expect(await page.evaluate(() => document.documentElement.scrollHeight - innerHeight), stage).toBeLessThanOrEqual(0)
      await page.unrouteAll({ behavior: 'ignoreErrors' })
    }
  })

  test(`the host shows the network beside the ranking at ${width} x ${height}`, async ({ page, browserName }, testInfo) => {
    await page.setViewportSize({ width, height })
    await openHost(page, racers(6, 2), 'ranking', 45)
    await expect(network(page)).toHaveCount(0)
    await page.getByRole('button', { name: 'Show network' }).click()
    await expect(network(page)).toBeInViewport({ ratio: 1 })
    expect(await noSidewaysScroll(page)).toBe(true)
    await settled(page)
    // In the last minute the time changes colour.
    expect(await contrastFailures(page.locator('main').locator(TEXTS))).toEqual([])
    if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath(`with-network-${width}.png`) })
    await page.getByRole('button', { name: 'Hide network' }).click()
    await expect(network(page)).toHaveCount(0)
  })

  test(`right and wrong answers at ${width} x ${height}`, async ({ page, browserName }, testInfo) => {
    await page.setViewportSize({ width, height })
    const players = racers(8, 2)
    const live = await openHost(page, players, 'ranking')
    const columns = () => page.getByRole('columnheader').evaluateAll(cells => cells.map(cell => Math.round(cell.getBoundingClientRect().right)))
    const before = await columns()
    players[4].second = { points: 940, timeTakenMillis: 281_000 }
    players[2].wrong = 1
    live.send('/topic/games/10/host', 'SCOREBOARD_CHANGED', boardOf(players))

    const news = page.getByRole('status', { name: 'News' })
    await expect(news).toContainText('MinCutKing solved it in 4:41')
    await expect(news).toContainText('Nora gave a wrong answer')
    await expect(news.getByRole('paragraph').first()).toBeInViewport({ ratio: 1 })
    await page.waitForTimeout(1_300)
    // The columns stay where they are while the class reads them.
    if (width >= 1280) expect(await columns()).toEqual(before)
    for (const dark of [false, true]) {
      if (dark) {
        await theme(page, true)
        await page.waitForTimeout(600)
      }
      expect(await contrastFailures(page.locator('main').locator(TEXTS))).toEqual([])
      if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath(`answers-${dark ? 'dark' : 'light'}-${width}.png`) })
    }
    expect(await noSidewaysScroll(page)).toBe(true)
    await expect(news).toBeEmpty({ timeout: 6_000 })
  })
}

for (const skip of [false, true]) {
  test(`the next round starts ${skip ? 'at once when the host says so' : 'by itself: 10 seconds of ranking, then 5 of its network'}`, async ({ page }) => {
    await page.setViewportSize({ width: 1366, height: 768 })
    const players = racers(8, 5)
    await openHost(page, players, 'changes')
    await serveRoundThree(page, players)
    if (skip) await page.getByRole('button', { name: 'Start round 3' }).click()
    else await expect(page.getByRole('heading', { name: 'Round 3 starts in' })).toBeVisible({ timeout: 13_000 })

    const number = page.getByTestId('round-countdown')
    await expect(number).toHaveText(/^[45]$/)
    await expect(network(page)).toBeInViewport({ ratio: 1 })
    // Measured between two seconds, once the new number has popped in.
    await settled(page)
    const place = (await number.boundingBox())!
    const pressedAt = Date.now()
    if (skip) await page.getByRole('button', { name: 'Start now' }).click()
    else await expect(number).toHaveText('1', { timeout: 6_000 })

    const timer = page.getByTestId('round-timer')
    await expect(timer).toHaveText(/^(10:00|9:5\d)$/)
    if (skip) expect(Date.now() - pressedAt).toBeLessThan(2_500)
    // The round's time takes the place of the countdown, and the ranking that of the network.
    expect(Math.abs((await timer.boundingBox())!.y - place.y)).toBeLessThanOrEqual(2)
    await expect(network(page)).toHaveCount(0)
    await expect(page.getByRole('table', { name: 'Ranking' })).toBeVisible()
  })
}

for (const reducedMotion of ['no-preference', 'reduce'] as const) {
  test(`players ${reducedMotion === 'reduce' ? 'change places at once under reduced motion' : 'slide to their new place'}`, async ({ page }) => {
    await page.emulateMedia({ reducedMotion })
    await page.setViewportSize({ width: 1366, height: 768 })
    const players = racers(6, 0)
    const live = await openHost(page, players, 'ranking')
    const before = await names(page)

    // Records every animation of a moving row, as they come and go within half a second.
    await page.evaluate(() => {
      const seen = new Set<string>()
      Object.assign(window, { movingRows: seen })
      const watch = () => {
        for (const animation of document.getAnimations()) {
          const { pseudoElement, target } = animation.effect as KeyframeEffect
          if (pseudoElement?.startsWith('::view-transition-group') && !pseudoElement.includes('(root)')) seen.add(pseudoElement)
          else if (target?.matches('tr')) seen.add((animation as CSSAnimation).animationName)
        }
        requestAnimationFrame(watch)
      }
      watch()
    })
    players[5].second = { points: 999, timeTakenMillis: 1_000 }
    live.send('/topic/games/10/host', 'SCOREBOARD_CHANGED', boardOf(players))

    await expect.poll(() => names(page)).not.toEqual(before)
    await page.waitForTimeout(1_000)
    const moved = await page.evaluate(() => (window as unknown as { movingRows: Set<string> }).movingRows.size)
    if (reducedMotion === 'reduce') expect(moved).toBe(0)
    else expect(moved).toBeGreaterThan(1)
  })
}

test('the end round question fits a phone', async ({ page, browserName }, testInfo) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await openHost(page, racers(6, 2), 'ranking')
  await page.getByRole('button', { name: 'End round 2' }).click()

  const dialog = page.getByRole('alertdialog', { name: 'End round 2 now?' })
  await expect(dialog).toContainText('4 players are still solving. They get 0 points for this round.')
  await expect(dialog.getByRole('button', { name: 'Cancel' })).toBeFocused()
  for (const button of await dialog.getByRole('button').all()) {
    expect((await button.boundingBox())!.height).toBeGreaterThanOrEqual(44)
  }
  await settled(page)
  expect(await contrastFailures(dialog.locator('h2, p, button'))).toEqual([])
  if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath('end-round-390.png') })
})
