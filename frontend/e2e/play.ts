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

export async function undoMove(page: Page) {
  if (onPhone(page)) await page.getByRole('button', { name: /^Moves/ }).click()
  await page.getByRole('button', { name: 'Undo last move' }).click()
}

export async function showEmptyEdges(page: Page) {
  if (onPhone(page)) await page.getByRole('button', { name: 'Edges', exact: true }).click()
  const choice = page.getByRole('checkbox', { name: 'Show edges with capacity 0' })
  await choice.check()
  if (!onPhone(page)) return
  await page.keyboard.press('Escape')
  await expect(choice).toHaveCount(0)
}
