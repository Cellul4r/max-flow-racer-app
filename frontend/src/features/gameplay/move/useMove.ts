import { useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import type { FieldErrors } from 'react-hook-form'
import { z } from 'zod'
import type { Graph, MoveRequest } from '@/api/generated/models'
import { activeMoves, currentSnapshot } from '../rules/attempt'
import type { Attempt, Problem } from '../rules/attempt'
import { BOTTLENECK_RANGE, capacityRange, isBottleneck, isCapacity, typedNumber } from '../rules/moves'
import { nextEdges, pathNodes, reachedSink } from '../rules/path'
import { edgeKey, nodeName, residualEdges } from '../rules/residual'
import type { ResidualEdge, Snapshot } from '../rules/residual'

export type MoveStep = 'path' | 'bottleneck' | 'residuals'
/** What the player has typed, as text: the bottleneck, and the new capacities by residual edge. */
export type MoveNumbers = { bottleneck: string; capacities: Record<string, string> }
/** A problem names the field to fix when it has one: the bottleneck, or a residual edge. */
export type MoveMessage = { kind: 'hint' | 'problem' | 'done'; text: string; field?: string }

export type MoveEntry = ReturnType<typeof useMove>

/**
 * The move a player is entering: the path, then the bottleneck, then the new capacities (FR-051 to
 * FR-053). `submit` checks and records it, and returns the problem or null; this doesn't know who does that.
 */
export function useMove(attempt: Attempt, submit: (move: MoveRequest) => Problem | null | Promise<Problem | null>, { blocked = false, said }: {
  /** Something else is being saved, so taps don't count. */
  blocked?: boolean
  /** Something to tell the player at the start. */
  said?: string
} = {}) {
  const { graph, mode } = attempt
  const snapshot = currentSnapshot(attempt)
  // null until the player taps S, then empty with only S on the path.
  const [path, setPath] = useState<ResidualEdge[] | null>(null)
  const [step, setStep] = useState<MoveStep>('path')
  const [message, setMessage] = useState<MoveMessage | null>(said ? { kind: 'hint', text: said } : null)
  // What to do once the player agrees to lose the typed numbers.
  const [waiting, setWaiting] = useState<(() => void) | null>(null)
  const form = useForm<MoveNumbers>({ resolver: zodResolver(numbersSchema(graph)), defaultValues: numbersFor(graph, [], snapshot) })
  const { isDirty: typed, isSubmitting: saving } = form.formState

  const locked = attempt.status !== 'SOLVING' || saving || blocked
  const reachesSink = path !== null && reachedSink(graph, path)
  const onward = path === null || reachesSink ? [] : nextEdges(graph, snapshot, path)
  const last = nodeName(graph, path === null ? graph.source : pathNodes(graph, path).at(-1)!)
  const stuck = path !== null && !reachesSink && onward.length === 0

  /** Does something that loses the typed numbers; asks first when there are any. */
  function dropNumbers(action: () => void) {
    if (typed) setWaiting(() => action)
    else action()
  }

  function startWith(next: ResidualEdge[] | null, said: MoveMessage | null = null) {
    setPath(next)
    setStep('path')
    setMessage(said)
    form.reset(numbersFor(graph, next ?? [], snapshot))
  }

  const refuse = (text: string) => setMessage({ kind: 'problem', text })

  function tapEdge(key: string) {
    if (locked) return
    const edge = onward.find(each => each.key === key)
    if (edge) dropNumbers(() => startWith([...path!, edge]))
    else if (path === null) refuse('Every path starts at S.')
    else refuse(reachesSink ? 'Your path already reaches T.' : `Choose an edge that starts at ${last} and has capacity left.`)
  }

  function tapNode(id: number) {
    if (locked) return
    if (path === null) {
      if (id === graph.source) startWith([])
      else refuse('Every path starts at S.')
      return
    }
    // A node on the path comes off it, with everything after it.
    const place = pathNodes(graph, path).indexOf(id)
    if (place >= 0) {
      dropNumbers(() => startWith(place === 0 ? null : path.slice(0, place - 1)))
      return
    }
    const edges = onward.filter(edge => edge.to === id)
    if (edges.length === 1) tapEdge(edges[0].key)
    else if (reachesSink) refuse('Your path already reaches T.')
    else if (edges.length === 0) refuse(`No edge with capacity left goes from ${last} to ${nodeName(graph, id)}.`)
    else refuse(`Two edges go from ${last} to ${nodeName(graph, id)}. Tap the number of the one you want.`)
  }

  function show({ message: text, step: at, edge }: Problem) {
    const field = at === 'BOTTLENECK' ? 'bottleneck' : at === 'RESIDUALS' && edge ? edgeKey(edge) : undefined
    if (at) setStep(at === 'PATH' ? 'path' : at === 'BOTTLENECK' ? 'bottleneck' : 'residuals')
    setMessage({ kind: 'problem', text, field })
  }

  /** The next step. At once, without waiting for the form, so nothing typed right after Enter gets lost. */
  function next() {
    if (step === 'path') {
      if (!reachesSink) return
      setStep('bottleneck')
    } else if (isBottleneck(typedNumber(form.getValues('bottleneck')))) setStep('residuals')
    else {
      show({ step: 'BOTTLENECK', message: BOTTLENECK_RANGE })
      return
    }
    setMessage(null)
  }

  function back() {
    setStep(step === 'residuals' ? 'bottleneck' : 'path')
    setMessage(null)
  }

  const save = form.handleSubmit(async numbers => {
    const number = activeMoves(attempt).length + 1
    const problem = await submit(moveFrom(graph, path!, snapshot, numbers))
    if (problem) show(problem)
    else {
      startWith(null, { kind: 'done', text: mode === 'GUIDED'
        ? `Correct! Move ${number} is saved.`
        : 'Move saved. It will be checked with your final answer.' })
    }
  }, errors => show(firstProblem(graph, path!, errors)))

  return {
    graph, mode, snapshot, path, step, form, saving, locked, reachesSink,
    message: message ?? (stuck ? { kind: 'hint', text: `You can't go on from ${last}. Tap ${last} to take it back.` } as MoveMessage : null),
    tapNode, tapEdge, next, back, save, dropNumbers, refuse,
    /** Starts over without a path, for example after Undo. */
    clear: (said?: string) => startWith(null, said ? { kind: 'done', text: said } : null),
    /** The player is asked whether the typed numbers may go. */
    asking: waiting !== null,
    keepNumbers: () => setWaiting(null),
    clearNumbers: () => {
      setWaiting(null)
      waiting?.()
    },
  }
}

/** Checks only that the numbers are allowed, never whether they are right (FR-075). */
function numbersSchema(graph: Graph) {
  return z.object({
    bottleneck: z.string().refine(text => isBottleneck(typedNumber(text)), BOTTLENECK_RANGE),
    capacities: z.record(z.string(), z.string()).superRefine((capacities, context) => {
      for (const edge of residualEdges(graph)) {
        const text = capacities[edge.key]
        if (text !== undefined && !isCapacity(typedNumber(text))) {
          context.addIssue({ code: 'custom', path: [edge.key], message: capacityRange(graph, edge) })
        }
      }
    }),
  })
}

/** The forward and the backward edge of every edge on the path, in path order. */
export function pathPairs(graph: Graph, path: ResidualEdge[]): [forward: ResidualEdge, backward: ResidualEdge][] {
  const edges = residualEdges(graph)
  return path.map(({ edge }) => [
    edges.find(each => each.edge === edge && each.direction === 'FORWARD')!,
    edges.find(each => each.edge === edge && each.direction === 'BACKWARD')!,
  ])
}

/** What the fields start with: no bottleneck, and the current capacities (FR-053). */
function numbersFor(graph: Graph, path: ResidualEdge[], snapshot: Snapshot): MoveNumbers {
  return { bottleneck: '', capacities: Object.fromEntries(pathPairs(graph, path).flat().map(({ key }) => [key, String(snapshot[key])])) }
}

/** The move as the API takes it, with only the capacities the player changed: the server keeps the others. */
function moveFrom(graph: Graph, path: ResidualEdge[], snapshot: Snapshot, { bottleneck, capacities }: MoveNumbers): MoveRequest {
  return {
    path: path.map(({ edge, direction }) => ({ edge, direction })),
    bottleneck: typedNumber(bottleneck),
    edits: pathPairs(graph, path).flat()
      .map(({ key, edge, direction }) => ({ edge, direction, capacity: typedNumber(capacities[key]), before: snapshot[key] }))
      .filter(({ capacity, before }) => capacity !== before)
      .map(({ edge, direction, capacity }) => ({ edge, direction, capacity })),
  }
}

/** The first number that isn't allowed: the bottleneck, then the capacities along the path. */
function firstProblem(graph: Graph, path: ResidualEdge[], { bottleneck, capacities }: FieldErrors<MoveNumbers>): Problem {
  if (bottleneck) return { step: 'BOTTLENECK', message: BOTTLENECK_RANGE }
  const edge = pathPairs(graph, path).flat().find(({ key }) => capacities?.[key])!
  return { step: 'RESIDUALS', edge, message: capacityRange(graph, edge) }
}
