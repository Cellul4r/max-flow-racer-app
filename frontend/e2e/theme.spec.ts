import { expect, test } from '@playwright/test'
import type { Locator, Page } from '@playwright/test'

async function theme(page: Page, dark: boolean) {
  await page.evaluate(value => document.documentElement.classList.toggle('dark', value), dark)
  await expect(page.locator('html')).toHaveCSS('color-scheme', dark ? 'dark' : 'light')
}

async function tokenColor(page: Page, name: string) {
  return page.evaluate(token => {
    const hex = getComputedStyle(document.documentElement).getPropertyValue(token).trim()
    return `rgb(${[1, 3, 5].map(index => parseInt(hex.slice(index, index + 2), 16)).join(', ')})`
  }, name)
}

// Audit rendered colors, not duplicated hex constants. Backgrounds can come from
// ancestor surfaces; functional text, strokes and focus indicators have different targets.
async function contrastFailures(locator: Locator, property = 'color', minimum = 4.5) {
  return locator.evaluateAll((elements, options) => {
    function channels(color: string) {
      return (color.match(/[\d.]+/g) ?? []).map(Number)
    }
    function luminance(color: string) {
      const linear = channels(color).slice(0, 3).map(value => {
        const channel = value / 255
        return channel <= .04045 ? channel / 12.92 : ((channel + .055) / 1.055) ** 2.4
      })
      return linear[0] * .2126 + linear[1] * .7152 + linear[2] * .0722
    }
    return elements.flatMap(element => {
      let surface: Element | null = element
      let background = 'rgba(0, 0, 0, 0)'
      while (surface) {
        background = getComputedStyle(surface).backgroundColor
        const values = channels(background)
        if (values.length === 3 || values[3] === 1) break
        surface = surface.parentElement
      }
      const foreground = getComputedStyle(element).getPropertyValue(options.property)
      const [low, high] = [luminance(foreground), luminance(background)].sort((a, b) => a - b)
      const ratio = (high + .05) / (low + .05)
      return ratio >= options.minimum ? [] : [{
        element: element.getAttribute('data-testid') ?? element.className.toString(),
        foreground, background, ratio,
      }]
    })
  }, { property, minimum })
}

async function expectArrowColors(page: Page) {
  const arrows = await page.locator('.react-flow__edge-path').evaluateAll(paths => paths.map(path => {
    const markerId = path.getAttribute('marker-end')!.match(/#(.*)['"]\)$/)![1]
    const symbol = document.getElementById(markerId)?.querySelector('polyline')
    return { stroke: getComputedStyle(path).stroke, fill: symbol ? getComputedStyle(symbol).fill : null }
  }))
  expect(arrows.length).toBeGreaterThan(0)
  for (const arrow of arrows) expect(arrow.fill).toBe(arrow.stroke)
  expect(await contrastFailures(page.locator('.react-flow__edge-path'), 'stroke', 3)).toEqual([])
}

for (const width of [320, 390, 768, 1440]) {
  for (const dark of [false, true]) {
    test(`${dark ? 'dark' : 'light'} palette is readable at ${width}px, including graph arrowheads`, async ({ page, browserName }, testInfo) => {
      await page.setViewportSize({ width, height: 900 })
      await page.emulateMedia({ colorScheme: 'dark', reducedMotion: 'reduce' })
      await page.goto('/')
      await page.getByTestId('arc-ct:f').waitFor()
      // OS dark preference must not opt the user in before the theme feature exists.
      await expect(page.locator('html')).toHaveCSS('color-scheme', 'light')
      await theme(page, dark)
      await expect(page.locator('.graph-canvas')).toHaveCSS('background-color', await tokenColor(page, '--card'))
      await page.getByTestId('node-S').click()
      await expect(page.getByTestId('arc-sa:f')).toHaveAttribute('data-available', 'true')
      await expectArrowColors(page)
      await expect(page.locator('.react-flow__edge-path').first()).toHaveCSS('opacity', '1')
      expect(await contrastFailures(page.locator('.brand, .section-label, .mode-switch button, .network-heading span, .network-node, .arc-label > span, .graph-caption, .graph-legend, .path-label, .path-chips button, .editor-heading, .step-tabs li, .editor-content p, .selection-summary, .history-empty, .playground-footer'))).toEqual([])
      expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
      if (browserName === 'chromium' && (width === 390 || width === 1440)) {
        await page.screenshot({ path: testInfo.outputPath(`${dark ? 'dark' : 'light'}-${width}.png`), fullPage: true })
      }
      await page.getByRole('checkbox', { name: 'Show zero arcs' }).check()
      await expect(page.getByTestId('arc-sa:r')).toHaveText('0')
      await expectArrowColors(page)
      expect(await contrastFailures(page.locator('.arc-label > span'))).toEqual([])
    })
  }
}

test('primary states, red validation, focus and modal surfaces retain contrast in both themes', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' })
  for (const dark of [false, true]) {
    await page.goto('/')
    await page.getByTestId('arc-ct:f').waitFor()
    await theme(page, dark)
    for (const node of ['S', 'A', 'C', 'T']) await page.getByTestId(`node-${node}`).click()
    const button = page.getByRole('button', { name: 'Enter bottleneck' })
    await expect(button).toHaveCSS('background-color', await tokenColor(page, '--primary'))
    expect(await contrastFailures(button)).toEqual([])
    await button.hover()
    await expect(button).toHaveCSS('background-color', await tokenColor(page, '--primary-hover'))
    expect(await contrastFailures(button)).toEqual([])
    await page.mouse.down()
    await expect(button).toHaveCSS('background-color', await tokenColor(page, '--primary-pressed'))
    expect(await contrastFailures(button)).toEqual([])
    await page.mouse.up()
    await page.getByRole('button', { name: 'Edit residual capacities' }).click()
    const summary = page.locator('.notice.error')
    await expect(summary).toHaveCSS('color', await tokenColor(page, '--destructive'))
    expect(await contrastFailures(summary)).toEqual([])
    expect(await contrastFailures(page.locator('.field-error:not(:empty)'))).toEqual([])
    await page.getByRole('button', { name: 'Review this field' }).click()
    const input = page.getByLabel('Bottleneck value')
    await expect(input).toBeFocused()
    await expect(input).toHaveCSS('outline-style', 'solid')
    expect(await contrastFailures(input, 'outline-color', 3)).toEqual([])
    await page.getByRole('button', { name: 'Reset playground' }).click()
    const dialog = page.getByRole('dialog')
    await expect(dialog).toHaveCSS('background-color', await tokenColor(page, '--surface-elevated'))
    expect(await contrastFailures(dialog.locator('h2, p'))).toEqual([])
    await page.getByRole('button', { name: 'Keep working' }).click()
  }
})

test('live theme changes preserve incorrect Challenge entries, history and final answers while keeping selected reverse arcs amber', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await page.goto('/')
  await page.getByRole('button', { name: 'Challenge', exact: true }).click()
  for (const node of ['S', 'A', 'B', 'D', 'T']) await page.getByTestId(`node-${node}`).click()
  await page.getByRole('button', { name: 'Enter bottleneck' }).click()
  await page.getByLabel('Bottleneck value').fill('99')
  await page.getByRole('button', { name: 'Edit residual capacities' }).click()
  for (const [a, b, value] of [
    ['S','A','5'], ['A','S','3'], ['A','B','0'], ['B','A','3'],
    ['B','D','3'], ['D','B','3'], ['D','T','4'], ['T','D','3'],
  ]) await page.getByLabel(`New residual ${a} to ${b}`, { exact: true }).fill(value)
  await page.getByRole('button', { name: 'Record draft move' }).click()
  await expect(page.getByLabel('Recorded move count')).toHaveText('1')
  await page.getByRole('button', { name: 'Submit solution', exact: true }).click()
  await page.getByLabel('Your maximum-flow value').fill('11')
  await page.getByRole('button', { name: 'Select reachable nodes', exact: true }).click()
  await page.getByRole('checkbox', { name: 'Reachable node A', exact: true }).check()
  await page.getByRole('button', { name: 'Back to solving' }).click()
  for (const node of ['S', 'B', 'A', 'C', 'T']) await page.getByTestId(`node-${node}`).click()
  await page.getByRole('button', { name: 'Enter bottleneck' }).click()
  await page.getByLabel('Bottleneck value').fill('17')
  await page.getByRole('button', { name: 'Edit residual capacities' }).click()
  await page.getByLabel('New residual B to A', { exact: true }).fill('77')
  for (const dark of [true, false]) {
    await theme(page, dark)
    await expect(page.getByLabel('Selected path')).toHaveText('SBACT')
    await expect(page.getByLabel('Recorded move count')).toHaveText('1')
    await expect(page.locator('.move-history')).toContainText('99')
    await expect(page.getByLabel('New residual B to A', { exact: true })).toHaveValue('77')
    await page.getByRole('button', { name: 'Bottleneck', exact: true }).click()
    await expect(page.getByLabel('Bottleneck value')).toHaveValue('17')
    await page.getByRole('button', { name: 'Residuals', exact: true }).click()
    await expect(page.getByLabel('New residual B to A', { exact: true })).toHaveValue('77')
    await expect(page.getByRole('alert')).toHaveCount(0)
    const label = page.getByTestId('arc-ab:r').locator('span')
    await expect(label).toHaveCSS('color', await tokenColor(page, '--residual-reverse'))
    await expect(label).toHaveCSS('border-top-style', 'solid')
    await expect(page.locator('[data-id="ab:r"] .react-flow__edge-path')).toHaveCSS('stroke', await tokenColor(page, '--residual-reverse'))
    await expectArrowColors(page)
  }
  await page.getByRole('button', { name: 'Record draft move' }).click()
  await page.getByRole('button', { name: 'Submit solution', exact: true }).click()
  await expect(page.getByLabel('Your maximum-flow value')).toHaveValue('11')
  await page.getByRole('button', { name: 'Select reachable nodes', exact: true }).click()
  await expect(page.getByRole('checkbox', { name: 'Reachable node A', exact: true })).toBeChecked()

})


test('hover feedback is subtle and visible without added boxes or movement', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' })
  for (const dark of [false, true]) {
    await page.goto('/')
    await page.getByTestId('arc-ct:f').waitFor()
    await theme(page, dark)
    const button = page.getByRole('button', { name: 'Submit solution', exact: true })
    const before = await button.evaluate(element => ({ background: getComputedStyle(element).backgroundColor, box: element.getBoundingClientRect().toJSON(), shadow: getComputedStyle(element).boxShadow }))
    await button.hover()
    await expect(button).not.toHaveCSS('background-color', before.background)
    await expect(button).toHaveCSS('cursor', 'pointer')
    await expect(button).toHaveCSS('box-shadow', before.shadow)
    const after = (await button.boundingBox())!
    expect(after.width).toBe(before.box.width)
    expect(after.height).toBe(before.box.height)
    expect(await contrastFailures(button)).toEqual([])
    await button.click()
    const back = page.getByRole('button', { name: 'Back to solving' })
    const background = await back.evaluate(element => getComputedStyle(element).backgroundColor)
    await back.hover()
    await expect(back).toHaveCSS('text-decoration-line', 'underline')
    await expect(back).toHaveCSS('background-color', background)
    expect(await contrastFailures(back)).toEqual([])
    await back.click()
    await page.getByTestId('node-S').click()
    const disabled = page.getByRole('button', { name: 'Enter bottleneck' })
    const disabledBackground = await disabled.evaluate(element => getComputedStyle(element).backgroundColor)
    await disabled.hover({ force: true })
    await expect(disabled).toBeDisabled()
    await expect(disabled).toHaveCSS('background-color', disabledBackground)
  }
})
