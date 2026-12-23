import { expect, test } from '@playwright/test'
import type { Page } from '@playwright/test'
import { edgeId, original, residual } from './board'

async function recordMove(page: Page, nodes: string[], amount: string, edits: string[][]) {
  for (const node of nodes) await page.getByTestId(`node-${node}`).click()
  await page.getByRole('button', { name: 'Enter bottleneck' }).click()
  await page.getByLabel('Bottleneck value').fill(amount)
  await page.getByRole('button', { name: 'Edit residual capacities' }).click()
  for (const [a, b, value] of edits) await page.getByLabel(`New residual ${a} to ${b}`, { exact: true }).fill(value)
  await page.getByRole('button', { name: 'Check & record move' }).click()
}

async function dash(page: Page, edge: string) {
  return page.locator(`[data-id="${edgeId(edge)}"] .react-flow__edge-path`).evaluate(element =>
    getComputedStyle(element).strokeDasharray.match(/[\d.]+/g)?.map(Number) ?? [],
  )
}

test('candidate edges are dotted, selected directions remain distinct, and path icons stay centered', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await page.goto('/playground')
  await expect(page.getByText('Forward edge', { exact: true })).toBeVisible()
  await expect(page.getByText('Backward edge', { exact: true })).toBeVisible()
  const legend = await page.locator('.graph-legend svg').evaluateAll(elements => elements.map(element => ({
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
    await page.setViewportSize({ width, height: 900 })
    const offsets = await page.locator('.path-chips > span').evaluateAll(rows => rows.flatMap(row => {
      const arrow = row.querySelector('svg')?.getBoundingClientRect()
      const button = row.querySelector('button')!.getBoundingClientRect()
      return arrow ? [Math.abs(arrow.y + arrow.height / 2 - button.y - button.height / 2)] : []
    }))
    expect(offsets).toHaveLength(2)
    expect(Math.max(...offsets)).toBeLessThan(1)
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  }
  await page.getByRole('button', { name: 'Clear draft path' }).click()
  await recordMove(page, ['S', 'A', 'B', 'D', 'T'], '3', [
    ['S','A','5'], ['A','S','3'], ['A','B','0'], ['B','A','3'], ['B','D','3'], ['D','B','3'], ['D','T','4'], ['T','D','3'],
  ])
  await page.getByTestId('node-S').click()
  await page.getByTestId('node-B').click()
  expect(await dash(page, 'B->A')).toEqual([1, 7])
  await page.getByTestId(residual('B->A')).click()
  expect(await dash(page, 'B->A')).toEqual([6, 5])
})

test('final steps use manual selections and restore the exact residual view on returning to solving', async ({ page }) => {
  const errors: string[] = []
  page.on('pageerror', error => errors.push(error.message))
  await page.goto('/playground')
  await recordMove(page, ['S', 'A', 'C', 'T'], '4', [
    ['S','A','4'], ['A','S','4'], ['A','C','1'], ['C','A','4'], ['C','T','0'], ['T','C','4'],
  ])
  await expect(page.getByTestId(residual('C->T'))).toHaveCount(0)
  const editor = (await page.getByRole('complementary', { name: 'Move editor' }).boundingBox())!
  const launch = page.getByRole('button', { name: 'Submit solution', exact: true })
  expect((await launch.boundingBox())!.y).toBeGreaterThanOrEqual(editor.y + editor.height)
  await launch.click()
  await expect(page.getByRole('complementary', { name: 'Move editor' })).toHaveCount(0)
  await page.getByLabel('Your maximum-flow value').fill('-1')
  await page.getByRole('button', { name: 'Select reachable nodes', exact: true }).click()
  await expect(page.getByRole('alert')).toContainText('The flow must be between 0 and 9,999.')
  await page.getByLabel('Your maximum-flow value').fill('4')
  await page.getByRole('button', { name: 'Select reachable nodes', exact: true }).click()
  await expect(page.getByRole('checkbox', { name: 'Reachable node S', exact: true })).toBeChecked()
  await expect(page.getByRole('checkbox', { name: 'Reachable node S', exact: true })).toBeDisabled()
  await expect(page.getByRole('checkbox', { name: 'Reachable node T', exact: true })).toBeEnabled()
  await page.getByTestId('node-T').click()
  await expect(page.getByRole('checkbox', { name: 'Reachable node T', exact: true })).toBeChecked()
  await page.getByRole('checkbox', { name: 'Reachable node A', exact: true }).check()
  await expect(page.getByTestId('node-A')).toHaveAttribute('aria-pressed', 'true')
  await expect(page.getByRole('alert')).toHaveCount(0)
  await page.getByRole('button', { name: 'Select minimum-cut edges', exact: true }).click()
  await expect(page.getByRole('heading', { name: 'Original network', exact: true })).toBeVisible()
  await expect(page.getByTestId(original('C->T'))).toHaveText('4')
  await expect(page.locator('.edge-label')).toHaveCount(8)
  await expect(page.getByRole('checkbox', { name: 'Cut edge C to T', exact: true })).not.toBeChecked()
  await page.getByTestId(original('C->T')).focus()
  await page.keyboard.press('Space')
  await expect(page.getByRole('checkbox', { name: 'Cut edge C to T', exact: true })).toBeChecked()
  await expect(page.getByRole('alert')).toHaveCount(0)
  await page.getByRole('button', { name: 'Submit final answer' }).click()
  await expect(page.getByRole('alert')).toContainText('The flow is not maximum.')
  await page.getByRole('button', { name: 'Back to reachable nodes' }).click()
  await expect(page.getByRole('checkbox', { name: 'Reachable node T', exact: true })).toBeChecked()
  await page.getByRole('button', { name: 'Back to solving' }).click()
  await expect(page.getByRole('heading', { name: 'Residual network', exact: true })).toBeVisible()
  await expect(page.getByTestId(residual('C->T'))).toHaveCount(0)
  await expect(page.getByTestId(residual('T->C'))).toHaveText('4')
  await expect(page.getByLabel('Recorded move count')).toHaveText('1')
  await page.getByRole('button', { name: 'Submit solution', exact: true }).click()
  await expect(page.getByLabel('Your maximum-flow value')).toHaveValue('4')
  await page.getByRole('button', { name: 'Select reachable nodes', exact: true }).click()
  await page.getByRole('button', { name: 'Select minimum-cut edges', exact: true }).click()
  await expect(page.getByTestId(original('C->T'))).toHaveAttribute('aria-pressed', 'true')
  expect(errors).toEqual([])
})

for (const width of [320, 390, 768, 1440]) {
  test(`manual final-answer selection stays usable at ${width}px in both themes`, async ({ page, browserName }, testInfo) => {
    await page.setViewportSize({ width, height: 900 })
    await page.emulateMedia({ reducedMotion: 'reduce' })
    for (const dark of [false, true]) {
      await page.goto('/playground')
      await page.getByTestId(residual('C->T')).waitFor()
      await page.evaluate(value => document.documentElement.classList.toggle('dark', value), dark)
      await page.getByRole('button', { name: 'Submit solution', exact: true }).click()
      await page.getByLabel('Your maximum-flow value').fill('11')
      await page.getByRole('button', { name: 'Select reachable nodes', exact: true }).click()
      await page.getByTestId('node-B').click()
      await expect(page.getByRole('checkbox', { name: 'Reachable node B', exact: true })).toBeChecked()
      await page.getByRole('button', { name: 'Select minimum-cut edges', exact: true }).click()
      await page.getByTestId(original('A->C')).click()
      await expect(page.getByRole('checkbox', { name: 'Cut edge A to C', exact: true })).toBeChecked()
      expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
      if (browserName === 'chromium' && (width === 390 || width === 1440)) {
        await page.screenshot({ path: testInfo.outputPath(`cut-${dark ? 'dark' : 'light'}-${width}.png`), fullPage: true })
      }
      await page.getByRole('button', { name: 'Back to solving' }).click()
      await expect(page.getByRole('button', { name: 'Submit solution', exact: true })).toBeEnabled()
      await expect(page.getByLabel('Recorded move count')).toHaveText('0')
    }
  })
}


test('touch can select reachable nodes and original cut edges without changing augmentations', async ({ browser, browserName }) => {
  test.skip(browserName !== 'chromium', 'Touch/mobile emulation is checked in Chromium.')
  const context = await browser.newContext({ viewport: { width: 390, height: 844 }, isMobile: true, hasTouch: true, baseURL: 'http://127.0.0.1:4173' })
  try {
    const page = await context.newPage()
    await page.goto('/playground')
    await page.getByRole('button', { name: 'Submit solution', exact: true }).tap()
    await page.getByLabel('Your maximum-flow value').fill('11')
    await page.getByRole('button', { name: 'Select reachable nodes', exact: true }).tap()
    await page.getByTestId('node-T').tap()
    await expect(page.getByRole('checkbox', { name: 'Reachable node T', exact: true })).toBeChecked()
    await page.getByRole('button', { name: 'Select minimum-cut edges', exact: true }).tap()
    await page.getByTestId(original('A->C')).tap()
    await expect(page.getByRole('checkbox', { name: 'Cut edge A to C', exact: true })).toBeChecked()
    await page.getByTestId(original('A->C')).tap()
    await expect(page.getByRole('checkbox', { name: 'Cut edge A to C', exact: true })).not.toBeChecked()
    await page.getByRole('button', { name: 'Back to solving' }).tap()
    await expect(page.getByLabel('Recorded move count')).toHaveText('0')
    await expect(page.getByTestId(residual('A->C'))).toHaveText('5')
  } finally { await context.close() }
})
