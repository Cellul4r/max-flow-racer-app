import type { Page } from '@playwright/test'

export async function enterFinalAnswer(page: Page, flow: string, nodes: string[] = [], edges: string[] = []) {
  await page.getByRole('button', { name: 'Submit solution', exact: true }).click()
  await page.getByLabel('Your maximum-flow value').fill(flow)
  await page.getByRole('button', { name: 'Select reachable nodes', exact: true }).click()
  for (const node of nodes) await page.getByRole('checkbox', { name: `Reachable node ${node}`, exact: true }).check()
  await page.getByRole('button', { name: 'Select minimum-cut edges', exact: true }).click()
  for (const edge of edges) await page.getByRole('checkbox', { name: new RegExp(`, edge ${edge}$`) }).check()
}
