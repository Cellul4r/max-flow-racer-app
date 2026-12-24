import { expect, test } from '@playwright/test'
import type { Locator, Page } from '@playwright/test'
import { board, numbersOf, openBoard, residual, targets } from './board'
import { enterFinalAnswer } from './final-answer'
import { answer, back, bottleneck, capacity, chooseMode, editor, enterCapacities, enterMove, expectMoves, next, path, pick, save, showEmptyEdges, startAgain, submitSolution, undoMove } from './play'
import type { Capacities, Save } from './play'
import { contrastFailures } from './theme-helpers'

const firstPath = ['S', 'A', 'B', 'D', 'T']
const firstMove: Capacities = [
  ['S', 'A', '5'], ['A', 'S', '3'], ['A', 'B', '0'], ['B', 'A', '3'],
  ['B', 'D', '3'], ['D', 'B', '3'], ['D', 'T', '4'], ['T', 'D', '3'],
]
const phone = { width: 390, height: 664 }
const fits = (page: Page) => page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)

test('Guided leads a wrong move to the number to fix, then saves it, and Undo brings the network back', async ({ page }) => {
  const errors: string[] = []
  page.on('pageerror', error => errors.push(error.message))
  await openBoard(page)
  await enterMove(page, firstPath, '3')
  await expect(capacity(page, 'S', 'A')).toHaveValue('8')
  await save(page)
  await expect(page.getByRole('alert')).toHaveText('Edge S->A is on the path: subtract the bottleneck (3) from its capacity.')
  await expect(page.getByRole('alert')).toHaveCSS('color', 'rgb(185, 28, 28)')
  await expect(capacity(page, 'S', 'A')).toBeFocused()
  await expect(capacity(page, 'S', 'A')).toHaveAttribute('aria-invalid', 'true')
  await expectMoves(page, 0)

  await enterCapacities(page, firstMove)
  await back(page).click()
  await bottleneck(page).fill('99')
  await next(page).click()
  await save(page)
  await expect(page.getByRole('alert')).toHaveText('Bottleneck 99 is more than Edge S->A can carry.')
  await expect(bottleneck(page)).toBeFocused()
  await expect(bottleneck(page)).toHaveValue('99')

  await page.keyboard.type('3')
  await next(page).click()
  await save(page)
  await expect(page.getByRole('status')).toHaveText('Correct! Move 1 is saved.')
  await expectMoves(page, 1)
  await expect(page.getByTestId(residual('S->A'))).toHaveText('5')
  await expect(page.getByTestId(residual('B->A'))).toHaveText('3')
  await undoMove(page)
  await expect(page.getByRole('status')).toHaveText('Move undone.')
  await expectMoves(page, 0)
  await expect(page.getByTestId(residual('S->A'))).toHaveText('8')
  await expect(page.getByTestId(residual('B->A'))).toHaveCount(0)
  expect(errors).toEqual([])
})

test('a mistake shakes the message and its field, but neither the network nor the page', async ({ page }, testInfo) => {
  // Stops each shake at its widest point, a quarter of the way.
  await page.addInitScript(() => {
    const play = Element.prototype.animate
    Element.prototype.animate = function (...options) {
      const animation = play.apply(this, options)
      animation.pause()
      animation.currentTime = 75
      return animation
    }
  })
  const left = async (part: Locator) => (await part.boundingBox())!.x
  for (const [motion, shift] of [['no-preference', -6], ['reduce', 0]] as const) {
    await page.setViewportSize(phone)
    await page.emulateMedia({ reducedMotion: motion })
    await openBoard(page)
    await enterMove(page, firstPath, '3')
    const [field, network] = [await left(capacity(page, 'S', 'A')), await page.getByTestId('node-S').boundingBox()]
    await save(page)
    await expect(page.getByRole('alert')).toBeVisible()
    expect(Math.round(await left(capacity(page, 'S', 'A')) - field), motion).toBe(shift)
    expect(Math.round(await left(page.getByRole('alert').locator('span')) - 12), motion).toBe(shift)
    expect(await left(page.getByRole('alert'))).toBe(0)
    expect(await page.getByTestId('node-S').boundingBox()).toEqual(network)
    await expect(capacity(page, 'S', 'A')).toBeFocused()
    expect(await fits(page)).toBe(true)
    await page.screenshot({ path: testInfo.outputPath(`shake-${motion}.png`) })
  }
})

test('Challenge saves wrong numbers without a word about them, and checks only the final answer', async ({ page }) => {
  await openBoard(page)
  await chooseMode(page, 'Challenge')
  await enterMove(page, firstPath, '99', [['S', 'A', '99'], ...firstMove.slice(1)])
  await save(page, 'Save move')
  await expectMoves(page, 1)
  await expect(page.getByTestId(residual('S->A'))).toHaveText('99')
  await expect(page.getByRole('alert')).toHaveCount(0)
  await expect(page.getByRole('status')).toHaveText('Move saved. It will be checked with your final answer.')
  await enterFinalAnswer(page, '99')
  await page.getByRole('button', { name: 'Submit final answer' }).click()
  await expect(page.getByText('One of your moves is incorrect.', { exact: false })).toBeVisible()
  await undoMove(page)
  await expect(page.getByTestId(residual('S->A'))).toHaveText('8')
})

test('a right and a wrong Challenge move look and read the same (FR-075)', async ({ page }) => {
  const seen: string[][] = []
  for (const [amount, capacities] of [['3', firstMove], ['7', [['S', 'A', '1'], ['T', 'D', '9']]]] as [string, Capacities][]) {
    await page.setViewportSize(phone)
    await openBoard(page)
    await chooseMode(page, 'Challenge')
    await enterMove(page, firstPath, amount, capacities)
    await save(page, 'Save move')
    await expectMoves(page, 1)
    // React numbers its own IDs per page.
    seen.push(await Promise.all([editor(page), page.getByRole('banner')].map(async part => (await part.innerHTML()).replaceAll(/_r_\w+_/g, 'id'))))
  }
  expect(seen[1]).toEqual(seen[0])
})

test('a backward edge can be on the path, and its two directions stay apart', async ({ page }) => {
  await openBoard(page)
  await enterMove(page, firstPath, '3', firstMove)
  await save(page)
  await pick(page, ['S'])
  await page.getByTestId(residual('S->B')).click()
  await page.getByTestId(residual('B->A')).click()
  await expect(path(page).locator('[data-backward=true]')).toHaveCount(1)
  await enterMove(page, ['C', 'T'], '3', [
    ['S', 'B', '2'], ['B', 'S', '3'], ['A', 'B', '3'], ['B', 'A', '0'],
    ['A', 'C', '2'], ['C', 'A', '3'], ['C', 'T', '1'], ['T', 'C', '3'],
  ])
  await save(page)
  await expectMoves(page, 2)
  await expect(page.getByTestId(residual('A->B'))).toHaveText('3')
  await expect(page.getByTestId(residual('B->A'))).toHaveCount(0)
  await undoMove(page)
  await expect(page.getByTestId(residual('B->A'))).toHaveText('3')
})

for (const viewport of [{ width: 320, height: 658 }, phone, { width: 768, height: 1024 }, { width: 1440, height: 900 }]) {
  test(`every step fits at ${viewport.width}px, and "Submit solution" waits for the move`, async ({ page }) => {
    await page.setViewportSize(viewport)
    await openBoard(page)
    const small = viewport.width < 768
    const reason = page.getByText('Record your current move or clear its path before checking your final solution.')
    await expect(submitSolution(page)).toBeEnabled()
    await pick(page, ['S', 'A', 'C', 'T'])
    // A phone has no room for a button that is off, so "Clear" and "Next" take its place.
    if (small) await expect(submitSolution(page)).toHaveCount(0)
    else {
      await expect(submitSolution(page)).toBeDisabled()
      await expect(reason).toBeVisible()
    }
    expect(await fits(page)).toBe(true)
    await next(page).click()
    await bottleneck(page).fill('4')
    await expect(next(page)).toBeInViewport({ ratio: 1 })
    expect(await fits(page)).toBe(true)
    await next(page).click()
    await capacity(page, 'C', 'T').fill('0')
    await expect(capacity(page, 'T', 'C')).toHaveValue('0')
    for (const part of [capacity(page, 'S', 'A'), capacity(page, 'T', 'C'), page.getByRole('button', { name: 'Check move' })]) await expect(part).toBeInViewport({ ratio: 1 })
    expect(await fits(page)).toBe(true)
    await back(page).click()
    await next(page).click()
    await expect(capacity(page, 'C', 'T')).toHaveValue('0')
  })
}

test('a whole move with the keyboard alone, and the focus is never lost', async ({ page }) => {
  await openBoard(page)
  const focused = () => page.evaluate(() => document.activeElement !== document.body)
  /** Tab until something has the focus, then press Enter on it. */
  async function press(target: Locator, key: 'Tab' | 'Shift+Tab' = 'Tab') {
    for (let stop = 0; stop < 40 && !await target.evaluate(element => element === document.activeElement); stop++) await page.keyboard.press(key)
    await expect(target).toBeFocused()
    await page.keyboard.press('Enter')
  }
  const node = (label: string) => page.getByTestId(`node-${label}`)
  for (const label of firstPath) await press(node(label))
  await expect(path(page)).toHaveText('SABDT')
  await press(next(page))
  await expect(bottleneck(page)).toBeFocused()
  await page.keyboard.type('3')
  await page.keyboard.press('Enter')
  for (const [, , value] of firstMove) {
    await page.keyboard.type(value)
    await page.keyboard.press('Enter')
  }
  await expectMoves(page, 1)
  await expect(node('S')).toBeFocused()

  await page.keyboard.press('Enter')
  await press(page.getByRole('button', { name: 'Clear', exact: true }))
  await expect(path(page)).toHaveCount(0)
  await expect(node('S')).toBeFocused()

  // The same after a question: its "Clear" is gone when it closes.
  for (const label of ['S', 'A', 'C', 'T']) await press(node(label))
  await press(next(page))
  await page.keyboard.type('4')
  await press(back(page))
  await expect(next(page)).toBeFocused()
  await press(page.getByRole('button', { name: 'Clear', exact: true }), 'Shift+Tab')
  await press(page.getByRole('button', { name: 'Clear them' }))
  await expect(page.getByRole('alertdialog')).toHaveCount(0)
  await expect.poll(focused).toBe(true)
  await expect(path(page)).toHaveCount(0)
})

test('the path strip takes nodes off, and changing the mode asks first', async ({ page }) => {
  await openBoard(page)
  await pick(page, ['S', 'A', 'B'])
  await page.getByRole('button', { name: 'Take B off the path' }).click()
  await expect(path(page)).toHaveText('SA')
  await chooseMode(page, 'Challenge')
  await expect(page.getByRole('alertdialog', { name: 'Switch to Challenge?' })).toContainText('Your moves are cleared. The network stays the same.')
  await answer(page, 'Cancel')
  await expect(path(page)).toHaveText('SA')
  await chooseMode(page, 'Challenge')
  await answer(page, 'Switch')
  await expect(page.getByRole('button', { name: 'Challenge', exact: true })).toHaveAttribute('aria-pressed', 'true')
  await expect(page.getByText('Tap S to start your path.')).toBeVisible()
})

test('a complete move by touch', async ({ browser, browserName }) => {
  test.skip(browserName !== 'chromium', 'Touch/mobile emulation is checked in Chromium; Firefox covers responsive desktop contexts.')
  const context = await browser.newContext({ viewport: phone, isMobile: true, hasTouch: true, baseURL: 'http://127.0.0.1:4173' })
  try {
    const page = await context.newPage()
    await openBoard(page)
    for (const node of ['S', 'A', 'C', 'T']) await page.getByTestId(`node-${node}`).tap()
    await next(page).tap()
    await bottleneck(page).tap()
    await page.keyboard.type('4')
    await next(page).tap()
    // A tap selects the number that is there, so typing replaces it.
    for (const [from, to, value] of [['S', 'A', '4'], ['A', 'S', '4'], ['A', 'C', '1'], ['C', 'A', '4'], ['C', 'T', '0'], ['T', 'C', '4']]) {
      await capacity(page, from, to).tap()
      await page.keyboard.type(value)
    }
    await page.getByRole('button', { name: 'Check move' }).tap()
    await expectMoves(page, 1)
    await expect(page.getByTestId(residual('S->A'))).toHaveText('4')
    expect(await fits(page)).toBe(true)
  } finally { await context.close() }
})

for (const width of [320, 360, 768, 1024]) {
  test(`the bar says "Playground", and has room for a timer and "Join game" at ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height: 700 })
    await openBoard(page)
    const name = page.getByRole('heading', { level: 1, name: 'Playground' })
    const readable = () => name.evaluate(heading => heading.clientWidth > 60 && heading.scrollWidth <= heading.clientWidth)
    await expect(name).toBeInViewport({ ratio: 1 })
    expect(await readable()).toBe(true)
    // The stopwatch comes with WEB-7f and a round's timer with WEB-7h.
    await page.getByTestId('timer').evaluate(slot => { slot.textContent = '59:59' })
    expect(await page.getByTestId('timer').evaluate(slot => slot.scrollWidth <= slot.clientWidth)).toBe(true)
    expect(await fits(page)).toBe(true)
    // Only the narrowest phones have no room for both: there the name is left to screen readers.
    expect(await readable()).toBe(width >= 360)
    if (width < 768) await page.getByRole('button', { name: 'Menu', exact: true }).click()
    const join = page.getByRole('link', { name: 'Join game' })
    await expect(join).toBeInViewport({ ratio: 1 })
    await expect.poll(async () => (await join.boundingBox())!.height).toBeGreaterThanOrEqual(44)
    expect(await contrastFailures(join)).toEqual([])
    await join.click()
    await expect(page).toHaveURL(/\/join$/)
  })
}

// Four moves that reach the maximum flow, 11.
const solution: { nodes: string[]; amount: string; edits: Capacities }[] = [
  { nodes: ['S', 'A', 'C', 'T'], amount: '4', edits: [['S','A','4'],['A','S','4'],['A','C','1'],['C','A','4'],['C','T','0'],['T','C','4']] },
  { nodes: ['S', 'B', 'D', 'T'], amount: '5', edits: [['S','B','0'],['B','S','5'],['B','D','1'],['D','B','5'],['D','T','2'],['T','D','5']] },
  { nodes: ['S', 'A', 'C', 'D', 'T'], amount: '1', edits: [['S','A','3'],['A','S','5'],['A','C','0'],['C','A','5'],['C','D','2'],['D','C','1'],['D','T','1'],['T','D','6']] },
  { nodes: ['S', 'A', 'B', 'D', 'T'], amount: '1', edits: [['S','A','2'],['A','S','6'],['A','B','2'],['B','A','1'],['B','D','0'],['D','B','6'],['D','T','0'],['T','D','7']] },
]

async function solve(page: Page, button: Save) {
  for (const [index, move] of solution.entries()) {
    await enterMove(page, move.nodes, move.amount, move.edits)
    await save(page, button)
    await expectMoves(page, index + 1)
  }
}

test('a complete Challenge solution is verified only after an explicit flow and cut submission', async ({ page }) => {
  await openBoard(page)
  await chooseMode(page, 'Challenge')
  await solve(page, 'Save move')
  await expect(page.getByText('Practice complete.', { exact: false })).toHaveCount(0)
  await enterFinalAnswer(page, '11', ['A', 'B'], ['A->C', 'B->D'])
  await page.getByRole('button', { name: 'Submit final answer' }).click()
  await expect(page.getByText('Solution verified locally.', { exact: false })).toBeVisible()
  await expect(page.getByText('Practice complete.', { exact: false })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Undo last move', exact: true })).toBeDisabled()
})

test('any minimum cut finishes the game, not only the one next to S', async ({ page }) => {
  await page.goto('/playground')
  await solve(page, 'Check move')
  await enterFinalAnswer(page, '11', ['A', 'B', 'C', 'D'], ['C->T'])
  await page.getByRole('button', { name: 'Submit final answer' }).click()
  await expect(page.getByRole('alert')).toContainText('The cut is not a minimum cut.')
  await page.getByRole('checkbox', { name: 'Cut edge D to T', exact: true }).check()
  await page.getByRole('button', { name: 'Submit final answer' }).click()
  await expect(page.getByText('Practice complete.', { exact: false })).toBeVisible()
})

test('forward and backward labels of a recorded move retain separate hit targets at every screen size', async ({ page }) => {
  await page.goto('/playground')
  await enterMove(page, firstPath, '3', firstMove)
  await save(page)
  await expect(page.getByTestId(residual('A->S'))).toHaveText('3')
  for (const width of [320, 390, 768, 1440]) {
    await page.setViewportSize({ width, height: 900 })
    await expect.poll(async () => numbersOf(page).evaluateAll(elements => elements.flatMap(element => {
      const rectangle = element.getBoundingClientRect()
      const hit = document.elementFromPoint(rectangle.x + rectangle.width / 2, rectangle.y + rectangle.height / 2)?.closest('button')
      return hit === element ? [] : [element.getAttribute('data-testid')]
    }))).toEqual([])
    await page.getByTestId('node-S').click()
    await page.getByTestId(residual('S->A')).click()
    await expect(path(page)).toHaveText('SA')
    await page.getByRole('button', { name: 'Clear', exact: true }).click()
  }
})


test('available edges follow the displayed path and arrow tips stay outside circular nodes', async ({ page }) => {
  await page.goto('/playground')
  await page.getByTestId('node-S').click()
  await expect(page.getByTestId(residual('S->A'))).toHaveAttribute('data-available', 'true')
  await expect(page.getByTestId(residual('S->B'))).toHaveAttribute('data-available', 'true')
  await expect(page.getByTestId(residual('A->C'))).toHaveAttribute('data-available', 'false')
  await expect(page.getByTestId('node-A')).toHaveAttribute('data-available', 'true')
  await page.getByTestId('node-A').click()
  await expect(page.getByTestId(residual('S->A'))).toHaveAttribute('data-available', 'false')
  await expect(page.getByTestId(residual('A->B'))).toHaveAttribute('data-available', 'true')
  await expect(page.getByTestId(residual('A->C'))).toHaveAttribute('data-available', 'true')
  for (const width of [320, 390, 768, 1440]) {
    await page.setViewportSize({ width, height: 900 })
    // Each arrowhead starts with its tip, which stays clear of the dashed outline around the circle.
    await expect.poll(() => page.locator('.react-flow__edge').evaluateAll((edges, nodes) => edges.every(edge => {
      const arrowhead = edge.querySelector('polygon')!
      const [x, y] = arrowhead.getAttribute('points')!.split(' ')[0].split(',').map(Number)
      const tip = new DOMPoint(x, y).matrixTransform(arrowhead.getScreenCTM()!)
      const target = nodes[edge.getAttribute('data-id')!]
      const circle = document.querySelector(`[data-testid="node-${target}"] > span`)!.getBoundingClientRect()
      return Math.hypot(tip.x - circle.x - circle.width / 2, tip.y - circle.y - circle.height / 2) > circle.width / 2 * 30 / 24
    }), targets)).toBe(true)
  }
})

test('typed numbers survive the steps, and a new path asks before it clears them', async ({ page }) => {
  await openBoard(page)
  await enterMove(page, firstPath, '3', [['S', 'A', '5']])
  await back(page).click()
  await expect(bottleneck(page)).toHaveValue('3')
  await next(page).click()
  await expect(capacity(page, 'S', 'A')).toHaveValue('5')
  // The network stays usable in every step.
  await page.getByTestId('node-A').click()
  await expect(page.getByRole('alertdialog', { name: 'Clear the numbers you typed?' })).toBeVisible()
  await answer(page, 'Keep them')
  await expect(capacity(page, 'S', 'A')).toHaveValue('5')
  await back(page).click()
  await back(page).click()
  await expect(path(page)).toHaveText('SABDT')
  await page.getByRole('button', { name: 'Take A off the path' }).click()
  await answer(page, 'Clear them')
  await expect(path(page)).toHaveText('S')
})

test('the final answer survives further moves, waits for the current one, and "Start again" clears it', async ({ page }) => {
  await openBoard(page)
  await enterFinalAnswer(page, '11', ['A'])
  await page.getByRole('button', { name: 'Submit final answer' }).click()
  await expect(page.getByText('The flow is not maximum.', { exact: false })).toBeVisible()
  await page.getByRole('button', { name: 'Back to solving' }).click()
  await enterMove(page, firstPath, '3', firstMove)
  await expect(submitSolution(page)).toBeDisabled()
  await save(page)
  await submitSolution(page).click()
  await expect(page.getByLabel('Your maximum-flow value')).toHaveValue('11')
  await expect(page.getByText('The flow is not maximum.', { exact: false })).toHaveCount(0)
  await page.getByRole('button', { name: 'Select reachable nodes', exact: true }).click()
  await expect(page.getByRole('checkbox', { name: 'Reachable node A', exact: true })).toBeChecked()
  await undoMove(page)
  await submitSolution(page).click()
  await expect(page.getByLabel('Your maximum-flow value')).toHaveValue('11')
  await showEmptyEdges(page)
  for (let time = 0; time < 2; time++) {
    await startAgain(page)
    await expect(page.getByRole('alertdialog', { name: 'Start again?' })).toBeVisible()
    await answer(page, 'Start again')
    await submitSolution(page).click()
    await expect(page.getByLabel('Your maximum-flow value')).toHaveValue('')
    await expect(page.getByRole('checkbox', { name: 'Show edges with capacity 0' })).toBeChecked()
    await page.getByLabel('Your maximum-flow value').fill('7')
  }
})

test('a phone keeps the network above the final answer, with its nodes still large enough to tap', async ({ page }) => {
  await page.setViewportSize(phone)
  await openBoard(page)
  await submitSolution(page).click()
  await page.getByLabel('Your maximum-flow value').fill('11')
  await page.getByRole('button', { name: 'Select reachable nodes', exact: true }).click()
  await expect(page.getByRole('heading', { name: 'Reachable nodes' })).toBeInViewport({ ratio: 1 })
  for (const node of ['S', 'A', 'B', 'C', 'D', 'T']) {
    await expect(page.getByTestId(`node-${node}`)).toBeInViewport({ ratio: .99 })
    expect((await page.getByTestId(`node-${node}`).boundingBox())!.width).toBeGreaterThanOrEqual(44)
  }
  await pick(page, ['T'])
  await expect(page.getByRole('checkbox', { name: 'Reachable node T', exact: true })).toBeChecked()
})

test('a node the path cannot leave says how to go back', async ({ page }) => {
  await openBoard(page)
  await chooseMode(page, 'Challenge')
  await enterMove(page, firstPath, '3', [...firstMove, ['B', 'D', '0'], ['B', 'A', '0']])
  await save(page, 'Save move')
  await pick(page, ['S', 'B'])
  await expect(page.getByRole('status')).toHaveText("You can't go on from B. Tap B to take it back.")
  await expect(page.getByRole('alert')).toHaveCount(0)
  await pick(page, ['B'])
  await expect(path(page)).toHaveText('S')
})

test('a finger pans from the empty board and from a number, without starting a path or reloading the page', async ({ browser, browserName }) => {
  test.skip(browserName !== 'chromium', 'Native touch drag uses Chromium CDP; Firefox covers mouse and keyboard interactions.')
  const context = await browser.newContext({ viewport: phone, isMobile: true, hasTouch: true, baseURL: 'http://127.0.0.1:4173' })
  try {
    const page = await context.newPage()
    await openBoard(page)
    const cdp = await context.newCDPSession(page)
    async function drag(x: number, y: number) {
      await cdp.send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: [{ x, y }] })
      for (let step = 1; step <= 6; step++) {
        await cdp.send('Input.dispatchTouchEvent', { type: 'touchMove', touchPoints: [{ x: x + step * 7, y: y - step * 6 }] })
      }
      await cdp.send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] })
    }
    const viewport = page.locator('.react-flow__viewport')
    const canvas = (await board(page).boundingBox())!
    const initial = await viewport.getAttribute('style')
    await drag(canvas.x + 25, canvas.y + 180)
    await expect(viewport).not.toHaveAttribute('style', initial!)
    const panned = await viewport.getAttribute('style')
    const label = (await page.getByTestId(residual('S->A')).boundingBox())!
    await drag(label.x + label.width / 2, label.y + label.height / 2)
    await expect(viewport).not.toHaveAttribute('style', panned!)
    await expect(path(page)).toHaveCount(0)
    await expect(page.locator('html')).toHaveCSS('overscroll-behavior-y', 'none')
  } finally { await context.close() }
})


test('touch panning works when touch emulation is enabled after the canvas has mounted', async ({ page, browserName, context }) => {
  test.skip(browserName !== 'chromium', 'DevTools touch-mode switching uses Chromium CDP.')
  await page.setViewportSize(phone)
  await openBoard(page)
  const cdp = await context.newCDPSession(page)
  await cdp.send('Emulation.setTouchEmulationEnabled', { enabled: true, maxTouchPoints: 5 })
  const viewport = page.locator('.react-flow__viewport')
  const before = await viewport.getAttribute('style')
  const box = (await board(page).boundingBox())!
  const x = box.x + 25
  const y = box.y + 180
  await cdp.send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: [{ x, y }] })
  for (let step = 1; step <= 6; step++) {
    await cdp.send('Input.dispatchTouchEvent', { type: 'touchMove', touchPoints: [{ x: x + step * 7, y: y - step * 6 }] })
  }
  await cdp.send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] })
  await expect(viewport).not.toHaveAttribute('style', before!)
  const centerX = box.x + box.width / 2
  const centerY = box.y + box.height / 2
  const touches = (spread: number) => [
    { id: 1, x: centerX - spread, y: centerY }, { id: 2, x: centerX + spread, y: centerY },
  ]
  await cdp.send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: touches(30) })
  await cdp.send('Input.dispatchTouchEvent', { type: 'touchMove', touchPoints: touches(100) })
  await expect.poll(() => viewport.evaluate(element => new DOMMatrix(getComputedStyle(element).transform).a)).toBeCloseTo(2)
  await cdp.send('Input.dispatchTouchEvent', { type: 'touchMove', touchPoints: touches(5) })
  await expect.poll(() => viewport.evaluate(element => new DOMMatrix(getComputedStyle(element).transform).a)).toBeCloseTo(.6)
  await cdp.send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] })
  await expect(path(page)).toHaveCount(0)
})


test('tapping a node on the path takes it and what follows off, on the board and in the strip', async ({ page }) => {
  await page.goto('/playground')
  for (const node of ['S', 'A', 'C', 'T']) await page.getByTestId(`node-${node}`).click()
  await page.getByTestId('node-T').click()
  await expect(path(page)).toHaveText('SAC')
  await expect(page.getByTestId(residual('C->T'))).toHaveAttribute('data-available', 'true')
  await page.getByTestId('node-T').click()
  await page.getByTestId('node-C').click()
  await expect(path(page)).toHaveText('SA')
  await expect(page.getByTestId('node-C')).toHaveAttribute('aria-pressed', 'false')
  await page.getByRole('button', { name: 'Take A off the path' }).click()
  await expect(path(page)).toHaveText('S')
  await page.getByTestId('node-S').click()
  await expect(path(page)).toHaveCount(0)
  await expect(page.getByTestId('node-S')).toHaveAttribute('aria-pressed', 'false')
})
