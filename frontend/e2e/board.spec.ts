import { expect, test } from '@playwright/test'
import type { Locator, Page } from '@playwright/test'
import { network } from '../src/features/playground/network'
import { easyGraph, hardGraph, mediumGraph } from '../src/test/networks'
import { board, namesIn, nodesOf, numbersOf, openBoard } from './board'
import { back, bottleneck, capacity, chooseMode, editor, enterMove, expectMoves, next, path, pick, save, showEmptyEdges } from './play'
import { tokenColor } from './theme-helpers'

// What a phone's browser leaves of its screen: an iPhone 13 here, a small Android and a Galaxy S9+ below.
const phone = { width: 390, height: 664 }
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
    await page.setViewportSize({ width: 320, height: 658 })
    await openBoard(page, name === 'practice' ? '/playground' : `/playground?network=${name}`)
    await showEmptyEdges(page)
    for (const size of [{ width: 320, height: 658 }, { width: 360, height: 640 }, phone, { width: 768, height: 1024 }, desktop]) {
      await page.setViewportSize(size)
      const at = `at ${size.width}px`

      // S at the top and T at the bottom on phones and tablets, left and right on a computer.
      const [along, across] = size.width < 1024 ? [1, 0] : [0, 1]
      await expect.poll(async () => {
        const nodes = Object.entries(await places(page)).filter(([id]) => id.startsWith('node-')).toSorted((a, b) => a[1][along] - b[1][along])
        const middle = (nodes[0][1][across] + nodes.at(-1)![1][across]) / 2
        return [nodes[0][0], nodes.at(-1)![0], Math.abs(nodes[0][1][across] - middle) < 2]
      }, at).toEqual(['node-S', 'node-T', true])
      await expect(nodesOf(page)).toHaveCount(graph.nodes.length)
      await expect(numbersOf(page)).toHaveCount(2 * graph.edges.length)

      // Nor by the small sheet, or a button over the network.
      expect(await covered(nodesOf(page)), `nodes ${at}`).toEqual([])
      expect(await covered(numbersOf(page)), `numbers ${at}`).toEqual([])
      expect(await linesUnderButtons(page), `lines ${at}`).toEqual([])
      const taps = await nodesOf(page).evaluateAll(nodes => nodes.map(node => node.getBoundingClientRect()).map(({ width, height }) => Math.min(width, height)))
      expect(Math.min(...taps), `tap area ${at}`).toBeGreaterThanOrEqual(44)
      expect(await page.evaluate(() => {
        const { scrollWidth, scrollHeight } = document.documentElement
        return [scrollWidth <= innerWidth, scrollHeight <= innerHeight]
      }), `the page fits ${at}`).toEqual([true, true])
    }
  })
}

test('the sheet grows over the network, which stays where it is', async ({ page }) => {
  await page.setViewportSize(phone)
  await openBoard(page, '/playground?network=hard')
  const start = await places(page)
  const top = async () => (await editor(page).boundingBox())!.y
  const small = await top()
  expect(phone.height - small).toBeLessThanOrEqual(104)

  await page.getByTestId('node-T').click()
  await expect(page.getByRole('alert')).toHaveText('Every path starts at S.')
  expect(await top(), 'a hint takes the place of the step names').toBe(small)
  await pick(page, ['S', '2', '7', '8', 'T'])
  expect(await top(), 'nor does a path change its height').toBe(small)
  await next(page).click()
  await expect.poll(top).toBeLessThan(small - 60)
  await bottleneck(page).fill('4')
  await next(page).click()
  await expect(capacity(page, 'T', '8')).toBeVisible()
  expect(await places(page)).toEqual(start)
  await back(page).click()
  await back(page).click()
  await expect.poll(top).toBe(small)
  expect(await covered(nodesOf(page))).toEqual([])
})

/** Browsers under test have no phone's keyboard: this reports what one does to the visible part of the page. */
const keyboard = (page: Page, height: number, scrolled: number) => page.evaluate(([height, scrolled]) => {
  Object.defineProperties(window.visualViewport!, {
    height: { configurable: true, get: () => innerHeight - height },
    offsetTop: { configurable: true, get: () => scrolled },
  })
  window.visualViewport!.dispatchEvent(new Event('resize'))
}, [height, scrolled])

test('the longest path shows all its capacities at once, also above the keyboard and with a mistake', async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 658 })
  await openBoard(page, '/playground?network=hard')
  await pick(page, ['S', '3', '4', '5', '6', '7', '8', 'T'])
  await next(page).click()
  // Nothing hides at a side: the smallest of them is what the player looks for.
  await expect(path(page)).toHaveText('S63241151461779817T')
  expect(await path(page).evaluate(strip => strip.scrollWidth <= strip.clientWidth)).toBe(true)
  await expect(path(page)).toBeInViewport({ ratio: 1 })

  await keyboard(page, 290, 0)
  await next(page).click()
  await expect(page.getByRole('alert')).toBeVisible()
  await expect.poll(async () => {
    const boxes = await Promise.all([page.getByRole('alert'), bottleneck(page), next(page)].map(part => part.boundingBox()))
    return boxes.every(box => box!.y >= 48 && box!.y + box!.height <= 658 - 290)
  }).toBe(true)
})

test("a field stays above the phone's keyboard, with the bar still on the screen", async ({ page }) => {
  await page.setViewportSize(phone)
  await openBoard(page, '/playground?network=hard')
  await pick(page, ['S', '2', '7', '8', 'T'])
  await next(page).click()
  const start = await places(page)
  const visible = async (scrolled: number) => {
    const [bar, button] = [await page.getByRole('banner').boundingBox(), await next(page).or(page.getByRole('button', { name: 'Check move' })).boundingBox()]
    return [Math.round(bar!.y), button!.y + button!.height <= phone.height - 290 + scrolled]
  }

  await keyboard(page, 290, 0)
  await expect.poll(() => visible(0)).toEqual([0, true])
  // Safari also scrolls the page a little to reach the field.
  await keyboard(page, 290, 120)
  await expect.poll(() => visible(120)).toEqual([120, true])
  await bottleneck(page).fill('4')
  await next(page).click()
  await capacity(page, 'T', '8').focus()
  await expect(capacity(page, 'T', '8')).toBeInViewport({ ratio: 1 })
  await expect.poll(() => visible(120)).toEqual([120, true])
  expect(await places(page), 'the network keeps its size').toEqual(start)
  // Some iPhones still report the scrolling after the keyboard has closed.
  await keyboard(page, 0, 24)
  await expect.poll(async () => (await page.getByRole('banner').boundingBox())!.y).toBe(0)
})

test('a move on a Hard network by touch: both directions show side by side, and nothing else moves', async ({ browser, browserName }) => {
  test.skip(browserName !== 'chromium', 'Touch emulation is checked in Chromium.')
  const context = await browser.newContext({ viewport: phone, isMobile: true, hasTouch: true, baseURL: 'http://127.0.0.1:4173' })
  try {
    const page = await context.newPage()
    await openBoard(page, '/playground?network=hard')
    const before = await places(page)
    for (const node of ['S', '2', '7', '8', 'T']) await page.getByTestId(`node-${node}`).tap()
    await expect(path(page)).toHaveText('S278T')
    await enterMove(page, [], '4', [
      ['S', '2', '2'], ['2', 'S', '4'], ['2', '7', '0'], ['7', '2', '4'],
      ['7', '8', '5'], ['8', '7', '4'], ['8', 'T', '13'], ['T', '8', '4'],
    ])
    await page.getByRole('button', { name: 'Check move' }).tap()

    await expectMoves(page, 1)
    await expect(page.getByTestId(residual('S->2'))).toHaveText('2')
    await expect(page.getByTestId(residual('2->S'))).toHaveText('4')
    // 2->7 is used up: only its backward edge is left, in the middle where the forward edge was.
    await expect(page.getByTestId(residual('2->7'))).toHaveCount(0)
    const after = await places(page)
    expect(after[residual('7->2')]).toEqual(before[residual('2->7')])
    const moved = ['S->2', '2->7', '7->8', '8->T'].map(residual)
    for (const [id, place] of Object.entries(before)) if (!moved.includes(id)) expect(after[id], id).toEqual(place)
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
  await showEmptyEdges(page)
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
  await page.getByRole('button', { name: 'Edges', exact: true }).click()
  const legend = page.locator('label', { hasText: 'Show edges with capacity 0' }).filter({ visible: true }).locator('svg')
  await expect(legend.locator('path')).toHaveAttribute('fill', 'none')
})

test('the longest numbers, which only a wrong Challenge move leaves, stay inside their labels', async ({ page }) => {
  await page.setViewportSize(phone)
  await openBoard(page)
  await chooseMode(page, 'Challenge')
  await enterMove(page, ['S', 'A', 'C', 'T'], '4', [['S', 'A', '9999'], ['A', 'S', '9999'], ['A', 'C', '9999'], ['C', 'A', '9999'], ['C', 'T', '999'], ['T', 'C', '999']])
  await save(page, 'Save move')
  // One on the path, one that can come next, and the others as usual.
  await page.getByTestId('node-S').click()
  await page.getByTestId('node-A').click()

  await expect(numbersOf(page).filter({ hasText: /^999/ })).toHaveCount(6)
  expect(await numbersOf(page).locator('span').evaluateAll(labels =>
    labels.filter(label => label.scrollWidth > label.clientWidth).map(label => label.textContent))).toEqual([])
})
