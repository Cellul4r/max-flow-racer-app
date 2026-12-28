import { z } from 'zod'
import type { Attempt } from '@/features/gameplay/rules/attempt'
import type { FinalAnswer } from '@/features/gameplay/rules/finalAnswer'
import { edgeKey, residualEdges } from '@/features/gameplay/rules/residual'
import type { Stopwatch } from './stopwatch'

/** What a refresh brings back. A path, numbers and an answer that are still being typed are not part of it. */
export type Practice = {
  attempt: Attempt
  /** The right answer, once the network is solved. */
  answer: FinalAnswer | null
  stopwatch: Stopwatch
}

const KEY = 'mfr-practice'

const whole = z.number().int().nonnegative()
const residualEdge = z.object({ edge: whole, direction: z.enum(['FORWARD', 'BACKWARD']) })
const move = z.object({
  path: z.array(residualEdge),
  bottleneck: whole,
  edits: z.array(residualEdge.extend({ capacity: whole })),
})

const saved = z.object({
  attempt: z.object({
    graph: z.object({
      nodes: z.array(z.object({ id: whole, label: z.string() })),
      edges: z.array(z.object({ id: whole, from: whole, to: whole, capacity: whole })),
      source: whole,
      sink: whole,
    }),
    mode: z.enum(['GUIDED', 'CHALLENGE']),
    status: z.enum(['SOLVING', 'VERIFIED_FINISHED']),
    steps: z.array(z.object({ number: whole, parent: whole.nullable(), move, snapshot: z.record(z.string(), whole) })),
    head: whole.nullable(),
    tail: whole.nullable(),
    revision: whole,
  }),
  answer: z.object({ flow: whole, sourceSide: z.array(whole), cutEdges: z.array(whole) }).nullable(),
  stopwatch: z.object({ before: z.number().nonnegative(), since: z.number().nullable() }),
}).refine(fitsTogether)

/** Every node, edge and move that something points to is there, so the page can show it. */
function fitsTogether({ attempt, answer }: Practice): boolean {
  const { graph, steps, head, tail, status } = attempt
  const nodes = new Set(graph.nodes.map(({ id }) => id))
  const edges = residualEdges(graph).map(({ key }) => key)
  const isStep = (step: number | null) => step === null || (step >= 1 && step <= steps.length)
  return [graph.source, graph.sink, ...graph.edges.flatMap(({ from, to }) => [from, to])].every(id => nodes.has(id))
    && steps.every(({ number, parent, move: { path, edits }, snapshot }, index) =>
      number === index + 1
      && isStep(parent) && (parent === null || parent < number)
      && [...path, ...edits].every(edge => edges.includes(edgeKey(edge)))
      && edges.every(key => key in snapshot))
    && isStep(head) && isStep(tail)
    && (status === 'VERIFIED_FINISHED') === (answer !== null)
}

/** Keeps the practice in this browser tab until the tab is closed. */
export function savePractice(practice: Practice) {
  try {
    sessionStorage.setItem(KEY, JSON.stringify(practice))
  } catch {
    // The browser may not allow it, or have no room. Practice goes on, only a refresh starts over.
  }
}

/** The practice kept in this tab, or null when there is none or it is damaged. */
export function savedPractice(): Practice | null {
  try {
    return saved.parse(JSON.parse(sessionStorage.getItem(KEY)!))
  } catch {
    return null
  }
}
