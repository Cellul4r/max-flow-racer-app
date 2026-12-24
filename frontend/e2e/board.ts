import { expect } from '@playwright/test'
import type { Locator, Page } from '@playwright/test'
import type { Graph } from '../src/api/generated/models'
import { network } from '../src/features/playground/network'

/** Names for a network's residual edges, written like 'A->B', as the board's test IDs and edge IDs use them. */
export function namesIn(graph: Graph) {
  const label = (id: number) => graph.nodes.find(node => node.id === id)!.label
  const find = (from: string, to: string) => graph.edges.find(edge => label(edge.from) === from && label(edge.to) === to)

  /** The ID of a residual edge: it is the backward edge when the network's own edge goes the other way. */
  function edgeId(name: string): string {
    const [from, to] = name.split('->')
    const forward = find(from, to)
    const edge = forward ?? find(to, from)
    if (!edge) throw new Error(`The network has no edge between ${from} and ${to}`)
    return `${edge.id}:${forward ? 'FORWARD' : 'BACKWARD'}`
  }

  return {
    edgeId,
    /** The test ID of a capacity in the residual network. */
    residual: (name: string) => `residual-${edgeId(name)}`,
    /** The test ID of a capacity in the original network. */
    original: (name: string) => `edge-${edgeId(name).split(':')[0]}`,
    /** Which node each residual edge points to, by the edge's ID. */
    targets: Object.fromEntries(graph.edges.flatMap(({ id, from, to }) =>
      [[`${id}:FORWARD`, label(to)], [`${id}:BACKWARD`, label(from)]])) as Record<string, string>,
  }
}

/** The same for the playground's own network. */
export const { edgeId, residual, original, targets } = namesIn(network)

/** The board itself, while it shows the residual network. */
export const board = (page: Page): Locator => page.getByRole('application', { name: 'Interactive residual network' })
/** Opens the playground, and waits until the board has fitted its network in the view. */
export async function openBoard(page: Page, address = '/playground') {
  await page.goto(address)
  await expect(board(page)).toHaveCSS('opacity', '1')
}

export const nodesOf = (page: Page): Locator => board(page).getByTestId(/^node-/)
export const numbersOf = (page: Page): Locator => board(page).getByTestId(/^residual-/)
