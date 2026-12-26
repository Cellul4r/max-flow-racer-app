import { expect, test } from '@playwright/test'
import type { Locator, Page, TestInfo } from '@playwright/test'
import { network } from '../src/features/playground/network'
import { roundServer } from '../src/test/roundServer'
import { barFits, board, keyboard, residual } from './board'
import { enterFinalAnswer, finalAnswer, sendFinalAnswer } from './final-answer'
import { serveLive } from './live-helpers'
import { answer, capacity, enterMove, expectMoves, next, openMoves, path, pick, rows, save, saveMoves, solution, submitSolution, undoMove } from './play'
import { contrastFailures, theme } from './theme-helpers'

// A real round on the player's own page. Simulated: page.route plays the server with the browser's own
// copy of the rules (roundServer), and serveLive plays the STOMP broker.

const topic = '/topic/games/10'
const phone = { width: 390, height: 664 }
const computer = { width: 1440, height: 900 }
const screens = [{ width: 320, height: 658 }, phone, { width: 768, height: 1024 }, computer]
const second = 1_000

type Options = { mode?: 'GUIDED' | 'CHALLENGE'; penalties?: boolean; secondsLeft?: number; minutes?: number }
type Sent = { action: string; clientActionId: string }

/** Round 2 of 3. Its times stay the same when the page is opened again. */
async function serveRound(page: Page, { mode = 'GUIDED', penalties = false, secondsLeft = 258, minutes = 8 }: Options = {}) {
  const round = roundServer({ graph: network, mode, penalties })
  const deadline = Date.now() + secondsLeft * second
  const progress = {
    roundNumber: 2, timeLimitMinutes: minutes, state: 'ACTIVE',
    startedAt: new Date(deadline - minutes * 60 * second).toISOString(), deadlineAt: new Date(deadline).toISOString(),
  }
  const lobby: Record<string, unknown> = {
    sessionId: 10, title: 'Graph basics', state: 'IN_ROUND',
    me: { playerId: 1, sessionId: 10, nickname: 'Mai', avatar: 'STAR' }, players: [{ playerId: 1, nickname: 'Mai', avatar: 'STAR' }],
    rounds: [{ roundNumber: 1, timeLimitMinutes: 8, state: 'ENDED' }, progress, { roundNumber: 3, timeLimitMinutes: 5, state: 'PENDING' }],
  }
  const sent: Sent[] = []
  // How many answers get lost on their way back. The server has done its work by then.
  const answers = { lost: 0 }
  await page.route('**/api/seats/me', route => route.fulfill({ json: { ...lobby, serverTime: new Date().toISOString() } }))
  await page.route('**/api/seats/me/rounds/2/attempt', route => route.fulfill({ json: round.view() }))
  await page.route('**/api/seats/me/rounds/2/attempt/*', route => {
    const action = new URL(route.request().url()).pathname.split('/').at(-1)!
    const body = route.request().postDataJSON() as Omit<Sent, 'action'>
    sent.push({ action, clientActionId: body.clientActionId })
    const reply = round.post(action, body as never)
    if (answers.lost > 0) {
      answers.lost -= 1
      return route.abort('connectionreset')
    }
    return route.fulfill({ status: reply.status, json: reply.body })
  })
  const live = await serveLive(page)
  await page.goto('/lobby')
  await expect(board(page)).toHaveCSS('opacity', '1')
  await expect.poll(live.topics).toEqual([topic])
  return { round, live, sent, lobby, loseAnswers: (count: number) => { answers.lost = count } }
}

const time = (page: Page): Locator => page.getByRole('timer')
const finished = (page: Page): Locator => page.getByRole('heading', { name: 'You finished!' })
const settled = (page: Page) =>
  page.waitForFunction(() => document.getAnimations().every(animation => animation.playState === 'finished' || animation.effect?.getTiming().iterations === Infinity))

/** Every text is readable, and nothing makes the page scroll sideways, in both color schemes. */
async function readable(page: Page, name: string, texts: string, testInfo: TestInfo) {
  for (const dark of [false, true]) {
    await theme(page, dark)
    await settled(page)
    expect(await contrastFailures(page.locator(texts))).toEqual([])
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
    if (testInfo.project.name === 'chromium') {
      await page.screenshot({ path: testInfo.outputPath(`${name}-${page.viewportSize()!.width}-${dark ? 'dark' : 'light'}.png`) })
    }
  }
  await theme(page, false)
}

/** What the page draws is what the server has saved (FR-055, FR-110). */
async function showsSaved(page: Page, round: ReturnType<typeof roundServer>) {
  const saved = round.view().snapshot.filter(({ capacity }) => capacity > 0).map(({ edge, direction, capacity }) => [`residual-${edge}:${direction}`, String(capacity)])
  await expect.poll(async () => Object.fromEntries(await board(page).getByTestId(/^residual-/).evaluateAll(numbers =>
    numbers.map(number => [number.getAttribute('data-testid'), number.textContent?.match(/\d+/)?.[0]])))).toEqual(Object.fromEntries(saved))
}

for (const screen of screens) {
  test(`the bar and the network fit and stay readable at ${screen.width}px`, async ({ page }, testInfo) => {
    await page.setViewportSize(screen)
    await page.emulateMedia({ reducedMotion: 'reduce' })
    const { live, lobby } = await serveRound(page, { mode: 'CHALLENGE', penalties: true, minutes: 120, secondsLeft: 7_199 })
    await saveMoves(page, 2, 'Save move')
    await barFits(page)
    const bar = page.getByRole('banner')
    await expect(bar).toContainText('Challenge')
    await expect(page.getByRole('heading', { level: 1 })).toHaveAccessibleName(screen.width < 768 ? 'Round 2' : 'Round 2 of 3')
    // The narrowest phones have no room for the round's name, and nothing leads out of a round.
    const shown = (await page.getByRole('heading', { level: 1 }).boundingBox())!.width > 1
    expect(shown).toBe(screen.width >= 360)
    await expect(bar.getByRole('link')).toHaveCount(0)
    await readable(page, 'round', 'header span, header h1 span, header button, main button, main p', testInfo)

    // The longest message there is, over two lines on a phone: the network makes room for it.
    const full = (await board(page).boundingBox())!
    Object.assign(lobby, { hostAwaySince: new Date().toISOString(), closesAt: new Date(Date.now() + 300 * second).toISOString() })
    live.send(topic, 'HOST_AWAY', { hostAwaySince: lobby.hostAwaySince, closesAt: lobby.closesAt })
    const message = page.getByText('Waiting for the host… Keep playing, your round goes on.')
    await expect(message).toBeVisible()
    live.drop()
    await expect(page.getByTestId('connection-banner')).toContainText('Connection lost')
    const [line, smaller] = [(await page.getByTestId('connection-banner').boundingBox())!, (await board(page).boundingBox())!]
    expect(smaller.y).toBeGreaterThanOrEqual(line.y + line.height - 1)
    expect(Math.round(smaller.y + smaller.height)).toBe(Math.round(full.y + full.height))
    await barFits(page)
    await readable(page, 'round-messages', '[role=status], [data-testid=connection-banner] p', testInfo)
    // A player can go on with a move meanwhile.
    await pick(page, ['S', 'A'])
    await expect(path(page)).toHaveText('SA')
  })
}

for (const screen of [phone, computer]) {
  test(`a Guided round from the first move to the finish at ${screen.width}px, with a refresh on the way`, async ({ page }, testInfo) => {
    await page.setViewportSize(screen)
    await page.emulateMedia({ reducedMotion: 'reduce' })
    const { round, sent } = await serveRound(page)
    const [first] = solution
    await enterMove(page, first.nodes, first.amount, first.edits)
    await capacity(page, 'A', 'C').fill('2')
    await save(page)
    await expect(capacity(page, 'A', 'C')).toBeFocused()
    await expect(page.getByRole('alert')).toBeVisible()
    await capacity(page, 'A', 'C').fill('1')
    await save(page)
    await expectMoves(page, 1)
    for (const [index, move] of solution.slice(1, 3).entries()) {
      await enterMove(page, move.nodes, move.amount, move.edits)
      await save(page)
      await expectMoves(page, index + 2)
    }
    await undoMove(page)
    await expectMoves(page, 2)

    await page.reload()
    await expect(board(page)).toHaveCSS('opacity', '1')
    await expectMoves(page, 2)
    await showsSaved(page, round)
    await openMoves(page)
    await expect(rows(page)).toHaveCount(4)
    await page.getByRole('button', { name: 'Redo', exact: true }).click()
    await expectMoves(page, 3)
    const last = solution[3]
    await enterMove(page, last.nodes, last.amount, last.edits)
    await save(page)
    await expectMoves(page, 4)
    // Every action has an ID of its own.
    expect(new Set(sent.map(({ clientActionId }) => clientActionId)).size).toBe(sent.length)

    await enterFinalAnswer(page, '11', ['A', 'B'], ['A->C', 'B->D'])
    await sendFinalAnswer(page)
    await expect(finished(page)).toBeFocused()
    await expect(page.getByText(/^[34]:\d\d$/)).toBeVisible()
    await expect(page.getByText(/^Round ends in \d:\d\d$/)).toBeVisible()
    await expect(board(page)).toHaveCount(0)
    await readable(page, 'finished', 'main h1, main p, main strong, main span', testInfo)

    const shown = await page.getByText(/^[34]:\d\d$/).textContent()
    await page.reload()
    await expect(page.getByText(shown!, { exact: true })).toBeVisible()
    await expect(finished(page)).toBeVisible()
    await expect(board(page)).toHaveCount(0)
  })

  test(`a Challenge round keeps wrong numbers and counts wrong answers at ${screen.width}px`, async ({ page }, testInfo) => {
    await page.setViewportSize(screen)
    await page.emulateMedia({ reducedMotion: 'reduce' })
    const { round } = await serveRound(page, { mode: 'CHALLENGE', penalties: true })
    const [first] = solution
    await enterMove(page, first.nodes, first.amount, first.edits)
    await capacity(page, 'A', 'C').fill('9')
    await save(page, 'Save move')
    await expectMoves(page, 1)
    await expect(page.getByTestId(residual('A->C'))).toContainText('9')
    await page.reload()
    await expect(board(page)).toHaveCSS('opacity', '1')
    await expect(page.getByTestId(residual('A->C'))).toContainText('9')
    await showsSaved(page, round)

    await enterFinalAnswer(page, '11', ['A', 'B'], ['A->C', 'B->D'])
    await finalAnswer(page).getByRole('button', { name: 'Submit final answer' }).click()
    await expect(page.getByRole('alertdialog')).toContainText('A wrong answer costs 50 points.')
    await readable(page, 'cost', '[role=alertdialog] h2, [role=alertdialog] p, [role=alertdialog] button', testInfo)
    await answer(page, 'Submit')
    await expect(page.getByRole('alert')).toContainText('One of your moves is incorrect.')
    await expect(page.getByRole('alert')).toContainText('Incorrect final submissions: 1 (−50 pts)')
    await readable(page, 'wrong-answer', '[role=alert], [role=alert] span', testInfo)
    // The sheet doesn't cover more of the network than before.
    if (screen === phone) {
      const [sheet, network] = [(await finalAnswer(page).boundingBox())!, (await page.getByRole('application').boundingBox())!]
      expect(Math.round(sheet.y)).toBeGreaterThanOrEqual(Math.round(network.y + network.height) - 1)
    }

    await finalAnswer(page).getByRole('button', { name: 'Back to moves' }).click()
    await openMoves(page)
    await readable(page, 'moves', '[role=dialog] h2, [role=dialog] button, [role=dialog] span', testInfo)
    await page.getByRole('button', { name: 'Restart', exact: true }).click()
    const question = page.getByRole('alertdialog', { name: 'Restart?' })
    await expect(question.getByRole('button', { name: 'Cancel' })).toBeFocused()
    await readable(page, 'restart', '[role=alertdialog] h2, [role=alertdialog] p, [role=alertdialog] button', testInfo)
    await answer(page, 'Restart')
    await expect(page.getByText("You're now at the start.")).toBeVisible()
    await expectMoves(page, 0)
    await showsSaved(page, round)

    await saveMoves(page, 4, 'Save move')
    await enterFinalAnswer(page, '11', ['A', 'B'], ['A->C', 'B->D'])
    await sendFinalAnswer(page)
    await expect(finished(page)).toBeVisible()
    expect(round.view().incorrectFinalSubmissions).toBe(1)
  })
}

test("the fields stay above a phone's keyboard under a message, and everything can be reached", async ({ page }, testInfo) => {
  await page.setViewportSize(phone)
  const { live } = await serveRound(page)
  await saveMoves(page, 2)
  // The longest path of the network: eight fields.
  await enterMove(page, solution[2].nodes, solution[2].amount)
  live.drop()
  const line = page.getByTestId('connection-banner')
  await expect(line).toBeVisible()
  for (const scrolled of [0, 120]) {
    await keyboard(page, 290, scrolled)
    // What the player sees of the page: between the scrolled-off part and the keyboard.
    const [top, bottom] = [scrolled, phone.height - 290 + scrolled]
    const inView = async (part: Locator) => {
      const box = (await part.boundingBox())!
      return box.y >= top - 1 && box.y + box.height <= bottom + 1
    }
    for (const [from, to] of solution[2].edits) {
      await capacity(page, from, to).focus()
      await expect.poll(() => inView(capacity(page, from, to))).toBe(true)
    }
    await expect.poll(() => inView(page.getByRole('banner'))).toBe(true)
    await expect.poll(() => inView(line)).toBe(true)
    const check = page.getByRole('button', { name: 'Check move' })
    await check.scrollIntoViewIfNeeded()
    await expect.poll(() => inView(check)).toBe(true)
    if (testInfo.project.name === 'chromium') await page.screenshot({ path: testInfo.outputPath(`keyboard-${scrolled}.png`) })
  }
})

test('a move whose answer gets lost is sent again and saved once', async ({ page, browserName }, testInfo) => {
  await page.setViewportSize(phone)
  const { round, sent, loseAnswers } = await serveRound(page)
  const [first] = solution
  await enterMove(page, first.nodes, first.amount, first.edits)
  loseAnswers(2)
  await save(page)
  await expect(page.getByRole('button', { name: 'Saving…' })).toBeVisible()
  if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath('saving.png') })
  await expectMoves(page, 1)

  expect(sent).toHaveLength(3)
  expect(new Set(sent.map(({ clientActionId }) => clientActionId)).size).toBe(1)
  expect(round.view().history).toHaveLength(1)
  await showsSaved(page, round)
})

test('the last minute is amber, the last seconds are red, and at 0:00 the board closes', async ({ page }, testInfo) => {
  await page.setViewportSize(phone)
  await page.emulateMedia({ reducedMotion: 'reduce' })
  const { live, lobby } = await serveRound(page, { secondsLeft: 16 })
  const color = () => time(page).evaluate(element => getComputedStyle(element).color)
  const amber = await color()
  await readable(page, 'last-minute', '[role=timer]', testInfo)
  await pick(page, ['S', 'A'])
  await expect.poll(color, { timeout: 12 * second }).not.toBe(amber)
  await readable(page, 'last-seconds', '[role=timer]', testInfo)

  await expect(page.getByRole('heading', { name: "Time's up!" })).toBeVisible({ timeout: 12 * second })
  await expect(board(page)).toHaveCount(0)
  await readable(page, 'time-up', 'main h1', testInfo)
  Object.assign(lobby, { state: 'BETWEEN_ROUNDS', rounds: (lobby.rounds as { roundNumber: number; state: string }[]).map(round => round.roundNumber === 2 ? { ...round, state: 'ENDED' } : round) })
  live.send(topic, 'ROUND_ENDED', { roundNumber: 2 })
  await expect(page.getByRole('heading', { name: 'Round 2 finished' })).toBeVisible()
  await expect(page.getByText(/Round 3 starts soon/)).toBeVisible()
})

test('a round can be played with the keyboard alone', async ({ page }) => {
  await page.setViewportSize(computer)
  const { round } = await serveRound(page)
  const [first] = solution
  for (const node of first.nodes) {
    await page.getByTestId(`node-${node}`).focus()
    await page.keyboard.press('Enter')
  }
  await next(page).focus()
  await page.keyboard.press('Enter')
  await page.keyboard.type(first.amount)
  await page.keyboard.press('Enter')
  for (const [, , value] of first.edits) {
    await page.keyboard.type(value)
    await page.keyboard.press('Enter')
  }
  await expectMoves(page, 1)
  await showsSaved(page, round)
  await submitSolution(page).focus()
  await page.keyboard.press('Enter')
  await page.keyboard.type('4')
  await page.keyboard.press('Enter')
  await expect(finalAnswer(page)).toContainText('Nodes')
})

test.describe('on a touch screen', () => {
  test.skip(({ browserName }) => browserName === 'firefox', 'Playwright has no touch screen for Firefox')
  test.use({ hasTouch: true, isMobile: true, viewport: phone })

  test('a move is played with a thumb', async ({ page }) => {
    const { round } = await serveRound(page)
    const [first] = solution
    for (const node of first.nodes) await page.getByTestId(`node-${node}`).tap()
    await next(page).tap()
    await page.keyboard.type(first.amount)
    await next(page).tap()
    for (const [from, to, value] of first.edits) await capacity(page, from, to).fill(value)
    await page.getByRole('button', { name: 'Check move' }).tap()
    await expectMoves(page, 1)
    await showsSaved(page, round)
  })
})
