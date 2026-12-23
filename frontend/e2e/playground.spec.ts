import { expect, test } from '@playwright/test'
import type { Page } from '@playwright/test'
import { residual, targets } from './board'
import { enterFinalAnswer } from './final-answer'

async function selectPath(page: Page, nodes = ['S', 'A', 'B', 'D', 'T']) {
  for (const id of nodes) await page.getByTestId(`node-${id}`).click()
  await page.getByRole('button', { name: 'Enter bottleneck' }).click()
}

async function residualStep(page: Page, bottleneck = '3') {
  await page.getByLabel('Bottleneck value').fill(bottleneck)
  await page.getByRole('button', { name: 'Edit residual capacities' }).click()
}

async function firstResiduals(page: Page, first = '5') {
  for (const [from, to, value] of [
    ['S', 'A', first], ['A', 'S', '3'], ['A', 'B', '0'], ['B', 'A', '3'],
    ['B', 'D', '3'], ['D', 'B', '3'], ['D', 'T', '4'], ['T', 'D', '3'],
  ]) await page.getByLabel(`New residual ${from} to ${to}`, { exact: true }).fill(value)
}

test('Guided rejects a wrong completed move, then records manually entered values and restores Undo', async ({ page }) => {
  const errors: string[] = []
  page.on('pageerror', error => errors.push(error.message))
  await page.goto('/playground')
  await selectPath(page)
  await residualStep(page)
  await expect(page.getByLabel('New residual S to A', { exact: true })).toHaveValue('8')
  await page.getByRole('button', { name: 'Check & record move' }).click()
  await expect(page.getByRole('alert')).toContainText('Edge S->A is on the path: subtract the bottleneck (3) from its capacity.')
  await expect(page.getByLabel('Recorded move count')).toHaveText('0')
  await firstResiduals(page)
  await page.getByRole('button', { name: 'Check & record move' }).click()
  await expect(page.getByLabel('Recorded move count')).toHaveText('1')
  await expect(page.getByTestId(residual('S->A'))).toHaveText('5')
  await expect(page.getByTestId(residual('B->A'))).toHaveText('3')
  await page.getByRole('button', { name: 'Undo last move', exact: true }).click()
  await expect(page.getByLabel('Recorded move count')).toHaveText('0')
  await expect(page.getByTestId(residual('S->A'))).toHaveText('8')
  await expect(page.getByTestId(residual('B->A'))).toHaveCount(0)
  expect(errors).toEqual([])
})

test('Challenge records incorrect values without correctness feedback, and checks only on final submission', async ({ page }) => {
  await page.goto('/playground')
  await page.getByRole('button', { name: 'Challenge', exact: true }).click()
  await selectPath(page)
  await residualStep(page, '99')
  await firstResiduals(page, '99')
  await page.getByRole('button', { name: 'Record draft move' }).click()
  await expect(page.getByLabel('Recorded move count')).toHaveText('1')
  await expect(page.getByTestId(residual('S->A'))).toHaveText('99')
  await expect(page.getByRole('alert')).toHaveCount(0)
  await expect(page.getByRole('status')).toContainText('Draft recorded locally')
  await enterFinalAnswer(page, '99')
  await page.getByRole('button', { name: 'Submit final answer' }).click()
  await expect(page.getByText('One of your moves is incorrect.', { exact: false })).toBeVisible()
  await page.getByRole('button', { name: 'Undo last move', exact: true }).click()
  await expect(page.getByTestId(residual('S->A'))).toHaveText('8')
})

test('backward edges can be selected and manually augmented without conflating directions', async ({ page }) => {
  await page.goto('/playground')
  await selectPath(page)
  await residualStep(page)
  await firstResiduals(page)
  await page.getByRole('button', { name: 'Check & record move' }).click()
  await page.getByTestId('node-S').click()
  await page.getByTestId(residual('S->B')).click()
  await page.getByTestId(residual('B->A')).click()
  await page.getByTestId('node-C').click()
  await page.getByTestId('node-T').click()
  await page.getByRole('button', { name: 'Enter bottleneck' }).click()
  await residualStep(page)
  for (const [from, to, value] of [
    ['S', 'B', '2'], ['B', 'S', '3'], ['A', 'B', '3'], ['B', 'A', '0'],
    ['A', 'C', '2'], ['C', 'A', '3'], ['C', 'T', '1'], ['T', 'C', '3'],
  ]) await page.getByLabel(`New residual ${from} to ${to}`, { exact: true }).fill(value)
  await page.getByRole('button', { name: 'Check & record move' }).click()
  await expect(page.getByLabel('Recorded move count')).toHaveText('2')
  await expect(page.getByTestId(residual('A->B'))).toHaveText('3')
  await expect(page.getByTestId(residual('B->A'))).toHaveCount(0)
  await page.getByRole('button', { name: 'Undo last move', exact: true }).click()
  await expect(page.getByTestId(residual('B->A'))).toHaveText('3')
})

for (const viewport of [{ width: 320, height: 740 }, { width: 390, height: 844 }, { width: 768, height: 1024 }, { width: 1440, height: 900 }]) {
  test(`layout and manual editing work at ${viewport.width}px`, async ({ page }) => {
    await page.setViewportSize(viewport)
    await page.goto('/playground')
    await expect(page.getByTestId('node-S')).toBeVisible()
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
    await page.getByTestId(residual('C->T')).waitFor()
    await expect.poll(() => page.locator('.network-node').evaluateAll(nodes => {
      const controls = document.querySelector('.react-flow__controls')!.getBoundingClientRect()
      return nodes.every(node => {
        const box = node.getBoundingClientRect()
        return box.right <= controls.left || box.left >= controls.right || box.bottom <= controls.top || box.top >= controls.bottom
      })
    })).toBe(true)
    const box = await page.getByTestId('node-S').boundingBox()
    expect(box!.width).toBeGreaterThanOrEqual(44)
    expect(box!.height).toBeGreaterThanOrEqual(44)
    await selectPath(page, ['S', 'A', 'C', 'T'])
    await residualStep(page, '4')
    await expect(page.getByLabel('New residual C to T', { exact: true })).toBeVisible()
    await page.getByLabel('New residual C to T', { exact: true }).fill('0')
    await expect(page.getByLabel('New residual T to C', { exact: true })).toHaveValue('0')
    await page.getByRole('button', { name: /Your next move/ }).click()
    await expect(page.getByRole('button', { name: /Your next move/ })).toHaveAttribute('aria-expanded', 'false')
    await page.getByRole('button', { name: /Your next move/ }).click()
    await expect(page.getByLabel('New residual C to T', { exact: true })).toHaveValue('0')
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
  })
}

test('node selection works with the keyboard, backtracking trims the route, and mode changes confirm data loss', async ({ page }) => {
  await page.goto('/playground')
  const source = page.getByTestId('node-S')
  // React Flow hides nodes until it has measured them, and a hidden node can't take focus.
  await expect(source).toBeVisible()
  await source.focus()
  await page.keyboard.press('Enter')
  await page.getByTestId('node-A').focus()
  await page.keyboard.press('Enter')
  await page.getByTestId('node-B').click()
  await page.getByRole('button', { name: 'Remove B and following nodes from path' }).click()
  await expect(page.getByLabel('Selected path')).toHaveText('SA')
  await page.getByRole('button', { name: 'Challenge', exact: true }).click()
  await expect(page.getByRole('dialog')).toBeVisible()
  await page.getByRole('button', { name: 'Keep working' }).click()
  await expect(page.getByLabel('Selected path')).toHaveText('SA')
  await page.getByRole('button', { name: 'Challenge', exact: true }).click()
  await page.getByRole('button', { name: 'Start fresh', exact: true }).click()
  await expect(page.getByRole('button', { name: 'Challenge', exact: true })).toHaveAttribute('aria-pressed', 'true')
  await expect(page.getByLabel('Selected path')).toContainText('Tap S')
})

test('phone touch targets support a complete manual move', async ({ browser, browserName }) => {
  test.skip(browserName !== 'chromium', 'Touch/mobile emulation is checked in Chromium; Firefox covers responsive desktop contexts.')
  const context = await browser.newContext({ viewport: { width: 390, height: 844 }, isMobile: true, hasTouch: true, baseURL: 'http://127.0.0.1:4173' })
  try {
    const page = await context.newPage()
    await page.goto('/playground')
    for (const node of ['S', 'A', 'C', 'T']) await page.getByTestId(`node-${node}`).tap()
    await page.getByRole('button', { name: 'Enter bottleneck' }).tap()
    await residualStep(page, '4')
    for (const [a, b, value] of [['S', 'A', '4'], ['A', 'S', '4'], ['A', 'C', '1'], ['C', 'A', '4'], ['C', 'T', '0'], ['T', 'C', '4']]) {
      await page.getByLabel(`New residual ${a} to ${b}`, { exact: true }).tap()
      await page.getByLabel(`New residual ${a} to ${b}`, { exact: true }).fill(value)
    }
    await page.getByRole('button', { name: 'Check & record move' }).tap()
    await expect(page.getByLabel('Recorded move count')).toHaveText('1')
    await expect(page.getByTestId(residual('S->A'))).toHaveText('4')
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
  } finally { await context.close() }
})

// Four moves that reach the maximum flow, 11.
const solution = [
  { nodes: ['S', 'A', 'C', 'T'], amount: '4', edits: [['S','A','4'],['A','S','4'],['A','C','1'],['C','A','4'],['C','T','0'],['T','C','4']] },
  { nodes: ['S', 'B', 'D', 'T'], amount: '5', edits: [['S','B','0'],['B','S','5'],['B','D','1'],['D','B','5'],['D','T','2'],['T','D','5']] },
  { nodes: ['S', 'A', 'C', 'D', 'T'], amount: '1', edits: [['S','A','3'],['A','S','5'],['A','C','0'],['C','A','5'],['C','D','2'],['D','C','1'],['D','T','1'],['T','D','6']] },
  { nodes: ['S', 'A', 'B', 'D', 'T'], amount: '1', edits: [['S','A','2'],['A','S','6'],['A','B','2'],['B','A','1'],['B','D','0'],['D','B','6'],['D','T','0'],['T','D','7']] },
]

async function solve(page: Page, submit: 'Check & record move' | 'Record draft move') {
  for (const [index, move] of solution.entries()) {
    await selectPath(page, move.nodes)
    await residualStep(page, move.amount)
    for (const [a, b, value] of move.edits) await page.getByLabel(`New residual ${a} to ${b}`, { exact: true }).fill(value)
    await page.getByRole('button', { name: submit }).click()
    await expect(page.getByLabel('Recorded move count')).toHaveText(String(index + 1))
  }
}

test('a complete Challenge solution is verified only after an explicit flow and cut submission', async ({ page }) => {
  await page.goto('/playground')
  await page.getByRole('button', { name: 'Challenge', exact: true }).click()
  await solve(page, 'Record draft move')
  await expect(page.getByRole('status')).toContainText('Draft recorded locally')
  await expect(page.getByText('Practice complete.', { exact: false })).toHaveCount(0)
  await enterFinalAnswer(page, '11', ['A', 'B'], ['A->C', 'B->D'])
  await page.getByRole('button', { name: 'Submit final answer' }).click()
  await expect(page.getByText('Solution verified locally.', { exact: false })).toBeVisible()
  await expect(page.getByText('Practice complete.', { exact: false })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Undo last move', exact: true })).toBeDisabled()
})

test('any minimum cut finishes the game, not only the one next to S', async ({ page }) => {
  await page.goto('/playground')
  await solve(page, 'Check & record move')
  await enterFinalAnswer(page, '11', ['A', 'B', 'C', 'D'], ['C->T'])
  await page.getByRole('button', { name: 'Submit final answer' }).click()
  await expect(page.getByRole('alert')).toContainText('The cut is not a minimum cut.')
  await page.getByRole('checkbox', { name: 'Cut edge D to T', exact: true }).check()
  await page.getByRole('button', { name: 'Submit final answer' }).click()
  await expect(page.getByText('Practice complete.', { exact: false })).toBeVisible()
})

test('forward and backward labels of a recorded move retain separate hit targets at every screen size', async ({ page }) => {
  await page.goto('/playground')
  await selectPath(page)
  await residualStep(page)
  await firstResiduals(page)
  await page.getByRole('button', { name: 'Check & record move' }).click()
  await expect(page.getByTestId(residual('A->S'))).toHaveText('3')
  for (const width of [320, 390, 768, 1440]) {
    await page.setViewportSize({ width, height: 900 })
    await page.locator('.graph-canvas').scrollIntoViewIfNeeded()
    await expect.poll(async () => page.locator('.edge-label').evaluateAll(elements => elements.flatMap(element => {
      const rectangle = element.getBoundingClientRect()
      const hit = document.elementFromPoint(rectangle.x + rectangle.width / 2, rectangle.y + rectangle.height / 2)?.closest('button')
      return hit === element ? [] : [element.getAttribute('data-testid')]
    }))).toEqual([])
    await page.getByTestId('node-S').click()
    await page.getByTestId(residual('S->A')).click()
    await expect(page.getByLabel('Selected path')).toHaveText('SA')
    await page.getByRole('button', { name: 'Clear draft path' }).click()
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
    await expect.poll(() => page.locator('.react-flow__edge').evaluateAll((edges, nodes) => edges.every(edge => {
      const path = edge.querySelector<SVGPathElement>('.react-flow__edge-path')!
      const end = path.getPointAtLength(path.getTotalLength()).matrixTransform(path.getScreenCTM()!)
      const target = nodes[edge.getAttribute('data-id')!]
      const node = document.querySelector(`[data-testid="node-${target}"]`)!.getBoundingClientRect()
      return Math.hypot(end.x - node.x - node.width / 2, end.y - node.y - node.height / 2) > node.width / 2 + 7
    }), targets)).toBe(true)
  }
})

test('Guided errors appear above the graph, point to the field, and keep the entered values', async ({ page }) => {
  await page.goto('/playground')
  await selectPath(page)
  await residualStep(page)
  await page.getByRole('button', { name: 'Check & record move' }).click()
  const alert = page.getByRole('alert')
  await expect(alert).toContainText('Check your move')
  await expect(alert).toHaveCSS('color', 'rgb(185, 28, 28)')
  expect((await alert.boundingBox())!.y).toBeLessThan((await page.locator('.workspace').boundingBox())!.y)
  await page.getByRole('button', { name: 'Review this field' }).click()
  await expect(page.getByLabel('New residual S to A', { exact: true })).toBeFocused()
  await expect(page.getByLabel('New residual S to A', { exact: true })).toHaveAttribute('aria-invalid', 'true')
  await page.getByRole('button', { name: 'Bottleneck', exact: true }).click()
  await page.getByLabel('Bottleneck value').fill('99')
  await page.getByRole('button', { name: 'Residuals', exact: true }).click()
  await page.getByRole('button', { name: 'Check & record move' }).click()
  await expect(alert).toContainText('Bottleneck 99 is more than Edge S->A can carry.')
  await page.getByRole('button', { name: 'Review this field' }).click()
  await expect(page.getByLabel('Bottleneck value')).toBeFocused()
  await expect(page.getByLabel('Bottleneck value')).toHaveValue('99')
})

test('typed move values survive step navigation and path changes require confirmation', async ({ page }) => {
  await page.goto('/playground')
  await selectPath(page)
  await residualStep(page)
  await page.getByLabel('New residual S to A', { exact: true }).fill('5')
  await page.getByRole('button', { name: 'Bottleneck', exact: true }).click()
  await expect(page.getByLabel('Bottleneck value')).toHaveValue('3')
  await page.getByRole('button', { name: 'Residuals', exact: true }).click()
  await expect(page.getByLabel('New residual S to A', { exact: true })).toHaveValue('5')
  await page.getByRole('button', { name: 'Select path', exact: true }).click()
  await page.getByRole('button', { name: 'Remove A and following nodes from path' }).click()
  await expect(page.getByRole('dialog')).toContainText('Discard your entered move values?')
  await page.getByRole('button', { name: 'Keep working' }).click()
  await expect(page.getByLabel('Selected path')).toHaveText('SABDT')
  await page.getByRole('button', { name: 'Residuals', exact: true }).click()
  await expect(page.getByLabel('New residual S to A', { exact: true })).toHaveValue('5')
  await page.getByRole('button', { name: 'Select path', exact: true }).click()
  await page.getByRole('button', { name: 'Remove A and following nodes from path' }).click()
  await page.getByRole('button', { name: 'Discard values and change path' }).click()
  await expect(page.getByLabel('Selected path')).toHaveText('S')
})

test('final entries survive recorded changes, current moves block checking, and reset clears all attempt data', async ({ page }) => {
  await page.goto('/playground')
  await enterFinalAnswer(page, '11', ['A'])
  await page.getByRole('button', { name: 'Submit final answer' }).click()
  await expect(page.getByText('The flow is not maximum.', { exact: false })).toBeVisible()
  await page.getByRole('button', { name: 'Back to solving' }).click()
  await selectPath(page)
  await expect(page.getByRole('button', { name: 'Submit solution', exact: true })).toBeDisabled()
  await expect(page.getByText('Record your current move or clear its path before checking your final solution.')).toBeVisible()
  await residualStep(page)
  await firstResiduals(page)
  await page.getByRole('button', { name: 'Check & record move' }).click()
  await page.getByRole('button', { name: 'Submit solution', exact: true }).click()
  await expect(page.getByLabel('Your maximum-flow value')).toHaveValue('11')
  await expect(page.getByText('The flow is not maximum.', { exact: false })).toHaveCount(0)
  await page.getByRole('button', { name: 'Select reachable nodes', exact: true }).click()
  await expect(page.getByRole('checkbox', { name: 'Reachable node A', exact: true })).toBeChecked()
  await page.getByRole('button', { name: 'Undo last move', exact: true }).click()
  await page.getByRole('button', { name: 'Submit solution', exact: true }).click()
  await expect(page.getByLabel('Your maximum-flow value')).toHaveValue('11')
  await page.getByRole('checkbox', { name: 'Show edges with capacity 0' }).check()
  for (let reset = 0; reset < 2; reset++) {
    await page.getByRole('button', { name: 'Reset playground' }).click()
    await page.getByRole('button', { name: 'Start fresh', exact: true }).click()
    await page.getByRole('button', { name: 'Submit solution', exact: true }).click()
    await expect(page.getByLabel('Your maximum-flow value')).toHaveValue('')
    await expect(page.getByRole('checkbox', { name: 'Show edges with capacity 0' })).toBeChecked()
    await page.getByLabel('Your maximum-flow value').fill('7')
  }
})

test('a dead end in the entered Challenge graph offers a structural back action', async ({ page }) => {
  await page.goto('/playground')
  await page.getByRole('button', { name: 'Challenge', exact: true }).click()
  await selectPath(page)
  await residualStep(page)
  await firstResiduals(page)
  await page.getByLabel('New residual B to D', { exact: true }).fill('0')
  await page.getByLabel('New residual B to A', { exact: true }).fill('0')
  await page.getByRole('button', { name: 'Record draft move' }).click()
  await page.getByTestId('node-S').click()
  await page.getByTestId('node-B').click()
  await expect(page.getByText('No next step from this node.', { exact: true })).toBeVisible()
  await expect(page.getByRole('alert')).toHaveCount(0)
  await page.getByRole('button', { name: 'Back one node' }).click()
  await expect(page.getByLabel('Selected path')).toHaveText('S')
})

test('mobile touch drags pan from blank canvas and capacity labels without selecting a path', async ({ browser, browserName }) => {
  test.skip(browserName !== 'chromium', 'Native touch drag uses Chromium CDP; Firefox covers mouse and keyboard interactions.')
  const context = await browser.newContext({ viewport: { width: 390, height: 844 }, isMobile: true, hasTouch: true, baseURL: 'http://127.0.0.1:4173' })
  try {
    const page = await context.newPage()
    await page.goto('/playground')
    await expect(page.getByTestId('node-S')).toBeVisible()
    const cdp = await context.newCDPSession(page)
    async function drag(x: number, y: number) {
      await cdp.send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: [{ x, y }] })
      for (let step = 1; step <= 6; step++) {
        await cdp.send('Input.dispatchTouchEvent', { type: 'touchMove', touchPoints: [{ x: x + step * 7, y: y - step * 6 }] })
      }
      await cdp.send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] })
    }
    const viewport = page.locator('.react-flow__viewport')
    const canvas = (await page.locator('.graph-canvas').boundingBox())!
    const initial = await viewport.getAttribute('style')
    await drag(canvas.x + 25, canvas.y + 180)
    await expect(viewport).not.toHaveAttribute('style', initial!)
    const panned = await viewport.getAttribute('style')
    const label = (await page.getByTestId(residual('S->A')).boundingBox())!
    await drag(label.x + label.width / 2, label.y + label.height / 2)
    await expect(viewport).not.toHaveAttribute('style', panned!)
    await expect(page.getByLabel('Selected path')).toContainText('Tap S')
    // Gestures outside the graph must still scroll the page normally.
    const before = await page.evaluate(() => window.scrollY)
    await drag(7, 720)
    await expect.poll(() => page.evaluate(() => window.scrollY)).toBeGreaterThan(before)
  } finally { await context.close() }
})


test('touch panning works when touch emulation is enabled after the canvas has mounted', async ({ page, browserName, context }) => {
  test.skip(browserName !== 'chromium', 'DevTools touch-mode switching uses Chromium CDP.')
  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto('/playground')
  await expect(page.getByTestId('node-S')).toBeVisible()
  const cdp = await context.newCDPSession(page)
  await cdp.send('Emulation.setTouchEmulationEnabled', { enabled: true, maxTouchPoints: 5 })
  const viewport = page.locator('.react-flow__viewport')
  const before = await viewport.getAttribute('style')
  const box = (await page.locator('.graph-canvas').boundingBox())!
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
  await expect(page.getByLabel('Selected path')).toContainText('Tap S')
})


test('tapping a selected graph node or path chip unselects its suffix without clearing the whole path', async ({ page }) => {
  await page.goto('/playground')
  for (const node of ['S', 'A', 'C', 'T']) await page.getByTestId(`node-${node}`).click()
  await page.getByTestId('node-T').click()
  await expect(page.getByLabel('Selected path')).toHaveText('SAC')
  await expect(page.getByTestId(residual('C->T'))).toHaveAttribute('data-available', 'true')
  await page.getByTestId('node-T').click()
  await page.getByTestId('node-C').click()
  await expect(page.getByLabel('Selected path')).toHaveText('SA')
  await expect(page.getByTestId('node-C')).toHaveAttribute('aria-pressed', 'false')
  await page.getByRole('button', { name: 'Remove A and following nodes from path' }).click()
  await expect(page.getByLabel('Selected path')).toHaveText('S')
  await page.getByTestId('node-S').click()
  await expect(page.getByLabel('Selected path')).toContainText('Tap S')
  await expect(page.getByTestId('node-S')).toHaveAttribute('aria-pressed', 'false')
})
