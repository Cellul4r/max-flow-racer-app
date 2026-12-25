import { expect, test } from '@playwright/test'
import type { Locator, Page } from '@playwright/test'
import { easyGraph, hardGraph } from '../src/test/networks'
import { board, edgeId, namesIn, openBoard, original, residual } from './board'
import { enterFinalAnswer, finalAnswer, flowField, result, sendFinalAnswer } from './final-answer'
import { answer, back, chooseMode, editor, enterMove, expectMoves, lookAt, lookingBack, next, path, pick, save, saveMoves, submitSolution } from './play'

const phone = { width: 390, height: 664 }
const computer = { width: 1440, height: 900 }
/** The right answer after all four moves of `solution`. */
const rightAnswer = ['11', ['A', 'B'], ['A->C', 'B->D']] as [string, string[], string[]]
const button = (page: Page, name: string) => page.getByRole('button', { name, exact: true })
const originalBoard = (page: Page) => page.getByRole('application', { name: 'Interactive original network' })
const fits = (page: Page) => page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)
/** What is chosen on the network: the nodes, or the edges. */
const chosen = (page: Page, kind: 'node' | 'edge') => page.getByTestId(new RegExp(`^${kind}-`)).evaluateAll(buttons =>
  buttons.filter(each => each.getAttribute('aria-pressed') === 'true').map(each => each.getAttribute('data-testid')!))
/** Where the nodes and numbers of the network are, in whole pixels. */
const places = (page: Page) => page.locator('[role=application] :is(button[data-testid^="node-"], button[data-testid^="edge-"], button[data-testid^="residual-"])').evaluateAll(parts => parts.map(part => {
  const { x, y, width, height } = part.getBoundingClientRect()
  return { name: part.getAttribute('data-testid')!, x: x + width / 2, y: y + height / 2, width }
}))
const nodePlaces = async (page: Page) => (await places(page)).filter(({ name }) => name.startsWith('node-')).map(({ name, x, y, width }) => [name, x, y, width].map(part => typeof part === 'number' ? Math.round(part) : part))
/** Where the nodes are once the board has fitted the network to a new window. */
async function settled(page: Page) {
  let last = await nodePlaces(page)
  await expect.poll(async () => {
    await page.evaluate(() => new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(resolve))))
    const [before, now] = [last, await nodePlaces(page)]
    last = now
    return now.join() === before.join()
  }).toBe(true)
  return last
}

async function dash(page: Page, edge: string) {
  return page.locator(`[data-id="${edgeId(edge)}"] .react-flow__edge-path`).evaluate(element =>
    getComputedStyle(element).strokeDasharray.match(/[\d.]+/g)?.map(Number) ?? [],
  )
}

test('candidate edges are dotted, selected directions remain distinct, and the lines of the path strip meet its circles', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await openBoard(page)
  await expect(page.getByText('Forward edge', { exact: true })).toBeVisible()
  await expect(page.getByText('Backward edge', { exact: true })).toBeVisible()
  const legend = await page.locator('[data-legend-kind]').evaluateAll(elements => elements.map(element => ({
    kind: element.getAttribute('data-legend-kind'), head: element.querySelector('path')!.getAttribute('d'),
    line: element.querySelector('line')!.getAttribute('stroke-dasharray'),
  })))
  expect(legend.find(item => item.kind === 'forward')!.head).toContain('M 25 6')
  expect(legend.find(item => item.kind === 'backward')!.head).toContain('M 1 6')
  expect(legend.find(item => item.kind === 'available')!.line).toBe('1 7')
  await page.getByTestId('node-S').click()
  expect(await dash(page, 'S->A')).toEqual([1, 7])
  await expect(page.locator(`[data-id="${edgeId('S->A')}"] .react-flow__edge-path`)).toHaveCSS('stroke-linecap', 'round')
  await page.getByTestId('node-A').click()
  expect(await dash(page, 'S->A')).toEqual([])
  expect(await dash(page, 'A->B')).toEqual([1, 7])
  await page.getByTestId('node-B').click()
  for (const width of [320, 390, 768, 1440]) {
    await page.setViewportSize({ width, height: 700 })
    const offsets = await path(page).evaluate(strip => {
      const middle = (element: Element) => { const box = element.getBoundingClientRect(); return box.y + box.height / 2 }
      const circles = [...strip.querySelectorAll('button')].map(middle)
      return [...strip.querySelectorAll('[data-backward]')].map((line, index) => Math.abs(middle(line) - circles[index + 1]))
    })
    expect(offsets).toHaveLength(2)
    expect(Math.max(...offsets)).toBeLessThan(1)
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  }
  await page.getByRole('button', { name: 'Clear', exact: true }).click()
  await enterMove(page, ['S', 'A', 'B', 'D', 'T'], '3', [
    ['S','A','5'], ['A','S','3'], ['A','B','0'], ['B','A','3'], ['B','D','3'], ['D','B','3'], ['D','T','4'], ['T','D','3'],
  ])
  await save(page)
  await pick(page, ['S', 'B'])
  expect(await dash(page, 'B->A')).toEqual([1, 7])
  await page.getByTestId(residual('B->A')).click()
  expect(await dash(page, 'B->A')).toEqual([6, 5])
})

test('the three steps show the right network, choose nothing for the player, and keep everything', async ({ page }) => {
  const errors: string[] = []
  page.on('pageerror', error => errors.push(error.message))
  await openBoard(page)
  await saveMoves(page, 1)
  await expect(page.getByTestId(residual('C->T'))).toHaveCount(0)
  const above = (await editor(page).boundingBox())!
  expect((await submitSolution(page).boundingBox())!.y).toBeGreaterThanOrEqual(above.y + above.height)

  await submitSolution(page).click()
  await expect(editor(page)).toHaveCount(0)
  await expect(submitSolution(page)).toHaveCount(0)
  await expect(flowField(page)).toBeFocused()
  await expect(flowField(page)).toHaveValue('')
  // Tapping the network does nothing in this step.
  await page.getByTestId('node-A').click({ force: true })
  await flowField(page).fill('-1')
  await next(page).click()
  await expect(page.getByRole('alert')).toHaveText('The maximum flow must be a whole number from 0 to 9,999.')
  await flowField(page).fill('4')
  await page.keyboard.press('Enter')

  // The nodes are chosen on the player's own network.
  await expect(finalAnswer(page)).toContainText('Tap every node S can still reach.')
  await expect(page.getByTestId(residual('T->C'))).toHaveText('4')
  expect(await chosen(page, 'node')).toEqual(['node-S'])
  await expect(page.getByTestId('node-S')).toBeDisabled()
  await pick(page, ['T', 'A', 'B', 'A'])
  expect(await chosen(page, 'node')).toEqual(['node-S', 'node-B', 'node-T'])
  await next(page).click()

  // The edges are chosen on the original network, where those nodes stay marked.
  await expect(finalAnswer(page)).toContainText('Tap the edges of the minimum cut.')
  await expect(originalBoard(page)).toBeVisible()
  await expect(page.getByText('Selected cut edge', { exact: true })).toBeVisible()
  await expect(page.getByTestId(original('C->T'))).toHaveText('4')
  await expect(page.getByTestId(/^edge-/)).toHaveCount(8)
  expect(await chosen(page, 'edge')).toEqual([])
  expect(await chosen(page, 'node')).toEqual(['node-S', 'node-B', 'node-T'])
  await page.getByTestId(original('C->T')).click()
  await page.getByTestId(original('S->B')).click()
  await page.getByTestId(original('S->B')).click()
  expect(await chosen(page, 'edge')).toEqual([original('C->T')])

  await back(page).click()
  expect(await chosen(page, 'node')).toEqual(['node-S', 'node-B', 'node-T'])
  await back(page).click()
  await expect(flowField(page)).toHaveValue('4')
  await button(page, 'Back to moves').click()
  await expect(board(page)).toBeVisible()
  await expect(page.getByTestId(residual('C->T'))).toHaveCount(0)
  await expect(page.getByTestId(residual('T->C'))).toHaveText('4')
  expect(await chosen(page, 'node')).toEqual([])
  await expectMoves(page, 1)

  await submitSolution(page).click()
  await expect(flowField(page)).toHaveValue('4')
  await next(page).click()
  await next(page).click()
  expect(await chosen(page, 'edge')).toEqual([original('C->T')])
  await expect(page.getByRole('alert')).toHaveCount(0)
  expect(errors).toEqual([])
})

test('a summary comes before the answer is sent, and "Cancel" goes back to it', async ({ page }) => {
  await page.setViewportSize(phone)
  await openBoard(page)
  await saveMoves(page, 4)
  await enterFinalAnswer(page, ...rightAnswer)
  await button(page, 'Submit final answer').click()
  const summary = page.getByRole('alertdialog', { name: 'Submit this answer?' })
  await expect(summary).toContainText('Your moves are checked too.')
  await expect(summary.getByRole('definition')).toHaveText(['11', 'S, A, B', 'A → C, B → D'])
  await expect(summary).toBeInViewport({ ratio: 1 })
  await answer(page, 'Cancel')
  await expect(summary).toHaveCount(0)
  await expect(button(page, 'Submit final answer')).toBeFocused()
  await expect(result(page)).toHaveCount(0)
  await sendFinalAnswer(page)
  await expect(result(page)).toBeVisible()
})

test('a wrong answer names only the first wrong part, keeps everything, and leads to that part', async ({ page }) => {
  await page.setViewportSize(phone)
  await openBoard(page)
  await chooseMode(page, 'Challenge')
  // A wrong capacity in the first move, a wrong flow and a wrong cut: only the move is named.
  await enterMove(page, ['S', 'A', 'C', 'T'], '4', [['S', 'A', '5'], ['A', 'S', '4'], ['A', 'C', '1'], ['C', 'A', '4'], ['C', 'T', '0'], ['T', 'C', '4']])
  await save(page, 'Save move')
  await enterFinalAnswer(page, '7', ['T'], ['S->A'])
  const before = await nodePlaces(page)
  await sendFinalAnswer(page)
  const verdict = page.getByRole('alert')
  await expect(verdict).toHaveText('One of your moves is incorrect.')
  await expect(finalAnswer(page)).toBeFocused()
  expect(await nodePlaces(page)).toEqual(before)
  await expect(finalAnswer(page).getByRole('button')).toHaveText(['Edit answer', 'Back to moves'])
  await button(page, 'Back to moves').click()
  await page.getByRole('button', { name: /^Moves/ }).click()
  await button(page, 'Undo').click()
  await saveMoves(page, 4, 'Save move')

  // The right moves now, and still the same wrong answer.
  await submitSolution(page).click()
  await expect(flowField(page)).toHaveValue('7')
  await next(page).click()
  expect(await chosen(page, 'node')).toEqual(['node-S', 'node-T'])
  await next(page).click()
  expect(await chosen(page, 'edge')).toEqual([original('S->A')])
  await sendFinalAnswer(page)
  await expect(verdict).toHaveText('The flow is not maximum.')
  await expect(finalAnswer(page).getByRole('button')).toHaveText(['Back to moves', 'Edit answer'])
  await button(page, 'Edit answer').click()
  await expect(flowField(page)).toBeFocused()
  await expect(verdict).toHaveCount(0)
  await flowField(page).fill('11')
  await next(page).click()
  await next(page).click()
  await sendFinalAnswer(page)
  await expect(verdict).toHaveText('The cut is not a minimum cut.')
  await button(page, 'Edit answer').click()
  expect(await chosen(page, 'node')).toEqual(['node-S', 'node-T'])
  await pick(page, ['T', 'A', 'B'])
  await next(page).click()
  await sendFinalAnswer(page)
  // Going on with the edges takes the verdict away too.
  await expect(verdict).toHaveText('The cut is not a minimum cut.')
  for (const edge of ['S->A', 'A->C', 'B->D']) await page.getByTestId(original(edge)).click()
  await expect(verdict).toHaveCount(0)
  await sendFinalAnswer(page)
  await expect(result(page)).toBeVisible()
})

for (const size of [phone, computer]) {
  test(`a right answer shows the flow, the moves, and the flow moving through the network at ${size.width}px`, async ({ page }) => {
    await page.setViewportSize(size)
    await openBoard(page)
    await saveMoves(page, 4)
    await enterFinalAnswer(page, ...rightAnswer)
    await expect(page.getByTestId('edge-flow')).toHaveCount(0)
    await sendFinalAnswer(page)
    await expect(result(page).getByRole('heading', { name: 'You solved it!' })).toBeFocused()
    await expect(result(page)).toContainText('11')
    await expect(result(page)).toContainText('Maximum flow, in 4 moves')
    const again = button(page, 'Try this one again')
    await expect(again).toBeInViewport({ ratio: 1 })
    expect(await fits(page)).toBe(true)
    // The minimum cut stays marked, and every edge that carries flow shows it. Here that is all of them.
    await expect(originalBoard(page)).toBeVisible()
    expect(await chosen(page, 'edge')).toEqual(['A->C', 'B->D'].map(original))
    await expect(page.getByTestId('edge-flow')).toHaveCount(8)
    for (const place of await places(page)) await expect(page.getByTestId(place.name)).toBeInViewport({ ratio: .99 })
    const moving = () => page.getByTestId('edge-flow').first().evaluate(line => getComputedStyle(line).animationName)
    expect(await moving()).toBe('network-flow')
    await page.emulateMedia({ reducedMotion: 'reduce' })
    expect(await moving()).toBe('none')

    // The attempt is over: nothing on the network can be changed, but the moves can still be opened.
    await expect(page.getByTestId(original('A->C'))).toBeDisabled()
    await expect(page.getByTestId('node-A')).toBeDisabled()
    await lookAt(page, 1)
    await expect(page.getByTestId('edge-flow')).toHaveCount(0)
    await expect(page.getByTestId(residual('S->A'))).toHaveText('4')
    await lookingBack(page).getByRole('button', { name: 'Back' }).click()
    await expect(result(page)).toBeVisible()
    await expect(page.getByTestId('edge-flow')).toHaveCount(8)

    // Once more on the same network, without a question.
    await again.click()
    await expect(page.getByRole('alertdialog')).toHaveCount(0)
    await expect(result(page)).toHaveCount(0)
    await expectMoves(page, 0)
    await expect(page.getByTestId(residual('S->A'))).toHaveText('8')
    await expect(page.getByTestId('node-S')).toBeFocused()
    await submitSolution(page).click()
    await expect(flowField(page)).toHaveValue('')
    await next(page).click()
    await flowField(page).fill('0')
    await next(page).click()
    expect(await chosen(page, 'node')).toEqual(['node-S'])
    await next(page).click()
    expect(await chosen(page, 'edge')).toEqual([])
  })
}

test('dots move only along the edges that carry flow, and only after a right answer', async ({ page }) => {
  await openBoard(page, '/playground?network=easy')
  const { original } = namesIn(easyGraph)
  await enterMove(page, ['S', '2', '4', 'T'], '7', [['S', '2', '2'], ['2', 'S', '7'], ['2', '4', '0'], ['4', '2', '7'], ['4', 'T', '2'], ['T', '4', '7']])
  await save(page)
  await enterMove(page, ['S', '2', '3', 'T'], '2', [['S', '2', '0'], ['2', 'S', '9'], ['2', '3', '1'], ['3', '2', '2'], ['3', 'T', '5'], ['T', '3', '2']])
  await save(page)
  await enterFinalAnswer(page, '8')
  await page.getByTestId(original('S->2')).click()
  await sendFinalAnswer(page)
  await expect(page.getByRole('alert')).toHaveText('The flow is not maximum.')
  await expect(page.getByTestId('edge-flow')).toHaveCount(0)
  await button(page, 'Edit answer').click()
  await flowField(page).fill('9')
  await next(page).click()
  await next(page).click()
  await sendFinalAnswer(page)
  await expect(result(page)).toContainText('Maximum flow, in 2 moves')
  // Nothing went from 3 to 4.
  const flowing = await page.locator('.react-flow__edge:has([data-testid=edge-flow])').evaluateAll(edges => edges.map(edge => `edge-${edge.getAttribute('data-id')}`))
  expect(flowing.sort()).toEqual(['S->2', '2->3', '2->4', '3->T', '4->T'].map(original).sort())
})

test('the whole final answer with the keyboard alone, and the focus is never lost', async ({ page }) => {
  await openBoard(page)
  await saveMoves(page, 4)
  /** Tab until something has the focus, then press Enter on it. */
  async function press(target: Locator, key: 'Tab' | 'Shift+Tab' = 'Tab') {
    for (let stop = 0; stop < 40 && !await target.evaluate(element => element === document.activeElement); stop++) await page.keyboard.press(key)
    await expect(target).toBeFocused()
    await page.keyboard.press('Enter')
  }
  const focused = () => page.evaluate(() => document.activeElement !== document.body)
  await press(submitSolution(page))
  await expect(flowField(page)).toBeFocused()
  await press(button(page, 'Back to moves'))
  await expect(finalAnswer(page)).toHaveCount(0)
  await expect(page.getByTestId('node-S')).toBeFocused()

  await press(submitSolution(page))
  await page.keyboard.type('10')
  await page.keyboard.press('Enter')
  await expect(page.getByText('Tap every node S can still reach.')).toBeFocused()
  // Another Enter doesn't skip the step.
  await page.keyboard.press('Enter')
  await expect(page.getByText('Tap every node S can still reach.')).toBeFocused()
  await press(page.getByTestId('node-B'), 'Shift+Tab')
  await press(page.getByTestId('node-A'), 'Shift+Tab')
  await press(next(page))
  await expect(page.getByText('Tap the edges of the minimum cut.')).toBeFocused()
  await press(page.getByTestId(original('B->D')), 'Shift+Tab')
  await press(page.getByTestId(original('A->C')), 'Shift+Tab')
  await press(button(page, 'Submit final answer'))
  await press(page.getByRole('alertdialog').getByRole('button', { name: 'Submit' }))
  await expect(page.getByRole('alert')).toHaveText('The flow is not maximum.')
  await expect(page.getByRole('alertdialog')).toHaveCount(0)
  await expect(finalAnswer(page)).toBeFocused()
  await press(button(page, 'Edit answer'))
  await expect(flowField(page)).toBeFocused()
  await page.keyboard.type('11')
  await page.keyboard.press('Enter')
  await press(next(page))
  await press(button(page, 'Submit final answer'))
  await press(page.getByRole('alertdialog').getByRole('button', { name: 'Submit' }))
  await expect(page.getByRole('heading', { name: 'You solved it!' })).toBeFocused()
  await press(button(page, 'Try this one again'))
  await expect(page.getByTestId('node-S')).toBeFocused()
  expect(await focused()).toBe(true)
})

for (const [name, address] of [['practice', '/playground'], ['easy', '/playground?network=easy'], ['medium', '/playground?network=medium'], ['hard', '/playground?network=hard']]) {
  test(`${name} network: the final answer never moves it, and nodes stay large enough to tap`, async ({ page }) => {
    await openBoard(page, address)
    for (const size of [{ width: 320, height: 658 }, { width: 360, height: 640 }, phone, { width: 768, height: 1024 }, computer]) {
      await page.setViewportSize(size)
      const at = `at ${size.width}px`
      const start = await settled(page)
      await submitSolution(page).click()
      await flowField(page).fill('11')
      for (const part of [button(page, 'Back to moves'), next(page), flowField(page)]) await expect(part, at).toBeInViewport({ ratio: 1 })
      expect(await nodePlaces(page), at).toEqual(start)
      await next(page).click()
      for (const main of ['Next', 'Submit final answer']) {
        for (const part of [button(page, 'Back'), button(page, main)]) {
          await expect(part, at).toBeInViewport({ ratio: 1 })
          expect((await part.boundingBox())!.height, at).toBeGreaterThanOrEqual(44)
        }
        expect(await nodePlaces(page), at).toEqual(start)
        for (const [node, , , width] of start) {
          expect(width, `${node} ${at}`).toBeGreaterThanOrEqual(44)
          await expect(page.getByTestId(String(node)), at).toBeInViewport({ ratio: .99 })
        }
        const box = (await finalAnswer(page).boundingBox())!
        if (size.width < 768) expect(box.height, at).toBe(100)
        expect(await fits(page), at).toBe(true)
        if (main === 'Next') await next(page).click()
      }
      await sendFinalAnswer(page)
      await expect(page.getByRole('alert'), at).toHaveText('The flow is not maximum.')
      expect(await nodePlaces(page), at).toEqual(start)
      if (size.width < 768) expect((await finalAnswer(page).boundingBox())!.height, at).toBe(100)
      for (const each of ['Back to moves', 'Edit answer']) await expect(button(page, each), at).toBeInViewport({ ratio: 1 })
      expect(await fits(page), at).toBe(true)
      await button(page, 'Back to moves').click()
    }
  })
}

test('a whole answer by touch', async ({ browser, browserName }) => {
  test.skip(browserName !== 'chromium', 'Touch/mobile emulation is checked in Chromium.')
  const context = await browser.newContext({ viewport: phone, isMobile: true, hasTouch: true, baseURL: 'http://127.0.0.1:4173' })
  try {
    const page = await context.newPage()
    await openBoard(page)
    await saveMoves(page, 4)
    await submitSolution(page).tap()
    await flowField(page).fill('11')
    await next(page).tap()
    for (const node of ['T', 'A', 'B', 'T', 'S']) await page.getByTestId(`node-${node}`).tap({ force: true })
    expect(await chosen(page, 'node')).toEqual(['node-S', 'node-A', 'node-B'])
    await next(page).tap()
    for (const edge of ['A->C', 'S->B', 'B->D', 'S->B']) await page.getByTestId(original(edge)).tap()
    expect(await chosen(page, 'edge')).toEqual(['A->C', 'B->D'].map(original))
    await button(page, 'Submit final answer').tap()
    await page.getByRole('alertdialog').getByRole('button', { name: 'Submit' }).tap()
    await expect(result(page)).toContainText('Maximum flow, in 4 moves')
    await button(page, 'Try this one again').tap()
    await expectMoves(page, 0)
  } finally { await context.close() }
})

test('on a phone a tap beside a small number chooses the closest edge, and dragging chooses none', async ({ browser, browserName }) => {
  test.skip(browserName !== 'chromium', 'Touch/mobile emulation is checked in Chromium.')
  const context = await browser.newContext({ viewport: phone, isMobile: true, hasTouch: true, baseURL: 'http://127.0.0.1:4173' })
  try {
    const page = await context.newPage()
    await openBoard(page, '/playground?network=hard')
    await submitSolution(page).tap()
    await flowField(page).fill('20')
    await next(page).tap()
    await next(page).tap()
    await expect(page.getByTestId(/^edge-/)).toHaveCount(hardGraph.edges.length)
    const all = await places(page)
    const [nodes, numbers] = ['node-', 'edge-'].map(kind => all.filter(({ name }) => name.startsWith(kind)))
    const away = (place: { x: number; y: number }, x: number, y: number) => Math.hypot(place.x - x, place.y - y)
    let beside = 0
    for (const [index, { x, y }] of numbers.entries()) {
      // Up to 20 px off, in a different direction for each number.
      for (const [distance, angle] of [[14, index], [20, index * 2 + 1]]) {
        const [tapX, tapY] = [x + distance * Math.cos(angle), y + distance * Math.sin(angle)]
        // The circle of a node is no place to tap for a number.
        if (nodes.some(node => away(node, tapX, tapY) <= node.width * .4 + 1)) continue
        const [closest, second] = numbers.toSorted((a, b) => away(a, tapX, tapY) - away(b, tapX, tapY))
        if (away(second, tapX, tapY) - away(closest, tapX, tapY) < 1) continue
        await page.touchscreen.tap(tapX, tapY)
        await expect.poll(() => chosen(page, 'edge'), `${distance}px from ${numbers[index].name}`).toEqual([closest.name])
        await page.getByTestId(closest.name).tap()
        await expect.poll(() => chosen(page, 'edge')).toEqual([])
        beside++
      }
    }
    expect(beside).toBeGreaterThan(20)
    for (const { x, y } of nodes) await page.touchscreen.tap(x, y)
    expect(await chosen(page, 'edge')).toEqual([])

    const cdp = await context.newCDPSession(page)
    const view = page.locator('.react-flow__viewport')
    const before = await view.getAttribute('style')
    for (const { x, y } of [numbers[0], numbers[7], nodes[4]]) {
      await cdp.send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: [{ x: x + 12, y }] })
      for (let step = 1; step <= 6; step++) await cdp.send('Input.dispatchTouchEvent', { type: 'touchMove', touchPoints: [{ x: x + 12 + step * 5, y: y + step * 5 }] })
      await cdp.send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] })
      await button(page, 'Fit the whole network').tap()
    }
    expect(await chosen(page, 'edge')).toEqual([])
    await expect(view).toHaveAttribute('style', before!)
  } finally { await context.close() }
})

test('with a mouse, the line under the pointer is the one that is chosen', async ({ page }) => {
  await page.setViewportSize(phone)
  await openBoard(page, '/playground?network=hard')
  await submitSolution(page).click()
  await flowField(page).fill('20')
  await next(page).click()
  await next(page).click()
  const numbers = (await places(page)).filter(({ name }) => name.startsWith('edge-'))
  let tried = 0
  for (const { id } of hardGraph.edges) {
    // A place on this line where the number of another edge is the closest one, as near as a finger may miss it.
    const spot = await page.locator(`.react-flow__edge[data-id="${id}"] .react-flow__edge-path`).evaluate((element, { id, numbers }) => {
      const line = element as SVGPathElement
      const screen = line.getScreenCTM()!
      const points = Array.from({ length: 81 }, (_, step) => line.getPointAtLength(line.getTotalLength() * step / 80).matrixTransform(screen))
      const free = points.find(({ x, y }) => {
        const away = ({ x: left, y: top }: { x: number; y: number }) => Math.hypot(left - x, top - y)
        const closest = numbers.toSorted((a, b) => away(a) - away(b))[0]
        return closest.name !== `edge-${id}` && away(closest) < 20 && document.elementFromPoint(x, y)?.closest('.react-flow__edge')?.getAttribute('data-id') === String(id)
      })
      return free ? { x: free.x, y: free.y } : null
    }, { id, numbers })
    if (!spot) continue
    await page.mouse.click(spot.x, spot.y)
    expect(await chosen(page, 'edge')).toEqual([`edge-${id}`])
    await page.getByTestId(`edge-${id}`).click()
    tried++
  }
  expect(tried).toBeGreaterThan(1)
})
