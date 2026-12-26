import { expect } from '@playwright/test'
import type { Locator, Page } from '@playwright/test'

/** A path's new capacities, written like ['S', 'A', '5']. */
export type Capacities = [from: string, to: string, capacity: string][]
export type Save = 'Check move' | 'Save move'

export const path = (page: Page): Locator => page.getByLabel('Selected path')
export const bottleneck = (page: Page): Locator => page.getByRole('textbox', { name: 'How much can this path carry?' })
export const capacity = (page: Page, from: string, to: string): Locator => page.getByRole('textbox', { name: `New capacity ${from} to ${to},` })
export const next = (page: Page): Locator => page.getByRole('button', { name: 'Next', exact: true })
export const back = (page: Page): Locator => page.getByRole('button', { name: 'Back', exact: true })
export const submitSolution = (page: Page): Locator => page.getByRole('button', { name: 'Submit solution', exact: true })
/** The sheet on a phone, the column's first part on a computer. */
export const editor = (page: Page): Locator => page.getByRole('region', { name: 'Move editor' })

export async function pick(page: Page, nodes: string[]) {
  for (const node of nodes) await page.getByTestId(`node-${node}`).click()
}

export async function enterCapacities(page: Page, capacities: Capacities) {
  for (const [from, to, value] of capacities) await capacity(page, from, to).fill(value)
}

/** Everything of a move but the button that saves it. */
export async function enterMove(page: Page, nodes: string[], amount: string, capacities: Capacities = []) {
  await pick(page, nodes)
  await next(page).click()
  await bottleneck(page).fill(amount)
  await next(page).click()
  await enterCapacities(page, capacities)
}

export const save = (page: Page, button: Save = 'Check move') => page.getByRole('button', { name: button, exact: true }).click()

/** How many moves are saved: on the "Moves" button of a phone, beside "Your moves" on a computer. */
export const expectMoves = (page: Page, count: number) => expect(page.getByTestId('saved-moves').filter({ visible: true })).toHaveText(String(count))

/** Four correct moves for the playground's network. Together they reach the maximum flow, 11. */
export const solution: { nodes: string[]; amount: string; edits: Capacities }[] = [
  { nodes: ['S', 'A', 'C', 'T'], amount: '4', edits: [['S','A','4'],['A','S','4'],['A','C','1'],['C','A','4'],['C','T','0'],['T','C','4']] },
  { nodes: ['S', 'B', 'D', 'T'], amount: '5', edits: [['S','B','0'],['B','S','5'],['B','D','1'],['D','B','5'],['D','T','2'],['T','D','5']] },
  { nodes: ['S', 'A', 'C', 'D', 'T'], amount: '1', edits: [['S','A','3'],['A','S','5'],['A','C','0'],['C','A','5'],['C','D','2'],['D','C','1'],['D','T','1'],['T','D','6']] },
  { nodes: ['S', 'A', 'B', 'D', 'T'], amount: '1', edits: [['S','A','2'],['A','S','6'],['A','B','2'],['B','A','1'],['B','D','0'],['D','B','6'],['D','T','0'],['T','D','7']] },
]

/** Saves the first moves of `solution`. */
export async function saveMoves(page: Page, count: number, button: Save = 'Check move') {
  for (const [index, move] of solution.slice(0, count).entries()) {
    await enterMove(page, move.nodes, move.amount, move.edits)
    await save(page, button)
    await expectMoves(page, index + 1)
  }
}

const onPhone = (page: Page) => page.viewportSize()!.width < 768

/** Does something in a phone's menu; on a computer the same things are in the bar. */
async function fromMenu(page: Page, action: () => Promise<void>) {
  if (onPhone(page)) await page.getByRole('button', { name: 'Menu', exact: true }).click()
  await action()
}

export const startAgain = (page: Page) => fromMenu(page, () => page.getByRole('button', { name: 'Start again' }).click())
export const chooseMode = (page: Page, mode: 'Guided' | 'Challenge') => fromMenu(page, () => page.getByRole('button', { name: mode, exact: true }).click())

/** The answer to a question, such as 'Start again' or 'Keep them'. */
export const answer = (page: Page, name: string) => page.getByRole('alertdialog').getByRole('button', { name, exact: true }).click()

/** The rows of the history: the start, then the moves. On a phone the list has to be open. */
export const rows = (page: Page): Locator => page.getByRole('list', { name: 'Move history' }).getByRole('button')
/** What takes the editor's place while the player looks at an earlier network. */
export const lookingBack = (page: Page): Locator => page.getByRole('region', { name: 'Looking back' })

/** Opens the history on a phone; on a computer it is always there. */
export async function openMoves(page: Page) {
  if (onPhone(page)) await page.getByRole('button', { name: /^Moves/ }).click()
}

export async function undoMove(page: Page) {
  await openMoves(page)
  await page.getByRole('button', { name: 'Undo', exact: true }).click()
}

export async function redoMove(page: Page) {
  await openMoves(page)
  await page.getByRole('button', { name: 'Redo', exact: true }).click()
}

/** Looks at the network after a move, by its number in the list; 0 is the start. */
export async function lookAt(page: Page, move: number) {
  await openMoves(page)
  await rows(page).nth(move).click()
  await expect(lookingBack(page)).toBeVisible()
}

export async function showEmptyEdges(page: Page) {
  if (onPhone(page)) await page.getByRole('button', { name: 'Edges', exact: true }).click()
  const choice = page.getByRole('checkbox', { name: 'Show edges with capacity 0' })
  await choice.check()
  if (!onPhone(page)) return
  await page.keyboard.press('Escape')
  await expect(choice).toHaveCount(0)
}
