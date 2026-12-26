import { expect } from '@playwright/test'
import type { Locator, Page } from '@playwright/test'
import { original } from './board'
import { answer, next, submitSolution } from './play'

/** What takes the move editor's place while the player gives the final answer. */
export const finalAnswer = (page: Page): Locator => page.getByRole('region', { name: 'Final answer' })
export const flowField = (page: Page): Locator => page.getByRole('textbox', { name: 'What is the maximum flow?' })
/** What takes its place after a right answer. */
export const result = (page: Page): Locator => page.getByRole('region', { name: 'Result' })

/** Fills in the three parts, up to the last step; cut edges are written like 'A->C'. */
export async function enterFinalAnswer(page: Page, flow: string, nodes: string[] = [], edges: string[] = []) {
  await submitSolution(page).click()
  await flowField(page).fill(flow)
  await next(page).click()
  for (const node of nodes) await page.getByTestId(`node-${node}`).click()
  await next(page).click()
  for (const edge of edges) await page.getByTestId(original(edge)).click()
}

/** From the last step: agrees to the summary. */
export async function sendFinalAnswer(page: Page) {
  await finalAnswer(page).getByRole('button', { name: 'Submit final answer' }).click()
  await answer(page, 'Submit')
  await expect(page.getByRole('alertdialog')).toHaveCount(0)
}
