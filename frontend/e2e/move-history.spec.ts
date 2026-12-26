import { expect, test } from '@playwright/test'
import type { Locator, Page } from '@playwright/test'
import { forgetPractice, numbersOf, openBoard, residual } from './board'
import { enterFinalAnswer, finalAnswer, flowField, result, sendFinalAnswer } from './final-answer'
import { answer, bottleneck, capacity, chooseMode, enterMove, expectMoves, lookAt, lookingBack, next, openMoves, path, redoMove, rows, save, saveMoves, solution, submitSolution, undoMove } from './play'
import { contrastFailures, theme } from './theme-helpers'

const phone = { width: 390, height: 664 }
const computer = { width: 1440, height: 900 }
const fits = (page: Page) => page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)
const button = (page: Page, name: string) => page.getByRole('button', { name, exact: true })
const said = (page: Page) => page.getByRole('status').filter({ visible: true })
const box = async (part: Locator) => (await part.boundingBox())!

/** Every number on the board, and which edges are on the path. */
const network = (page: Page) => numbersOf(page).evaluateAll(numbers => numbers.map(number =>
  [number.getAttribute('data-testid'), number.textContent, number.getAttribute('aria-pressed')].join(' ')).sort())
const pathOn = async (page: Page) => (await network(page)).filter(number => number.endsWith('true')).map(number => number.split(' ')[0])

for (const size of [phone, computer]) {
  test(`looking back shows a move's numbers and its path, and changes nothing at ${size.width}px`, async ({ page }) => {
    await page.setViewportSize(size)
    await openBoard(page)
    await saveMoves(page, 3)
    // The sentence about the saved move is gone once the next path starts; the look back is compared with that.
    await page.getByTestId('node-S').click()
    await button(page, 'Clear').click()
    const now = await network(page)
    const places = async () => [await box(page.getByTestId('node-S')), await box(page.getByTestId('node-T')), size === computer ? await box(rows(page).first()) : null]
    const before = await places()

    await lookAt(page, 1)
    await expect(lookingBack(page)).toContainText('This is your network after move 1.')
    await expect(page.getByTestId(residual('S->A'))).toHaveText('4')
    await expect(page.getByTestId(residual('S->B'))).toHaveText('5')
    // Its path shows whole, also the edge that is 0 since that move.
    expect(await pathOn(page)).toEqual(['S->A', 'A->C', 'C->T'].map(residual).sort())
    await expect(page.getByTestId(residual('C->T'))).toHaveText('0')
    await expect(page.getByTestId('node-S')).toBeDisabled()
    expect(await places()).toEqual(before)
    await expectMoves(page, 3)

    await lookAt(page, 0)
    await expect(lookingBack(page)).toContainText('This is the network before your first move.')
    await expect(page.getByTestId(residual('S->A'))).toHaveText('8')
    expect(await pathOn(page)).toEqual([])
    expect(await places()).toEqual(before)

    await button(page, 'Back to current').click()
    await expect(lookingBack(page)).toHaveCount(0)
    await expect(page.getByTestId('node-S')).toBeEnabled()
    expect(await network(page)).toEqual(now)
    expect(await places()).toEqual(before)
    await expect(page.getByTestId('node-S')).toBeFocused()
  })

  test(`"Continue from here" keeps the later moves until a new one is saved at ${size.width}px (FR-073)`, async ({ page }) => {
    await page.setViewportSize(size)
    await openBoard(page)
    await saveMoves(page, 3)
    const third = await network(page)
    await lookAt(page, 1)
    await button(page, 'Continue from here').click()
    await expect(said(page)).toHaveText("You're now at move 1.")
    await expectMoves(page, 1)
    await expect(page.getByTestId(residual('S->B'))).toHaveText('5')
    expect(await pathOn(page)).toEqual([])
    await openMoves(page)
    await expect(rows(page)).toHaveText([/^Start/, /^Move 1.*Current$/, /^Move 2.*Undone$/, /^Move 3.*Undone$/])
    await expect(page.getByText('A new move removes the undone ones.').filter({ visible: true })).toBeVisible()
    await page.keyboard.press('Escape')

    await redoMove(page)
    await expect(said(page)).toHaveText('Move redone.')
    await expectMoves(page, 2)
    // An undone move can still be opened, and continued from.
    await lookAt(page, 3)
    await button(page, 'Continue from here').click()
    await expect(said(page)).toHaveText("You're now at move 3.")
    expect(await network(page)).toEqual(third)

    await lookAt(page, 0)
    await button(page, 'Continue from here').click()
    await expect(said(page)).toHaveText("You're now at the start.")
    await expectMoves(page, 0)
    await enterMove(page, solution[1].nodes, solution[1].amount, solution[1].edits)
    await save(page)
    await expectMoves(page, 1)
    await openMoves(page)
    await expect(rows(page)).toHaveText([/^Start/, /^Move 1S → B → D → T.*Current$/])
  })

  test(`an unsaved move and a started final answer are still there after looking back at ${size.width}px`, async ({ page }) => {
    await page.setViewportSize(size)
    await openBoard(page)
    await saveMoves(page, 1)
    await enterMove(page, solution[1].nodes, '5', [['S', 'B', '0']])
    // The current move only leads back.
    await lookAt(page, 1)
    await expect(lookingBack(page).getByRole('button')).toHaveText(['Back'])
    await button(page, 'Back').click()
    await expect(capacity(page, 'S', 'B')).toHaveValue('0')
    await expect.poll(() => page.evaluate(() => document.activeElement?.contains(document.querySelector('[aria-label="Move editor"]')))).toBe(true)
    await expect(page.getByTestId('node-S')).not.toBeFocused()

    await lookAt(page, 0)
    await button(page, 'Continue from here').click()
    const question = page.getByRole('alertdialog', { name: 'Clear the numbers you typed?' })
    await expect(question).toContainText("This move isn't saved yet.")
    await answer(page, 'Keep them')
    await expect(question).toHaveCount(0)
    await button(page, 'Back to current').click()
    await expect(capacity(page, 'S', 'B')).toHaveValue('0')
    await lookAt(page, 0)
    await button(page, 'Continue from here').click()
    await answer(page, 'Clear them')
    await expect(said(page)).toHaveText("You're now at the start.")
    await expect(path(page)).toHaveCount(0)

    await submitSolution(page).click()
    await flowField(page).fill('11')
    await button(page, 'Next').click()
    await page.getByTestId('node-A').click()
    await lookAt(page, 1)
    await expect(page.getByTestId(residual('C->T'))).toHaveText('0')
    await expect(page.getByTestId('node-A')).toHaveAttribute('aria-pressed', 'true')
    await expect(page.getByTestId('node-B')).toHaveAttribute('aria-pressed', 'false')
    await button(page, 'Back to current').click()
    await expect(finalAnswer(page)).toContainText('Tap every node S can still reach.')
    await expect(page.getByTestId('node-A')).toHaveAttribute('aria-pressed', 'true')
    await expect(page.getByTestId('node-C')).toHaveAttribute('aria-pressed', 'false')
    await button(page, 'Back').click()
    await expect(flowField(page)).toHaveValue('11')
  })
}

test('Challenge looks back at the exact numbers typed, right or wrong, without a word about them (FR-072, FR-075)', async ({ page }) => {
  const seen: string[][] = []
  const [first, second] = solution
  for (const edits of [first.edits, [['S', 'A', '99'], ['C', 'T', '7']] as typeof first.edits]) {
    await page.setViewportSize(computer)
    await openBoard(page)
    await chooseMode(page, 'Challenge')
    await enterMove(page, first.nodes, first.amount, edits)
    await save(page, 'Save move')
    await enterMove(page, second.nodes, second.amount, second.edits)
    await save(page, 'Save move')
    await expectMoves(page, 2)
    await lookAt(page, 1)
    await expect(page.getByTestId(residual('S->A'))).toHaveText(edits[0][2])
    const parts = [lookingBack(page), page.getByRole('list', { name: 'Move history' }), page.getByRole('banner')]
    seen.push(await Promise.all(parts.map(async part => (await part.innerHTML()).replaceAll(/_r_\w+_/g, 'id'))))
    await forgetPractice(page)
  }
  expect(seen[1]).toEqual(seen[0])
})

test('after the end the moves can still be opened, but not changed', async ({ page }) => {
  await openBoard(page)
  await saveMoves(page, 4)
  await enterFinalAnswer(page, '11', ['A', 'B'], ['A->C', 'B->D'])
  await sendFinalAnswer(page)
  await expect(result(page)).toBeVisible()
  await expect(button(page, 'Undo')).toBeDisabled()
  await expect(button(page, 'Redo')).toBeDisabled()
  await lookAt(page, 2)
  await expect(page.getByTestId(residual('S->B'))).toHaveText('0')
  await expect(lookingBack(page).getByRole('button')).toHaveText(['Back'])
  await button(page, 'Back').click()
  await expect(result(page)).toBeVisible()
})

test('a whole look back with the keyboard alone, and the focus is never lost', async ({ page }) => {
  await page.setViewportSize(phone)
  await openBoard(page)
  await saveMoves(page, 2)
  const open = async () => {
    await page.getByRole('button', { name: /^Moves/ }).focus()
    await page.keyboard.press('Enter')
    // The list opens at the current move.
    await expect(rows(page).nth(2)).toBeFocused()
    await page.keyboard.press('Shift+Tab')
    await expect(rows(page).nth(1)).toBeFocused()
    await page.keyboard.press('Enter')
    await expect(lookingBack(page)).toBeFocused()
  }
  await open()
  await page.keyboard.press('Tab')
  await expect(button(page, 'Back to current')).toBeFocused()
  await page.keyboard.press('Enter')
  await expect(page.getByTestId('node-S')).toBeFocused()
  await open()
  await page.keyboard.press('Tab')
  await page.keyboard.press('Tab')
  await expect(button(page, 'Continue from here')).toBeFocused()
  await page.keyboard.press('Enter')
  await expectMoves(page, 1)
  await expect(page.getByTestId('node-S')).toBeFocused()
})

test('looking back by touch, with the network still free to drag and zoom', async ({ browser, browserName }) => {
  test.skip(browserName !== 'chromium', 'Touch emulation is checked in Chromium.')
  const context = await browser.newContext({ viewport: phone, hasTouch: true, isMobile: true })
  const page = await context.newPage()
  await openBoard(page)
  await saveMoves(page, 2)
  await page.getByRole('button', { name: /^Moves/ }).tap()
  await rows(page).nth(1).tap()
  await expect(page.getByRole('dialog')).toHaveCount(0)
  await expect(lookingBack(page)).toBeInViewport({ ratio: 1 })
  const before = await box(page.getByTestId('node-S'))
  await page.getByTestId('node-S').tap({ force: true })
  await expect(lookingBack(page)).toBeVisible()
  const view = page.locator('.react-flow__viewport')
  const still = await view.getAttribute('style')
  await page.mouse.move(40, 300)
  await page.mouse.down()
  await page.mouse.move(80, 340, { steps: 4 })
  await page.mouse.up()
  await expect(view).not.toHaveAttribute('style', still!)
  await button(page, 'Fit the whole network').tap()
  await expect.poll(async () => Math.round((await box(page.getByTestId('node-S'))).x)).toBe(Math.round(before.x))
  await button(page, 'Continue from here').tap()
  await expectMoves(page, 1)
  await context.close()
})

test('a long history fits every screen, with Undo and Redo in place, and is readable in both themes', async ({ page, browserName }, testInfo) => {
  test.slow()
  await page.setViewportSize({ width: 320, height: 658 })
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await openBoard(page)
  await chooseMode(page, 'Challenge')
  const longest = ['S', 'A', 'C', 'D', 'T']
  for (let move = 1; move <= 15; move++) {
    // Challenge takes any number, so nothing has to be changed here.
    await enterMove(page, move % 3 === 0 ? longest : ['S', 'B', 'D', 'T'], move === 1 ? '9999' : '1')
    await save(page, 'Save move')
  }
  await expectMoves(page, 15)
  for (let undone = 0; undone < 2; undone++) await undoMove(page)

  for (const size of [{ width: 320, height: 658 }, phone, { width: 768, height: 1024 }, computer]) {
    await page.setViewportSize(size)
    for (const dark of [false, true]) {
      await theme(page, dark)
      const picture = async (name: string) => {
        if (browserName === 'chromium') await page.screenshot({ path: testInfo.outputPath(`history-${size.width}-${dark ? 'dark' : 'light'}-${name}.png`) })
      }
      const readable = async (part: Locator) => expect(await contrastFailures(part.locator('p, h2, button, span').filter({ hasText: /\S/, visible: true }))).toEqual([])
      const list = size.width < 768 ? page.getByRole('dialog') : page.getByRole('region', { name: 'Your moves' })

      await openMoves(page)
      await expect(rows(page)).toHaveCount(16)
      await expect(rows(page).nth(13)).toBeVisible()
      for (const name of ['Undo', 'Redo']) {
        await expect(button(page, name)).toBeInViewport({ ratio: 1 })
        expect((await box(button(page, name))).height).toBeGreaterThanOrEqual(44)
      }
      const heights = await rows(page).evaluateAll(all => all.map(row => row.getBoundingClientRect().height))
      expect(Math.min(...heights)).toBeGreaterThanOrEqual(44)
      await readable(list)
      await picture('list')
      if (size.width < 768) {
        await expect(rows(page).nth(13)).toBeInViewport({ ratio: 1 })
        await rows(page).first().scrollIntoViewIfNeeded()
        await expect(button(page, 'Undo')).toBeInViewport({ ratio: 1 })
      }
      await rows(page).nth(3).click()
      await expect(page.getByRole('dialog')).toHaveCount(0)
      await expect(lookingBack(page)).toBeVisible()
      await readable(lookingBack(page))
      if (size.width >= 768) await readable(list)
      for (const each of await lookingBack(page).getByRole('button').all()) {
        await expect(each).toBeInViewport({ ratio: 1 })
        expect(await each.evaluate(element => element.scrollWidth <= element.clientWidth && element.clientHeight <= 44)).toBe(true)
      }
      expect(await fits(page)).toBe(true)
      await picture('look')
      await button(page, 'Back to current').click()
      await expect(lookingBack(page)).toHaveCount(0)
    }
  }
  await page.setViewportSize(phone)
  await page.getByTestId('node-S').click()
  await expect(next(page)).toBeVisible()
  await expect(bottleneck(page)).toHaveCount(0)
})
