import { describe, expect, it } from 'vitest'
import { checkFinalAnswer } from './finalAnswer'
import { ruleExamples } from './ruleExamples'

const { graph, moves, finalAnswers } = ruleExamples

describe('checking the final answer', () => {
  it.each(finalAnswers)('$name', ({ moves: names, answer, failure, message }) => {
    expect(checkFinalAnswer(graph, names.map(name => moves[name]), answer)).toEqual(failure && { part: failure, message })
  })

  it('sees a path that is left only through a backward edge', () => {
    const edge = (id: number, from: number, to: number) => ({ id, from, to, capacity: 1 })
    const diamond = { ...graph, edges: [edge(1, 1, 2), edge(2, 1, 3), edge(3, 2, 3), edge(4, 2, 4), edge(5, 3, 4)] }
    const path = [1, 3, 5].map(id => ({ edge: id, direction: 'FORWARD' as const }))
    const edits = path.flatMap(id => [{ ...id, capacity: 0 }, { ...id, direction: 'BACKWARD' as const, capacity: 1 }])

    // After S->2->3->T, one more unit can go S->3->2->T by taking 2->3 back.
    expect(checkFinalAnswer(diamond, [{ path, bottleneck: 1, edits }], { flow: 1, sourceSide: [1, 3], cutEdges: [1, 5] })?.part).toBe('FLOW')
  })

  it('accepts an empty cut when nothing can flow', () => {
    const apart = { ...graph, edges: [] }

    expect(checkFinalAnswer(apart, [], { flow: 0, sourceSide: [1], cutEdges: [] })).toBeNull()
  })

  it('tells parallel edges and an opposite edge apart in the cut', () => {
    const parallel = { ...graph, nodes: [graph.nodes[0], graph.nodes[3]], edges: [
      { id: 1, from: 1, to: 4, capacity: 2 }, { id: 2, from: 1, to: 4, capacity: 3 }, { id: 3, from: 4, to: 1, capacity: 7 },
    ] }
    const send = (edge: number, bottleneck: number) => ({
      path: [{ edge, direction: 'FORWARD' as const }], bottleneck,
      edits: [{ edge, direction: 'FORWARD' as const, capacity: 0 }, { edge, direction: 'BACKWARD' as const, capacity: bottleneck }],
    })
    const both = [send(1, 2), send(2, 3)]

    expect(checkFinalAnswer(parallel, both, { flow: 5, sourceSide: [1], cutEdges: [2, 1] })).toBeNull()
    expect(checkFinalAnswer(parallel, both, { flow: 5, sourceSide: [1], cutEdges: [1, 3] })?.part).toBe('CUT')
  })
})
