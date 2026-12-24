import { expect, test } from '@playwright/test'
import type { Locator, Page } from '@playwright/test'
import { network } from '../src/features/playground/network'
import { easyGraph, hardGraph, mediumGraph } from '../src/test/networks'
import { board, namesIn, nodesOf, numbersOf, openBoard } from './board'
import { tokenColor } from './theme-helpers'

const phone = { width: 390, height: 844 }
const desktop = { width: 1440, height: 900 }
const { edgeId, residual } = namesIn(hardGraph)

/** Every node and number by its test ID, with its middle and width in pixels within the board. */
async function places(page: Page) {
  const list = await board(page).locator('[data-testid^="node-"], [data-testid^="residual-"]').evaluateAll(elements => elements.map(element => {
    const frame = element.closest('[role=application]')!.getBoundingClientRect()
    const box = element.getBoundingClientRect()
    return [element.getAttribute('data-testid')!, [box.x + box.width / 2 - frame.x, box.y + box.height / 2 - frame.y, box.width].map(Math.round)] as const
  }))
  return Object.fromEntries(list)
}

/** The nodes or numbers whose circle or label is covered anywhere, or sticks out of the board. */
function covered(elements: Locator) {
  return elements.evaluateAll(buttons => buttons.flatMap(button => {
    const frame = button.closest('[role=application]')!.getBoundingClientRect()
    const box = button.querySelector('span')!.getBoundingClientRect()
    // The middle, and just inside each rounded corner of a number's label or of the square in a node's circle.
    const [near, far] = button.getAttribute('data-testid')!.startsWith('node-') ? [.16, .84] : [.1, .9]
    const visible = [[.5, .5], [near, near], [far, near], [near, far], [far, far]].every(([x, y]) =>
      document.elementFromPoint(box.x + box.width * x, box.y + box.height * y)?.closest('button') === button)
    const inside = box.left >= frame.left && box.top >= frame.top && box.right <= frame.right && box.bottom <= frame.bottom
    return visible && inside ? [] : [button.getAttribute('data-testid')]
  }))
}

/** The edges whose line runs under one of the board's own buttons. */
function linesUnderButtons(page: Page) {
  return board(page).locator('.react-flow__edge').evaluateAll(edges => {
    const buttons = [...document.querySelectorAll('[role=application] .react-flow__panel button')].map(button => button.getBoundingClientRect())
    return edges.flatMap(edge => {
      const line = edge.querySelector<SVGPathElement>('.react-flow__edge-path')!
      const screen = line.getScreenCTM()!
      const points = Array.from({ length: 41 }, (_, step) => line.getPointAtLength(line.getTotalLength() * step / 40).matrixTransform(screen))
      const under = points.some(({ x, y }) => buttons.some(box => x > box.left && x < box.right && y > box.top && y < box.bottom))
      return under ? [edge.getAttribute('data-id')] : []
    })
  })
}

for (const [name, graph] of Object.entries({ practice: network, easy: easyGraph, medium: mediumGraph, hard: hardGraph })) {
  test(`${name} network: from S to T, large enough to tap, and nothing covered, on every screen`, async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 740 })
    await openBoard(page, name === 'practice' ? '/playground' : `/playground?network=${name}`)
    await page.getByRole('checkbox', { name: 'Show edges with capacity 0' }).check()
    for (const size of [{ width: 320, height: 740 }, phone, { width: 768, height: 1024 }, desktop]) {
      await page.setViewportSize(size)
      await board(page).evaluate(element => element.scrollIntoView({ block: 'center' }))
      const at = `at ${size.width}px`

      // S at the top and T at the bottom on phones, left and right on wider screens.
      const [along, across] = size.width < 640 ? [1, 0] : [0, 1]
      await expect.poll(async () => {
        const nodes = Object.entries(await places(page)).filter(([id]) => id.startsWith('node-')).toSorted((a, b) => a[1][along] - b[1][along])
        const middle = (nodes[0][1][across] + nodes.at(-1)![1][across]) / 2
        return [nodes[0][0], nodes.at(-1)![0], Math.abs(nodes[0][1][across] - middle) < 2]
      }, at).toEqual(['node-S', 'node-T', true])
      await expect(nodesOf(page)).toHaveCount(graph.nodes.length)
      await expect(numbersOf(page)).toHaveCount(2 * graph.edges.length)

      expect(await covered(nodesOf(page)), `nodes ${at}`).toEqual([])
      expect(await covered(numbersOf(page)), `numbers ${at}`).toEqual([])
      expect(await linesUnderButtons(page), `lines ${at}`).toEqual([])
      const taps = await nodesOf(page).evaluateAll(nodes => nodes.map(node => node.getBoundingClientRect()).map(({ width, height }) => Math.min(width, height)))
      expect(Math.min(...taps), `tap area ${at}`).toBeGreaterThanOrEqual(44)
      expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), `page width ${at}`).toBe(true)
    }
  })
}

async function enterMove(page: Page, bottleneck: string, capacities: [from: string, to: string, capacity: string][]) {
  await page.getByRole('button', { name: 'Enter bottleneck' }).click()
  await page.getByLabel('Bottleneck value').fill(bottleneck)
  await page.getByRole('button', { name: 'Edit residual capacities' }).click()
  for (const [from, to, capacity] of capacities) await page.getByLabel(`New residual ${from} to ${to}`, { exact: true }).fill(capacity)
}

test('a move on a Hard network by touch: both directions show side by side, and nothing else moves', async ({ browser, browserName }) => {
  test.skip(browserName !== 'chromium', 'Touch emulation is checked in Chromium.')
  const context = await browser.newContext({ viewport: phone, isMobile: true, hasTouch: true, baseURL: 'http://127.0.0.1:4173' })
  try {
    const page = await context.newPage()
    await openBoard(page, '/playground?network=hard')
    const before = await places(page)
    for (const node of ['S', '2', '7', '8', 'T']) await page.getByTestId(`node-${node}`).tap()
    await expect(page.getByLabel('Selected path')).toHaveText('S278T')
    await enterMove(page, '4', [
      ['S', '2', '2'], ['2', 'S', '4'], ['2', '7', '0'], ['7', '2', '4'],
      ['7', '8', '5'], ['8', '7', '4'], ['8', 'T', '13'], ['T', '8', '4'],
    ])
    await page.getByRole('button', { name: 'Check & record move' }).tap()

    await expect(page.getByLabel('Recorded move count')).toHaveText('1')
    await expect(page.getByTestId(residual('S->2'))).toHaveText('2')
    await expect(page.getByTestId(residual('2->S'))).toHaveText('4')
    // 2->7 is used up: only its backward edge is left, in the middle where the forward edge was.
    await expect(page.getByTestId(residual('2->7'))).toHaveCount(0)
    const after = await places(page)
    expect(after[residual('7->2')]).toEqual(before[residual('2->7')])
    const moved = ['S->2', '2->7', '7->8', '8->T'].map(residual)
    for (const [id, place] of Object.entries(before)) if (!moved.includes(id)) expect(after[id], id).toEqual(place)
    await board(page).evaluate(element => element.scrollIntoView({ block: 'center' }))
    expect(await covered(numbersOf(page))).toEqual([])
  } finally { await context.close() }
})

test('after dragging and zooming, Fit shows the whole network again', async ({ page }) => {
  await page.setViewportSize(desktop)
  await openBoard(page, '/playground?network=hard')
  const start = await places(page)
  const box = (await board(page).boundingBox())!
  await page.mouse.move(box.x + 30, box.y + 30)
  await page.mouse.down()
  await page.mouse.move(box.x + 130, box.y + 110, { steps: 5 })
  await page.mouse.up()
  await expect.poll(async () => (await places(page))['node-S'][0]).toBeGreaterThan(start['node-S'][0] + 80)

  await page.getByRole('button', { name: 'Zoom in' }).click()
  await page.getByRole('button', { name: 'Zoom in' }).click()
  await expect.poll(async () => (await places(page))['node-S'][2]).toBeGreaterThan(start['node-S'][2] * 1.3)
  await page.getByRole('button', { name: 'Zoom out' }).click()
  await page.getByRole('button', { name: 'Fit the whole network' }).click()
  await expect.poll(() => places(page)).toEqual(start)

  // A phone pinches instead, so only Fit takes room there.
  await page.setViewportSize(phone)
  await expect(page.getByRole('button', { name: 'Fit the whole network' })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Zoom in' })).toHaveCount(0)
})

test('a pinch zooms, and Fit works by touch', async ({ browser, browserName }) => {
  test.skip(browserName !== 'chromium', 'Two-finger touch uses Chromium CDP.')
  const context = await browser.newContext({ viewport: phone, isMobile: true, hasTouch: true, baseURL: 'http://127.0.0.1:4173' })
  try {
    const page = await context.newPage()
    await openBoard(page, '/playground?network=hard')
    await board(page).evaluate(element => element.scrollIntoView({ block: 'center' }))
    const start = await places(page)
    const box = (await board(page).boundingBox())!
    const fingers = (spread: number) => [-1, 1].map((side, id) => ({ id, x: box.x + box.width / 2 + side * spread, y: box.y + box.height / 2 }))
    const cdp = await context.newCDPSession(page)
    await cdp.send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: fingers(40) })
    await cdp.send('Input.dispatchTouchEvent', { type: 'touchMove', touchPoints: fingers(60) })
    await cdp.send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] })
    await expect.poll(async () => (await places(page))['node-S'][2] / start['node-S'][2]).toBeCloseTo(1.5, 1)
    await page.getByRole('button', { name: 'Fit the whole network' }).tap()
    await expect.poll(() => places(page)).toEqual(start)
  } finally { await context.close() }
})

test('a node or number outside the view moves into it when it gets the keyboard focus', async ({ page }) => {
  await page.setViewportSize(desktop)
  await openBoard(page, '/playground?network=hard')
  const zoomIn = page.getByRole('button', { name: 'Zoom in' })
  for (let time = 0; time < 3; time++) await zoomIn.click()
  const outside = () => board(page).evaluate(element => {
    const [frame, box] = [element, document.activeElement!].map(each => each.getBoundingClientRect())
    return box.left < frame.left || box.top < frame.top || box.right > frame.right || box.bottom > frame.bottom
  })
  const start = await places(page)
  const frame = (await board(page).boundingBox())!
  expect(start['node-T'][0]).toBeGreaterThan(frame.width)

  // The buttons come right after the nodes, and T is the last one.
  await page.getByRole('button', { name: 'Zoom out' }).focus()
  await page.keyboard.press('Shift+Tab')
  await expect(page.getByTestId('node-T')).toBeFocused()
  await expect.poll(outside).toBe(false)
  for (let stop = 0; stop < hardGraph.nodes.length + 3; stop++) {
    await page.keyboard.press('Shift+Tab')
    await expect.poll(outside, `stop ${stop}`).toBe(false)
  }
  await expect(numbersOf(page).and(page.locator(':focus'))).toHaveCount(1)
  await page.getByTestId('node-S').focus()
  await page.keyboard.press('Enter')
  await expect(page.getByTestId(residual('S->2'))).toHaveAttribute('data-available', 'true')
})

test('edges differ by more than color: dashes, thickness, and an empty arrowhead for capacity 0', async ({ page }) => {
  await page.setViewportSize(phone)
  await openBoard(page, '/playground?network=hard')
  await page.getByRole('checkbox', { name: 'Show edges with capacity 0' }).check()
  await page.getByTestId('node-S').click()
  await page.getByTestId('node-2').click()
  const look = (name: string) => page.locator(`[data-id="${edgeId(name)}"]`).evaluate(edge => {
    const line = getComputedStyle(edge.querySelector('.react-flow__edge-path')!)
    const head = getComputedStyle(edge.querySelector('polygon')!)
    return { width: parseFloat(line.strokeWidth), dashes: line.strokeDasharray.match(/[\d.]+/g)?.map(Number) ?? [], filled: head.fill === line.stroke, outlined: head.stroke === line.stroke }
  })
  const [forward, empty, next, chosen] = await Promise.all(['5->6', '6->5', '2->7', 'S->2'].map(look))

  expect(forward).toMatchObject({ dashes: [], filled: true })
  expect(empty).toMatchObject({ dashes: [6, 5], filled: false, outlined: true })
  expect(next).toMatchObject({ dashes: [1, 7], filled: true })
  expect(chosen).toMatchObject({ dashes: [], filled: true })
  expect(empty.width).toBeLessThan(forward.width)
  expect(forward.width).toBeLessThan(next.width)
  expect(next.width).toBeLessThan(chosen.width)
  const outline = (name: string) => page.getByTestId(residual(name)).locator('span')
  await expect(outline('2->7')).toHaveCSS('border-top-style', 'dashed')
  await expect(outline('S->2')).toHaveCSS('border-top-style', 'solid')
  await expect(outline('S->2')).toHaveCSS('border-top-width', '2px')
  // A 0 is as grey as its line in both directions, so the backward edges that carry something stand out.
  await expect(outline('6->5')).toHaveText('0')
  await expect(outline('6->5')).toHaveCSS('color', await tokenColor(page, '--muted-foreground'))
  const legend = page.locator('label', { hasText: 'Show edges with capacity 0' }).locator('svg')
  await expect(legend.locator('path')).toHaveAttribute('fill', 'none')
})

test('the longest numbers, which only a wrong Challenge move leaves, stay inside their labels', async ({ page }) => {
  await page.setViewportSize(phone)
  await openBoard(page)
  await page.getByRole('button', { name: 'Challenge', exact: true }).click()
  for (const node of ['S', 'A', 'C', 'T']) await page.getByTestId(`node-${node}`).click()
  await enterMove(page, '4', [['S', 'A', '9999'], ['A', 'S', '9999'], ['A', 'C', '9999'], ['C', 'A', '9999'], ['C', 'T', '999'], ['T', 'C', '999']])
  await page.getByRole('button', { name: 'Record draft move' }).click()
  // One on the path, one that can come next, and the others as usual.
  await page.getByTestId('node-S').click()
  await page.getByTestId('node-A').click()

  await expect(numbersOf(page).filter({ hasText: /^999/ })).toHaveCount(6)
  expect(await numbersOf(page).locator('span').evaluateAll(labels =>
    labels.filter(label => label.scrollWidth > label.clientWidth).map(label => label.textContent))).toEqual([])
})
