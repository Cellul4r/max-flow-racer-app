import { expect, test } from '@playwright/test'
import type { Locator, Page, TestInfo } from '@playwright/test'
import type { Graph, MoveRequest } from '../src/api/generated/models'
import { currentSnapshot, startAttempt, submitMove } from '../src/features/gameplay/rules/attempt'
import type { Attempt } from '../src/features/gameplay/rules/attempt'
import { edgeKey, oppositeEdge } from '../src/features/gameplay/rules/residual'
import type { Snapshot } from '../src/features/gameplay/rules/residual'
import { network } from '../src/features/playground/network'
import { hardGraph } from '../src/test/networks'
import { roundServer } from '../src/test/roundServer'
import { barFits, board, leavePractice, namesIn, residual } from './board'
import { result } from './final-answer'
import { serveLive } from './live-helpers'
import { contrastFailures, theme } from './theme-helpers'

// A replay after practice, and after a real round. The round's server is simulated (roundServer, serveLive).

const phone = { width: 390, height: 664 }
const screens = [{ width: 320, height: 658 }, phone, { width: 768, height: 1024 }, { width: 1440, height: 900 }]

/** The move along a path of nodes, with as much as it can carry and the right numbers. */
function moveAlong(graph: Graph, before: Snapshot, nodes: string): MoveRequest {
  const names = nodes.split(' ')
  const path = names.slice(1).map((to, index) => {
    const [edge, direction] = namesIn(graph).edgeId(`${names[index]}->${to}`).split(':')
    return { edge: Number(edge), direction: direction as 'FORWARD' | 'BACKWARD' }
  })
  const bottleneck = Math.min(...path.map(edge => before[edgeKey(edge)]))
  const edits = path.flatMap(edge => [
    { ...edge, capacity: before[edgeKey(edge)] - bottleneck },
    { ...oppositeEdge(edge), capacity: before[edgeKey(oppositeEdge(edge))] + bottleneck },
  ])
  return { path, bottleneck, edits }
}

function play(graph: Graph, paths: string[]): Attempt {
  return paths.reduce((attempt, path) => {
    const next = submitMove(attempt, moveAlong(graph, currentSnapshot(attempt), path))
    if ('problem' in next) throw new Error(next.problem.message)
    return next.attempt
  }, startAttempt(graph, 'GUIDED'))
}

/** Four moves that solve the playground's network. */
const four = ['S A C T', 'S B D T', 'S A C D T', 'S A B D T']
const rightAnswer = { flow: 11, sourceSide: [1, 2, 3], cutEdges: [4, 5] }

/** Opens the playground on a network that is already solved this way. */
async function openResult(page: Page, graph: Graph = network, paths = four) {
  await leavePractice(page, { attempt: { ...play(graph, paths), status: 'VERIFIED_FINISHED' }, answer: rightAnswer, stopwatch: { before: 125_000, since: null } })
  await page.goto('/playground')
  await expect(result(page)).toBeVisible()
  await expect(original(page)).toHaveCSS('opacity', '1')
}

const original = (page: Page): Locator => page.getByRole('application', { name: 'Interactive original network' })
const replay = (page: Page): Locator => page.getByRole('region', { name: 'Replay' })
const title = (page: Page): Locator => replay(page).getByRole('heading')
const total = (page: Page): Locator => page.getByTestId('total')
const button = (page: Page, name: string): Locator => page.getByRole('button', { name, exact: true }).filter({ visible: true })
const watch = (page: Page): Locator => button(page, 'Watch replay')
/** The edges with dots on them, by ID. */
const flowing = (page: Page) => page.locator('.react-flow__edge:has([data-testid=edge-flow])').evaluateAll(edges => edges.map(edge => edge.getAttribute('data-id')))
const settled = (page: Page) =>
  page.waitForFunction(() => document.getAnimations().every(animation => animation.playState === 'finished' || animation.effect?.getTiming().iterations === Infinity))
/** How many things move. A button that fades to its new color is none of them. */
const moving = (page: Page) => page.evaluate(() => document.getAnimations().filter(animation => animation instanceof CSSAnimation).length)
const placeOf = async (page: Page, node: string) => {
  const { x, y, width } = (await page.getByTestId(`node-${node}`).boundingBox())!
  return [x, y, width].map(Math.round)
}

/** Nothing in the sheet is cut off, and no line lies over the next one. */
async function sheetFits(page: Page) {
  await settled(page)
  const problems = await replay(page).evaluate(sheet => {
    const outer = sheet.getBoundingClientRect()
    const parts = [...sheet.querySelectorAll('h2, [role=status] p, strong, strong + span, button')].filter(part => part.textContent)
      .map(part => ({ name: part.textContent, box: part.getBoundingClientRect(), wide: part.scrollWidth > part.clientWidth + 1 && getComputedStyle(part).display !== 'inline' }))
    const outside = parts.filter(({ box, wide }) => wide || box.left < outer.left || box.right > outer.right || box.top < outer.top || box.bottom > Math.min(outer.bottom, innerHeight))
    const over = parts.filter(({ box }, index) => parts.slice(index + 1).some(other => box.bottom > other.box.top + 0.5 && box.right > other.box.left && other.box.right > box.left))
    return [...outside.map(({ name }) => `${name} is cut off`), ...over.map(({ name }) => `${name} lies over the next line`)]
  })
  expect(problems).toEqual([])
}

/** Every text is readable in both color schemes. */
async function readable(page: Page, name: string, testInfo: TestInfo) {
  for (const dark of [false, true]) {
    await theme(page, dark)
    await settled(page)
    await expect.poll(() => contrastFailures(page.locator('[data-board-page]').locator('button, p, h1, h2, strong, span:not(:has(*))')), name).toEqual([])
    expect(await contrastFailures(page.locator('.react-flow__edge-path'), 'stroke', 3)).toEqual([])
    if (testInfo.project.name === 'chromium') {
      await page.screenshot({ path: testInfo.outputPath(`${name}-${page.viewportSize()!.width}-${dark ? 'dark' : 'light'}.png`) })
    }
  }
  await theme(page, false)
}

for (const screen of screens) {
  test(`every move and the end fit and stay readable at ${screen.width}px, and the network keeps its place`, async ({ page }, testInfo) => {
    await page.setViewportSize(screen)
    await openResult(page)
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
    await expect(watch(page)).toBeInViewport({ ratio: 1 })
    await expect(result(page).getByRole('button', { name: 'New network' })).toBeInViewport({ ratio: 1 })
    const places = [await placeOf(page, 'S'), await placeOf(page, 'T')]

    await watch(page).click()
    await button(page, 'Pause').click()
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Replay')
    expect((await page.getByRole('heading', { level: 1 }).boundingBox())!.width).toBeGreaterThan(1)
    await barFits(page)
    expect([await placeOf(page, 'S'), await placeOf(page, 'T')]).toEqual(places)

    await button(page, 'Next').click()
    await expect(title(page)).toHaveText('Move 2 of 4')
    await expect(replay(page)).toContainText('S → B → D → T adds 5')
    await expect(total(page)).toHaveText('9')
    await expect(page.getByTestId(residual('S->B'))).toHaveText('0')
    await expect(page.getByTestId(residual('B->S'))).toHaveText('5')
    expect(await flowing(page)).toEqual(['2:FORWARD', '5:FORWARD', '8:FORWARD'])
    await sheetFits(page)
    await readable(page, 'replay-move', testInfo)

    for (const name of ['Move 3 of 4', 'Move 4 of 4', 'Your whole flow']) {
      await button(page, 'Next').click()
      await expect(title(page)).toHaveText(name)
    }
    await expect(total(page)).toHaveText('11')
    await expect(replay(page)).toContainText('Total flow, in 4 moves')
    await expect(original(page)).toBeVisible()
    // Every edge of this network carries flow. The minimum cut belongs to the result.
    expect(await flowing(page)).toHaveLength(8)
    await expect(original(page).locator('[aria-pressed=true]')).toHaveCount(0)
    await sheetFits(page)
    await readable(page, 'replay-end', testInfo)

    await button(page, 'Close').click()
    await expect(result(page)).toContainText('Maximum flow, with 4 moves in 2:05')
    await expect(watch(page)).toBeFocused()
    // S, A and B, and the two edges of the cut.
    await expect(original(page).locator('[aria-pressed=true]')).toHaveCount(5)
  })
}

test('it plays by itself: the path lights up from S to T, then the numbers change, 2 seconds for each move', async ({ page }) => {
  await page.setViewportSize(phone)
  // The second move goes back over an edge of the first.
  await openResult(page, hardGraph, ['S 2 3 4 5 6 7 8 T', 'S 5 4 8 T'])
  const { edgeId, residual } = namesIn(hardGraph)
  // Writes down every picture and when it came.
  await page.evaluate(id => {
    const seen: { at: number; picture: string }[] = []
    Object.assign(window, { seen })
    const look = () => {
      const [sheet, lit] = [document.querySelector('[aria-label=Replay]'), document.querySelectorAll('.react-flow__edge:has([data-testid=edge-flow])').length]
      if (sheet && document.querySelector('.react-flow__edge')) {
        const [name, sum, left] = [sheet.querySelector('h2'), sheet.querySelector('[data-testid=total]'), document.querySelector(`[data-testid="${id}"]`)].map(part => part?.textContent)
        const picture = `${name}: ${lit} lit, total ${sum}, S->2 ${left}`
        if (seen.at(-1)?.picture !== picture) seen.push({ at: performance.now(), picture })
      }
      requestAnimationFrame(look)
    }
    look()
  }, residual('S->2'))
  await watch(page).click()
  await expect(title(page)).toHaveText('Your whole flow', { timeout: 8_000 })
  await expect(button(page, 'Play again')).toBeFocused()
  await page.waitForTimeout(500)

  const seen = await page.evaluate(() => (window as unknown as { seen: { at: number; picture: string }[] }).seen)
  const pictures = (move: number) => seen.filter(({ picture }) => picture.startsWith(`Move ${move}`))
  // A slow computer may skip a picture or two of a long path, but never changes their order.
  const path = pictures(1).map(({ picture }) => picture).filter(picture => picture.includes('total 0'))
  expect(path.length).toBeGreaterThanOrEqual(7)
  expect(Array.from({ length: 9 }, (_, lit) => `Move 1 of 2: ${lit} lit, total 0, S->2 6`).filter(picture => path.includes(picture))).toEqual(path)
  expect(pictures(1).at(-1)!.picture).toBe('Move 1 of 2: 8 lit, total 2, S->2 4')
  expect(pictures(2).at(-1)!.picture).toBe('Move 2 of 2: 4 lit, total 3, S->2 4')
  expect(seen.at(-1)!.picture).toMatch(/^Your whole flow: \d+ lit, total 3/)
  const took = (seen.at(-1)!.at - pictures(1)[0].at) / 2
  expect(took).toBeGreaterThan(1_900)
  expect(took).toBeLessThan(2_900)
  expect(edgeId('5->4')).toBe('4:BACKWARD')
})

test('the longest path fits on the smallest phone, and a backward edge stays amber under its dots', async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 568 })
  await openResult(page, hardGraph, ['S 2 3 4 5 6 7 8 T', 'S 5 4 8 T'])
  await watch(page).click()
  await button(page, 'Next').click()
  await expect(replay(page)).toContainText('S → 5 → 4 → 8 → T adds 1')
  expect((await flowing(page)).toSorted()).toEqual(['14:FORWARD', '15:FORWARD', '4:BACKWARD', '8:FORWARD'])
  const colors = await page.locator('.react-flow__edge[data-id="4:BACKWARD"]').evaluate(edge =>
    [edge.querySelector('.react-flow__edge-path')!, edge.querySelector('[data-testid=edge-flow]')!].map(line => getComputedStyle(line).stroke))
  expect(colors[0]).not.toBe(colors[1])
  await button(page, 'Previous').click()
  await expect(replay(page)).toContainText('S → 2 → 3 → 4 → 5 → 6 → 7 → 8 → T adds 2')
  await sheetFits(page)
  await barFits(page)
})

test('with less motion it waits at the first move, and every move is a still picture', async ({ page }) => {
  await page.setViewportSize(phone)
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await openResult(page)
  await watch(page).click()
  await expect(button(page, 'Play')).toBeFocused()
  await expect(button(page, 'Previous')).toHaveAttribute('aria-disabled', 'true')
  await expect(title(page)).toHaveText('Move 1 of 4')
  await expect(total(page)).toHaveText('4')
  await expect(page.getByTestId(residual('S->A'))).toHaveText('4')
  expect(await flowing(page)).toHaveLength(3)
  expect(await moving(page)).toBe(0)
  await page.waitForTimeout(2_300)
  await expect(title(page)).toHaveText('Move 1 of 4')
  await button(page, 'Next').click()
  await expect(title(page)).toHaveText('Move 2 of 4')
  expect(await moving(page)).toBe(0)
})

test('the keyboard alone watches it, and the focus is never lost', async ({ page }) => {
  await openResult(page)
  await watch(page).focus()
  await page.keyboard.press('Enter')
  await expect(button(page, 'Pause')).toBeFocused()
  await page.keyboard.press('Space')
  await expect(button(page, 'Play')).toBeFocused()
  await page.keyboard.press('Tab')
  await expect(button(page, 'Next')).toBeFocused()
  for (const name of ['Move 2 of 4', 'Move 3 of 4', 'Move 4 of 4', 'Your whole flow']) {
    await page.keyboard.press('Enter')
    await expect(title(page)).toHaveText(name)
  }
  // Off, and still there.
  await expect(button(page, 'Next')).toBeFocused()
  await expect(button(page, 'Next')).toHaveAttribute('aria-disabled', 'true')
  await page.keyboard.press('Shift+Tab')
  await expect(button(page, 'Play again')).toBeFocused()
  await page.keyboard.press('Enter')
  await expect(title(page)).toHaveText('Move 1 of 4')
  await expect(button(page, 'Pause')).toBeFocused()
  await button(page, 'Close').focus()
  await page.keyboard.press('Enter')
  await expect(watch(page)).toBeFocused()
})

test('a finished replay leaves nothing behind when the player starts over', async ({ page }) => {
  await openResult(page)
  await watch(page).click()
  await button(page, 'Close').click()
  await button(page, 'Try this one again').click()
  await expect(result(page)).toHaveCount(0)
  await expect(board(page)).toHaveCSS('opacity', '1')
  await expect(page.getByTestId('node-S')).toBeFocused()
})

test.describe('in a real game', () => {
  const topic = '/topic/games/10'
  const at = (seconds: number) => new Date(Date.now() + seconds * 1_000).toISOString()
  const ended = (roundNumber: number) => ({ roundNumber, timeLimitMinutes: 8, state: 'ENDED', startedAt: at(-400), deadlineAt: at(80), endedAt: at(-1) })
  const pending = (roundNumber: number) => ({ roundNumber, timeLimitMinutes: 8, state: 'PENDING' })

  /** The rounds the player has played, by number. The first one has a wrong Challenge number in it. */
  async function serveGame(page: Page, state: string, rounds: object[]) {
    const wrong = moveAlong(network, currentSnapshot(startAttempt(network, 'CHALLENGE')), 'S A C T')
    wrong.edits[0].capacity = 7
    const played = { 1: roundServer({ graph: network, mode: 'CHALLENGE' }), 2: roundServer({ graph: hardGraph }) }
    played[1].elsewhere('moves', { move: wrong })
    played[2].elsewhere('moves', { move: moveAlong(hardGraph, currentSnapshot(startAttempt(hardGraph, 'GUIDED')), 'S 2 T') })
    const lobby = {
      sessionId: 10, title: 'Graph basics', state, rounds, endReason: state === 'FINISHED' ? 'COMPLETED' : null,
      me: { playerId: 1, sessionId: 10, nickname: 'Mai', avatar: 'STAR' }, players: [{ playerId: 1, nickname: 'Mai', avatar: 'STAR' }],
    }
    await page.route('**/api/seats/me', route => route.fulfill({ json: { ...lobby, serverTime: at(0) } }))
    await page.route('**/api/seats/me/rounds/*/attempt', route => {
      const number = Number(new URL(route.request().url()).pathname.split('/').at(-2)) as 1 | 2
      return route.fulfill({ json: played[number].view() })
    })
    const live = await serveLive(page)
    await page.goto('/lobby')
    return { live, lobby }
  }

  for (const screen of [{ width: 320, height: 658 }, { width: 1440, height: 900 }]) {
    test(`between rounds it shows the numbers as they were typed, until the next countdown, at ${screen.width}px`, async ({ page }, testInfo) => {
      await page.setViewportSize(screen)
      const { live, lobby } = await serveGame(page, 'BETWEEN_ROUNDS', [ended(1), pending(2)])
      await expect(page.getByRole('heading', { name: 'Round 1 finished' })).toBeVisible()
      await expect(watch(page)).toBeInViewport({ ratio: 1 })
      if (testInfo.project.name === 'chromium') await page.screenshot({ path: testInfo.outputPath(`between-${screen.width}.png`) })
      await watch(page).click()
      await button(page, 'Next').click()
      await expect(title(page)).toHaveText('Your whole flow')
      await button(page, 'Previous').click()
      // 8 - 4 is 4, but the player typed 7. Nothing says that it was wrong.
      await expect(page.getByTestId(residual('S->A'))).toHaveText('7')
      await expect(page.getByRole('heading', { level: 1 })).toHaveAccessibleName(screen.width < 768 ? 'Replay' : 'Replay of round 1')
      await expect(page.getByRole('banner').getByRole('link')).toHaveCount(0)
      await expect(page.getByRole('alert')).toHaveCount(0)
      await barFits(page)

      await expect.poll(live.topics).toEqual([topic])
      const countdown = { ...pending(2), state: 'COUNTDOWN', countdownStartedAt: at(0), startedAt: at(5), deadlineAt: at(485) }
      Object.assign(lobby, { state: 'IN_ROUND', rounds: [ended(1), countdown] })
      live.send(topic, 'COUNTDOWN_STARTED', countdown)
      await expect(page.getByRole('heading', { name: 'Round 2 starts in' })).toBeVisible()
      await expect(replay(page)).toHaveCount(0)
    })
  }

  test('after the game every round can be watched, also after a refresh', async ({ page }, testInfo) => {
    await page.setViewportSize(phone)
    await serveGame(page, 'FINISHED', [ended(1), ended(2)])
    const replays = page.getByRole('group', { name: 'Watch your replays' })
    await expect(replays.getByRole('button')).toHaveText(['Round 1', 'Round 2'])
    if (testInfo.project.name === 'chromium') await page.screenshot({ path: testInfo.outputPath('after-game.png') })
    await page.reload()
    await button(page, 'Round 2').click()
    await expect(replay(page)).toContainText('S → 2 → T adds 6')
    await button(page, 'Close').click()
    await expect(button(page, 'Round 2')).toBeFocused()
    await expect(page.getByRole('link', { name: 'Join another game' })).toBeInViewport({ ratio: 1 })
  })
})

test.describe('on a touch screen', () => {
  test.use({ hasTouch: true, viewport: phone })
  test.skip(({ browserName }) => browserName === 'firefox', 'Playwright has no touch in Firefox')

  test('a thumb opens it, steps through it and closes it', async ({ page }) => {
    await openResult(page)
    await watch(page).tap()
    await button(page, 'Next').tap()
    await expect(title(page)).toHaveText('Move 2 of 4')
    await button(page, 'Previous').tap()
    await expect(title(page)).toHaveText('Move 1 of 4')
    await button(page, 'Play').tap()
    await expect(title(page)).toHaveText('Move 2 of 4')
    await button(page, 'Close').tap()
    await expect(result(page)).toBeVisible()
  })
})
