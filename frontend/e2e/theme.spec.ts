import { expect, test } from '@playwright/test'
import type { Page } from '@playwright/test'
import { board, edgeId, numbersOf, openBoard, original, residual } from './board'
import { flowField, result, sendFinalAnswer } from './final-answer'
import { answer, back, bottleneck, capacity, chooseMode, enterMove, expectMoves, next, path, pick, rows, save, saveMoves, showEmptyEdges, startAgain, submitSolution } from './play'
import { contrastFailures, theme, tokenColor } from './theme-helpers'

/** Each arrowhead has its line's color, and is filled with it unless the capacity is 0. */
async function expectArrowColors(page: Page) {
  const canvas = await board(page).evaluate(element => getComputedStyle(element).backgroundColor)
  const arrows = await page.locator('.react-flow__edge').evaluateAll(edges => edges.map(edge => {
    const number = document.querySelector(`[data-testid="residual-${edge.getAttribute('data-id')}"]`)!.textContent
    const [line, head] = [edge.querySelector('.react-flow__edge-path')!, edge.querySelector('polygon')!].map(part => getComputedStyle(part))
    return { empty: number === '0', line: line.stroke, outline: head.stroke, fill: head.fill }
  }))
  expect(arrows.length).toBeGreaterThan(0)
  for (const { empty, line, outline, fill } of arrows) expect({ outline, fill }).toEqual({ outline: line, fill: empty ? canvas : line })
  expect(await contrastFailures(page.locator('.react-flow__edge-path'), 'stroke', 3)).toEqual([])
}

/** Every piece of text on the page, in the bar, the network and the editor, with whatever is open over it. */
const texts = (page: Page) => page.locator('[data-board-page], [data-slot$=content]').locator('a, button, p, label, li, h1, h2, h3, legend, strong, span:not(:has(*))')

for (const width of [320, 390, 768, 1440]) {
  for (const dark of [false, true]) {
    test(`${dark ? 'dark' : 'light'} palette is readable at ${width}px in every step, including graph arrowheads`, async ({ page, browserName }, testInfo) => {
      await page.setViewportSize({ width, height: width < 768 ? 664 : 900 })
      await page.emulateMedia({ colorScheme: 'dark', reducedMotion: 'reduce' })
      await openBoard(page)
      // OS dark preference must not opt the user in before the theme feature exists.
      await expect(page.locator('html')).toHaveCSS('color-scheme', 'light')
      await theme(page, dark)
      await expect(board(page)).toHaveCSS('background-color', await tokenColor(page, '--card'))
      await page.getByTestId('node-S').click()
      await expect(page.getByTestId(residual('S->A'))).toHaveAttribute('data-available', 'true')
      await expectArrowColors(page)
      await expect(page.locator('.react-flow__edge-path').first()).toHaveCSS('opacity', '1')
      expect(await contrastFailures(texts(page))).toEqual([])
      expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
      await showEmptyEdges(page)
      await expect(page.getByTestId(residual('A->S'))).toHaveText('0')
      await expectArrowColors(page)
      expect(await contrastFailures(numbersOf(page).locator('span'))).toEqual([])

      const picture = async (step: string) => {
        expect(await contrastFailures(texts(page)), step).toEqual([])
        if (browserName === 'chromium' && (width === 390 || width === 1440)) await page.screenshot({ path: testInfo.outputPath(`${dark ? 'dark' : 'light'}-${width}-${step}.png`) })
      }
      await pick(page, ['A', 'C', 'T'])
      await picture('path')
      await next(page).click()
      await picture('bottleneck')
      await bottleneck(page).fill('5')
      await next(page).click()
      await picture('residuals')
      await save(page)
      await expect(page.getByRole('alert')).toBeVisible()
      await picture('mistake')
      if (width >= 768) return
      for (const open of [/^Menu/, /^Moves/, /^Edges/]) {
        await page.getByRole('button', { name: open }).click()
        await picture(open.source.slice(1).toLowerCase())
        await page.keyboard.press('Escape')
        await expect(page.locator('[data-slot$=content]')).toHaveCount(0)
      }
    })
  }
}

for (const width of [320, 768, 1440]) {
  test(`the timer and the window for a new network are readable at ${width}px in both themes`, async ({ page }) => {
    await page.setViewportSize({ width, height: width < 768 ? 568 : 900 })
    await page.emulateMedia({ reducedMotion: 'reduce' })
    await page.route('**/api/problem-previews', route => route.fulfill({ status: 500 }))
    await openBoard(page)
    await page.getByRole('button', { name: 'Start timer' }).click()
    await page.getByTestId('node-S').click()
    if (width < 768) await page.getByRole('button', { name: 'Menu', exact: true }).click()
    await page.getByRole('button', { name: 'New network', exact: true }).click()
    const dialog = page.getByRole('dialog', { name: 'New network' })
    await dialog.getByRole('button', { name: /^Medium/ }).click()
    await expect(dialog.getByRole('alert')).toBeVisible()
    const words = page.getByRole('timer').or(page.getByRole('banner').locator('button span, svg')).or(dialog.locator('button, p, h2, span, svg'))
    for (const dark of [false, true]) {
      await theme(page, dark)
      await expect.poll(() => contrastFailures(words), dark ? 'dark' : 'light').toEqual([])
      expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
      await expect(dialog).toBeInViewport({ ratio: 0.99 })
    }
  })
}

for (const width of [320, 390, 768, 1440]) {
  test(`the final answer and its result are readable at ${width}px in both themes`, async ({ page, browserName }, testInfo) => {
    await page.setViewportSize({ width, height: width < 768 ? 664 : 900 })
    await page.emulateMedia({ reducedMotion: 'reduce' })
    await openBoard(page)
    const picture = async (step: string) => {
      for (const dark of [false, true]) {
        await theme(page, dark)
        const name = `${dark ? 'dark' : 'light'}-${width}-${step}`
        // The buttons fade from one theme to the other.
        await expect.poll(() => contrastFailures(texts(page)), name).toEqual([])
        expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), name).toBe(true)
        if (browserName === 'chromium' && (width === 390 || width === 1440)) await page.screenshot({ path: testInfo.outputPath(`${name}.png`) })
      }
    }
    await saveMoves(page, 4)
    await submitSolution(page).click()
    await flowField(page).fill('99999')
    await next(page).click()
    await picture('flow')
    await flowField(page).fill('10')
    await next(page).click()
    await pick(page, ['A', 'B'])
    await picture('nodes')
    await next(page).click()
    for (const edge of ['A->C', 'B->D']) await page.getByTestId(original(edge)).click()
    await picture('cut')
    await page.getByRole('button', { name: 'Submit final answer' }).click()
    await picture('summary')
    await answer(page, 'Submit')
    await expect(page.getByRole('alertdialog')).toHaveCount(0)
    await picture('wrong')
    await page.getByRole('button', { name: 'Edit answer' }).click()
    await flowField(page).fill('11')
    await next(page).click()
    await next(page).click()
    await sendFinalAnswer(page)
    await expect(result(page)).toBeVisible()
    await picture('result')
    if (width >= 768) return
    await page.getByRole('button', { name: /^Edges/ }).click()
    await picture('legend')
  })
}

test('primary states, red validation, focus and modal surfaces retain contrast in both themes', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' })
  for (const dark of [false, true]) {
    await openBoard(page)
    await theme(page, dark)
    await pick(page, ['S', 'A', 'C', 'T'])
    const button = next(page)
    await expect(button).toHaveCSS('background-color', await tokenColor(page, '--primary'))
    expect(await contrastFailures(button)).toEqual([])
    await button.hover()
    await expect(button).toHaveCSS('background-color', await tokenColor(page, '--primary-hover'))
    expect(await contrastFailures(button)).toEqual([])
    await page.mouse.down()
    await expect(button).toHaveCSS('background-color', await tokenColor(page, '--primary-pressed'))
    expect(await contrastFailures(button)).toEqual([])
    await page.mouse.up()
    // The border of a field shows both the focus and a number to fix, against the surface around it.
    await expect(bottleneck(page)).toBeFocused()
    await expect(bottleneck(page)).toHaveCSS('border-top-color', await tokenColor(page, '--ring'))
    expect(await contrastFailures(bottleneck(page), 'border-top-color', 3)).toEqual([])
    await button.click()
    const alert = page.getByRole('alert')
    await expect(alert).toHaveCSS('color', await tokenColor(page, '--destructive'))
    expect(await contrastFailures(alert)).toEqual([])
    await expect(bottleneck(page)).toBeFocused()
    await expect(bottleneck(page)).toHaveCSS('border-top-color', await tokenColor(page, '--destructive-border'))
    await expect(bottleneck(page)).toHaveCSS('border-top-width', '2px')
    expect(await contrastFailures(bottleneck(page), 'border-top-color', 3)).toEqual([])
    await startAgain(page)
    const question = page.getByRole('alertdialog')
    await expect(question).toHaveCSS('background-color', await tokenColor(page, '--surface-elevated'))
    expect(await contrastFailures(question.locator('h2, p, button'))).toEqual([])
    await answer(page, 'Cancel')
  }
})

test('live theme changes preserve incorrect Challenge entries, history and final answers while keeping selected backward edges amber', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await openBoard(page)
  await chooseMode(page, 'Challenge')
  await enterMove(page, ['S', 'A', 'B', 'D', 'T'], '99', [
    ['S','A','5'], ['A','S','3'], ['A','B','0'], ['B','A','3'],
    ['B','D','3'], ['D','B','3'], ['D','T','4'], ['T','D','3'],
  ])
  await save(page, 'Save move')
  await expectMoves(page, 1)
  await submitSolution(page).click()
  await flowField(page).fill('11')
  await next(page).click()
  await page.getByTestId('node-A').click()
  await back(page).click()
  await page.getByRole('button', { name: 'Back to moves' }).click()
  await enterMove(page, ['S', 'B', 'A', 'C', 'T'], '17', [['B', 'A', '77']])
  for (const dark of [true, false]) {
    await theme(page, dark)
    await expect(capacity(page, 'B', 'A')).toHaveValue('77')
    await expectMoves(page, 1)
    await expect(rows(page).last()).toContainText('99')
    await back(page).click()
    await expect(bottleneck(page)).toHaveValue('17')
    await expect(path(page).getByRole('button')).toHaveText(['S', 'B', 'A', 'C', 'T'])
    await next(page).click()
    await expect(capacity(page, 'B', 'A')).toHaveValue('77')
    await expect(page.getByRole('alert')).toHaveCount(0)
    const label = page.getByTestId(residual('B->A')).locator('span')
    await expect(label).toHaveCSS('color', await tokenColor(page, '--edge-backward'))
    await expect(label).toHaveCSS('border-top-style', 'solid')
    await expect(page.locator(`[data-id="${edgeId('B->A')}"] .react-flow__edge-path`)).toHaveCSS('stroke', await tokenColor(page, '--edge-backward'))
    await expectArrowColors(page)
  }
  await save(page, 'Save move')
  await submitSolution(page).click()
  await expect(flowField(page)).toHaveValue('11')
  await next(page).click()
  await expect(page.getByTestId('node-A')).toHaveAttribute('aria-pressed', 'true')
})


test('hover feedback is subtle and visible without added boxes or movement', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' })
  for (const dark of [false, true]) {
    await openBoard(page)
    await theme(page, dark)
    const button = submitSolution(page)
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
    await page.getByRole('button', { name: 'Back to moves' }).click()
    await page.getByTestId('node-S').click()
    const disabled = next(page)
    const disabledBackground = await disabled.evaluate(element => getComputedStyle(element).backgroundColor)
    await disabled.hover({ force: true })
    await expect(disabled).toBeDisabled()
    await expect(disabled).toHaveCSS('background-color', disabledBackground)
  }
})
