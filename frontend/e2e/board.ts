import { expect } from '@playwright/test'
import type { Locator, Page } from '@playwright/test'
import type { Graph } from '../src/api/generated/models'
import { startAttempt } from '../src/features/gameplay/rules/attempt'
import { network } from '../src/features/playground/network'
import type { Practice } from '../src/features/playground/savedPractice'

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
/** Opens the playground, on its own network or another one, and waits until the board has fitted it in the view. */
export async function openBoard(page: Page, graph: Graph = network) {
  if (graph !== network) await leavePractice(page, { attempt: startAttempt(graph, 'GUIDED') })
  await page.goto('/playground')
  await expect(board(page)).toHaveCSS('opacity', '1')
}

/** Puts a practice in the tab, as if the player had left it there. It is what the first page they open finds. */
export async function leavePractice(page: Page, practice: Partial<Practice>) {
  const saved: Practice = { attempt: startAttempt(network, 'GUIDED'), answer: null, stopwatch: { before: 0, since: null }, ...practice }
  await page.addInitScript(text => {
    if (sessionStorage.getItem('mfr-practice') === null) sessionStorage.setItem('mfr-practice', text)
  }, JSON.stringify(saved))
}

/** Clears what the tab has kept, so the next `openBoard` starts a new practice. */
export const forgetPractice = (page: Page) => page.evaluate(() => sessionStorage.removeItem('mfr-practice'))

export const nodesOf = (page: Page): Locator => board(page).getByTestId(/^node-/)
export const numbersOf = (page: Page): Locator => board(page).getByTestId(/^residual-/)

/** The bar's parts from left to right: none is cut off, and none lies over the next one. */
export async function barFits(page: Page) {
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  const problems = await page.getByRole('banner').evaluate(header => {
    const parts = [...header.querySelectorAll('a, button, h1, [role=timer], [data-testid=saved-moves]')]
      .filter(part => part.getClientRects().length > 0 && part.getBoundingClientRect().width > 1)
      .map(part => ({ part, box: part.getBoundingClientRect(), name: part.getAttribute('aria-label') ?? part.textContent }))
    const inside = parts.filter(({ box }) => box.left < 0 || box.right > innerWidth + 0.5).map(({ name }) => `${name} is cut off`)
    const small = parts.filter(({ part, box }) => part.matches('button') && (box.height < 40 || (box.width < 40))).map(({ name }) => `${name} is small`)
    const over = parts.flatMap(({ part, box, name }, index) => parts.slice(index + 1)
      .filter(other => !part.contains(other.part) && !(part.parentElement === other.part.parentElement && other.part.matches('[role=timer]')))
      .filter(other => box.right > other.box.left + 0.5 && other.box.right > box.left + 0.5)
      .map(other => `${name} lies over ${other.name}`))
    return [...inside, ...small, ...over]
  })
  expect(problems).toEqual([])
}

/** Browsers under test have no phone's keyboard: this reports what one does to the visible part of the page. */
export const keyboard = (page: Page, height: number, scrolled: number) => page.evaluate(([height, scrolled]) => {
  Object.defineProperties(window.visualViewport!, {
    height: { configurable: true, get: () => innerHeight - height },
    offsetTop: { configurable: true, get: () => scrolled },
  })
  window.visualViewport!.dispatchEvent(new Event('resize'))
}, [height, scrolled])
