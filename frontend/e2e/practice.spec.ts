import { expect, test } from '@playwright/test'
import type { Locator, Page } from '@playwright/test'
import { startAttempt } from '../src/features/gameplay/attempt'
import { network } from '../src/features/playground/network'
import { easyGraph, hardGraph, mediumGraph } from '../src/test/networks'
import { leavePractice, nodesOf, openBoard, original, residual } from './board'
import { enterFinalAnswer, result, sendFinalAnswer } from './final-answer'
import { answer, chooseMode, enterMove, expectMoves, lookAt, openMoves, pick, rows, save, saveMoves, startAgain, submitSolution, undoMove } from './play'

// What only practice has: another network, a stopwatch, and a game that is still there after a refresh.

const phone = { width: 390, height: 664 }
const computer = { width: 1440, height: 900 }
const screens = [phone, computer]
const graphs = { EASY: easyGraph, MEDIUM: mediumGraph, HARD: hardGraph }
const noon = new Date('2026-12-25T12:00:00')

const bar = (page: Page): Locator => page.getByRole('banner')
const time = (page: Page): Locator => page.getByRole('timer', { name: 'Your time' })
const startTimer = (page: Page): Locator => page.getByRole('button', { name: 'Start timer' })
const stopTimer = (page: Page): Locator => page.getByRole('button', { name: 'Stop timer' })
const levels = (page: Page): Locator => page.getByRole('dialog', { name: 'New network' })
const level = (page: Page, name: string): Locator => levels(page).getByRole('button', { name: new RegExp(`^${name}`) })

/** Plays the server's part: a network of the level that is asked for. Returns the levels, in order. */
async function serveNetworks(page: Page) {
  const asked: string[] = []
  await page.route('**/api/problem-previews', async route => {
    const { difficulty } = route.request().postDataJSON() as { difficulty: keyof typeof graphs }
    asked.push(difficulty)
    await route.fulfill({ json: { difficulty, requestedSeed: '7', generatorVersion: 'dag-v1', graph: graphs[difficulty] } })
  })
  return asked
}

async function askForNetwork(page: Page) {
  if (page.viewportSize()!.width < 768) await page.getByRole('button', { name: 'Menu', exact: true }).click()
  await page.getByRole('button', { name: 'New network', exact: true }).click()
  await expect(levels(page)).toBeVisible()
}

async function solve(page: Page) {
  await saveMoves(page, 4)
  await enterFinalAnswer(page, '11', ['A', 'B'], ['A->C', 'B->D'])
  await sendFinalAnswer(page)
  await expect(result(page)).toBeVisible()
}

/** The bar's parts from left to right: none is cut off, and none lies over the next one. */
async function barFits(page: Page) {
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  const problems = await bar(page).evaluate(header => {
    const parts = [...header.querySelectorAll('a, button, h1, [role=timer], [data-testid=saved-moves]')]
      .filter(part => part.getClientRects().length > 0 && part.getBoundingClientRect().width > 1)
      .map(part => ({ part, box: part.getBoundingClientRect(), name: part.getAttribute('aria-label') ?? part.textContent }))
    const inside = parts.filter(({ box }) => box.left < 0 || box.right > innerWidth + 0.5).map(({ name }) => `${name} is cut off`)
    const small = parts.filter(({ part, box }) => part.matches('button') && (box.height < 40 || (box.width < 40))).map(({ name }) => `${name} is small`)
    const over = parts.flatMap(({ part, box, name }, index) => parts.slice(index + 1)
      .filter(other => !part.contains(other.part) && !(part.parentElement === other.part.parentElement && other.part.matches('[role=timer]')))
      .filter(other => box.right > other.box.left + 0.5 && other.box.right > box.left + 0.5)
      .map(other => `${name} lies over ${other.name}`))
    return [...inside, ...small, ...over]
  })
  expect(problems).toEqual([])
}

test('the playground opens with the network of the start page, without asking the server', async ({ page }) => {
  const asked = await serveNetworks(page)
  await page.goto('/')
  await expect(page.getByText('This one carries 11 at most.')).toBeVisible()
  await expect(page.getByRole('img', { name: 'Network with 6 nodes and 8 edges' })).toBeVisible()
  await page.getByRole('link', { name: 'Try it yourself in the playground' }).click()
  await expect(nodesOf(page)).toHaveCount(network.nodes.length)
  await expect(page.getByTestId('node-D')).toBeVisible()
  expect(asked).toEqual([])
})

for (const screen of screens) {
  test(`a new network takes the old one's place at ${screen.width}px, in the same mode, and the timer waits`, async ({ page }) => {
    await page.setViewportSize(screen)
    const asked = await serveNetworks(page)
    await openBoard(page)
    await chooseMode(page, 'Challenge')
    await askForNetwork(page)
    await expect(levels(page).getByText('Choose a level.', { exact: true })).toBeVisible()
    await expect.poll(async () => Math.min(...await levels(page).getByRole('button').evaluateAll(buttons => buttons.flatMap(button => {
      const { width, height } = button.getBoundingClientRect()
      return [width, height]
    })))).toBeGreaterThanOrEqual(44)
    await page.keyboard.press('Escape')
    await expect(levels(page)).toHaveCount(0)
    // Back where the player came from.
    await expect(page.getByRole('button', { name: screen === phone ? 'Menu' : 'New network', exact: true })).toBeFocused()

    await startTimer(page).click()
    await saveMoves(page, 1, 'Save move')
    await askForNetwork(page)
    await expect(levels(page).getByText('Choose a level. Your moves here are cleared.')).toBeVisible()
    await level(page, 'Hard').click()

    await expect(levels(page)).toHaveCount(0)
    await expect(nodesOf(page)).toHaveCount(hardGraph.nodes.length)
    expect(asked).toEqual(['HARD'])
    await expectMoves(page, 0)
    await expect(time(page)).toHaveCount(0)
    await expect(startTimer(page)).toBeVisible()
    if (screen === phone) await expect(bar(page).getByText('Challenge', { exact: true }).filter({ visible: true })).toBeVisible()
    else await expect(page.getByRole('button', { name: 'Challenge', exact: true })).toHaveAttribute('aria-pressed', 'true')
    // The keyboard goes on where every path starts, and the whole network can be seen.
    await expect(page.getByTestId('node-S')).toBeFocused()
    for (const node of await nodesOf(page).all()) await expect(node).toBeInViewport({ ratio: 0.99 })
    await pick(page, ['S', '2'])
    await expect(page.getByLabel('Selected path')).toContainText('2')
  })

  test(`without a connection the old network and its moves stay at ${screen.width}px`, async ({ page, context }) => {
    await page.setViewportSize(screen)
    await openBoard(page)
    await saveMoves(page, 1)
    await context.setOffline(true)
    await askForNetwork(page)
    await level(page, 'Medium').click()
    await expect(levels(page).getByRole('alert')).toContainText("A new network couldn't be loaded. Yours is still here.")
    await expect(nodesOf(page)).toHaveCount(network.nodes.length)

    await context.setOffline(false)
    await serveNetworks(page)
    await levels(page).getByRole('button', { name: 'Try again' }).click()
    await expect(nodesOf(page)).toHaveCount(mediumGraph.nodes.length)
    await expectMoves(page, 0)
  })

  test(`the timer runs by the clock, and a right answer stops it, at ${screen.width}px`, async ({ page }) => {
    await page.setViewportSize(screen)
    await page.clock.install({ time: noon })
    await openBoard(page)
    await expect(time(page)).toHaveCount(0)
    await startTimer(page).click()
    await expect(time(page)).toHaveText(/^0:0\d$/)
    await page.clock.fastForward('02:00')
    await expect(time(page)).toHaveText(/^2:0\d$/)

    await stopTimer(page).click()
    const stoodAt = await time(page).textContent()
    await page.clock.fastForward('10:00')
    await expect(time(page)).toHaveText(stoodAt!)
    await startTimer(page).click()
    await saveMoves(page, 4)
    await enterFinalAnswer(page, '10', ['A', 'B'], ['A->C', 'B->D'])
    await sendFinalAnswer(page)
    await expect(page.getByRole('alert')).toHaveText('The flow is not maximum.')
    await expect(stopTimer(page)).toBeVisible()
    await page.clock.fastForward('01:00')

    await page.getByRole('button', { name: 'Edit answer' }).click()
    await page.getByRole('textbox', { name: 'What is the maximum flow?' }).fill('11')
    await page.getByRole('button', { name: 'Next', exact: true }).click()
    await page.getByRole('button', { name: 'Next', exact: true }).click()
    await sendFinalAnswer(page)
    await expect(result(page)).toContainText(/Maximum flow, with 4 moves in 3:\d\d/)
    const finishedIn = (await time(page).textContent())!
    await expect(result(page)).toContainText(`in ${finishedIn}`)
    await page.clock.fastForward('05:00')
    await expect(time(page)).toHaveText(finishedIn)
    await expect(startTimer(page).or(stopTimer(page))).toHaveCount(0)

    await page.getByRole('button', { name: 'Try this one again' }).click()
    await expect(startTimer(page)).toBeVisible()
    await expect(time(page)).toHaveCount(0)
  })
}

for (const screen of screens) {
  test(`the timer can be reset on its own at ${screen.width}px, and the moves stay`, async ({ page }) => {
    await page.setViewportSize(screen)
    await page.clock.install({ time: noon })
    const menu = page.getByRole('button', { name: 'Menu', exact: true })
    const reset = page.getByRole('button', { name: 'Reset timer', exact: true })
    const again = page.getByRole('button', { name: 'Start again', exact: true })
    /** With the keyboard. On a phone it is in the menu. */
    const resetTimer = async () => {
      if (screen === phone) await menu.press('Enter')
      await reset.press('Enter')
      await expect(reset).toHaveCount(0)
      await expect(page.getByRole('alertdialog')).toHaveCount(0)
      await expect(time(page)).toHaveCount(0)
      await expect(screen === phone ? menu : startTimer(page)).toBeFocused()
    }
    await openBoard(page)
    // Nothing to reset yet.
    if (screen === phone) await menu.click()
    await expect(again).toBeVisible()
    await expect(reset).toHaveCount(0)
    if (screen === phone) await page.keyboard.press('Escape')

    await startTimer(page).click()
    await saveMoves(page, 4)
    await page.clock.fastForward('02:00')
    await expect(time(page)).toHaveText(/^2:\d\d$/)
    await resetTimer()
    await expectMoves(page, 4)
    // It waits, also after a refresh.
    await page.clock.fastForward('01:00')
    await page.reload()
    await expectMoves(page, 4)
    await expect(time(page)).toHaveCount(0)

    await startTimer(page).click()
    await page.clock.fastForward('00:30')
    await expect(time(page)).toHaveText(/^0:3\d$/)
    await stopTimer(page).click()
    await resetTimer()

    // The time in a result can't be lost.
    await startTimer(page).click()
    await enterFinalAnswer(page, '11', ['A', 'B'], ['A->C', 'B->D'])
    await sendFinalAnswer(page)
    await expect(result(page)).toContainText(/Maximum flow, with 4 moves in 0:\d\d/)
    if (screen === phone) await menu.click()
    await expect(again).toBeVisible()
    await expect(reset).toHaveCount(0)
  })
}

test('starting again and another mode set the timer back, and only moves are asked about', async ({ page }) => {
  await page.setViewportSize(computer)
  await openBoard(page)
  await startTimer(page).click()
  await startAgain(page)
  await expect(page.getByRole('alertdialog')).toHaveCount(0)
  await expect(time(page)).toHaveCount(0)

  await startTimer(page).click()
  await saveMoves(page, 1)
  await startAgain(page)
  await expect(page.getByRole('alertdialog')).toContainText('Your moves and time are cleared. The network stays the same.')
  await answer(page, 'Cancel')
  await expect(time(page)).toBeVisible()
  await chooseMode(page, 'Challenge')
  await answer(page, 'Switch')
  await expect(time(page)).toHaveCount(0)
  await expectMoves(page, 0)
})

test('a refresh brings back the moves, the undone ones, and the timer that ran on', async ({ page }) => {
  await page.setViewportSize(phone)
  await page.clock.install({ time: noon })
  await openBoard(page)
  await startTimer(page).click()
  await saveMoves(page, 2)
  await undoMove(page)
  await expectMoves(page, 1)
  await pick(page, ['S', 'B'])
  await page.clock.fastForward('03:00')
  await page.reload()

  await expect(page.getByTestId(residual('A->S'))).toHaveText('4')
  await expectMoves(page, 1)
  await expect(time(page)).toHaveText(/^3:\d\d$/)
  // The path that was not saved is gone.
  await expect(submitSolution(page)).toBeEnabled()
  await openMoves(page)
  await expect(rows(page)).toHaveCount(3)
  await page.getByRole('button', { name: 'Redo', exact: true }).click()
  await expectMoves(page, 2)
})

test('a refresh keeps the wrong numbers of Challenge Mode, and a network from the server', async ({ page }) => {
  await page.setViewportSize(computer)
  await serveNetworks(page)
  await openBoard(page)
  await chooseMode(page, 'Challenge')
  await askForNetwork(page)
  await level(page, 'Easy').click()
  await expect(nodesOf(page)).toHaveCount(easyGraph.nodes.length)
  await enterMove(page, ['S', '2', '4', 'T'], '7', [['S', '2', '1'], ['2', 'S', '99'], ['2', '4', '0'], ['4', '2', '7'], ['4', 'T', '2'], ['T', '4', '7']])
  await save(page, 'Save move')
  await expectMoves(page, 1)
  await page.reload()

  await expect(nodesOf(page)).toHaveCount(easyGraph.nodes.length)
  await expect(page.getByTestId('residual-1:BACKWARD')).toHaveText('99')
  await expect(page.getByRole('button', { name: 'Challenge', exact: true })).toHaveAttribute('aria-pressed', 'true')
})

for (const screen of screens) {
  test(`a refresh brings back a solved network with its result at ${screen.width}px, and a new one goes on from there`, async ({ page }) => {
    await page.setViewportSize(screen)
    await serveNetworks(page)
    await openBoard(page)
    await startTimer(page).click()
    await solve(page)
    const shown = await result(page).textContent()
    await page.reload()

    await expect(result(page)).toHaveText(shown!)
    await expect(page.getByTestId('edge-flow').first()).toBeAttached()
    for (const edge of ['A->C', 'B->D']) await expect(page.getByTestId(original(edge))).toHaveAttribute('aria-pressed', 'true')
    await lookAt(page, 1)
    await page.getByRole('button', { name: 'Back', exact: true }).click()
    await expect(result(page)).toBeVisible()

    await result(page).getByRole('button', { name: 'New network' }).click()
    // The network is solved, so there is nothing left to lose.
    await expect(levels(page).getByText('Choose a level.', { exact: true })).toBeVisible()
    await level(page, 'Easy').click()
    await expect(nodesOf(page)).toHaveCount(easyGraph.nodes.length)
    await expect(result(page)).toHaveCount(0)
    await expect(page.getByTestId('node-S')).toBeFocused()
  })
}

test('the practice stays in its tab: also after the start page, but not in another tab', async ({ page, context }) => {
  await page.setViewportSize(computer)
  await openBoard(page)
  await saveMoves(page, 1)
  await page.getByRole('link', { name: 'MaxFlow Racer home' }).click()
  await page.getByRole('link', { name: 'Try it yourself in the playground' }).click()
  await expectMoves(page, 1)

  const other = await context.newPage()
  await other.goto('/playground')
  await expectMoves(other, 0)
})

test('a damaged practice starts over', async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem('mfr-practice', '{"attempt":{"graph":{"nodes":[]'))
  await openBoard(page)
  await expect(nodesOf(page)).toHaveCount(network.nodes.length)
  await saveMoves(page, 1)
})

for (const width of [320, 360, 375, 390, 412, 430, 768, 820, 1024, 1280, 1440]) {
  test(`the bar has room for the timer at ${width}px, before and after its first start`, async ({ page }) => {
    await page.setViewportSize({ width, height: width < 768 ? 664 : 800 })
    await leavePractice(page, { attempt: startAttempt(network, 'CHALLENGE') })
    await openBoard(page)
    const title = bar(page).getByRole('heading', { level: 1 })
    const readable = () => title.evaluate(heading => heading.clientWidth > 60 && heading.scrollWidth <= heading.clientWidth)
    // As many moves as fit in two digits.
    const manyMoves = () => page.getByTestId('saved-moves').filter({ visible: true }).evaluateAll(counts => counts.forEach(count => { count.textContent = '12' }))
    await manyMoves()
    await barFits(page)
    expect(await readable()).toBe(width >= 360)

    await page.evaluate(() => {
      const saved = JSON.parse(sessionStorage.getItem('mfr-practice')!)
      sessionStorage.setItem('mfr-practice', JSON.stringify({ ...saved, stopwatch: { before: 6_059_000, since: null } }))
    })
    await page.reload()
    await expect(time(page)).toHaveText('100:59')
    await manyMoves()
    await barFits(page)
    // On most phones the time takes the place of the page's name, and on the narrowest tablets the time with "Reset timer".
    expect(await readable()).toBe(width >= 430 && width !== 768)
  })
}

test('the keyboard alone starts the timer and gets a new network', async ({ page }) => {
  await page.setViewportSize(computer)
  await serveNetworks(page)
  await openBoard(page)
  await startTimer(page).focus()
  await page.keyboard.press('Enter')
  await expect(stopTimer(page)).toBeFocused()
  await page.keyboard.press('Space')
  await expect(startTimer(page)).toBeFocused()

  await page.getByRole('button', { name: 'New network', exact: true }).focus()
  await page.keyboard.press('Enter')
  await expect(level(page, 'Easy')).toBeFocused()
  await page.keyboard.press('Tab')
  await page.keyboard.press('Enter')
  await expect(nodesOf(page)).toHaveCount(mediumGraph.nodes.length)
  await expect(page.getByTestId('node-S')).toBeFocused()
})
