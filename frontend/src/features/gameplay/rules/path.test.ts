import { describe, expect, it } from 'vitest'
import { movePath, nextEdges, pathNodes, pathOriginals, reachedSink } from './path'
import { residualEdges, startingSnapshot, withEdits } from './residual'
import type { ResidualEdge } from './residual'
import { ruleExamples } from './ruleExamples'

const { graph, moves } = ruleExamples
const start = startingSnapshot(graph)
const path = (...keys: string[]): ResidualEdge[] => keys.map(key => residualEdges(graph).find(edge => edge.key === key)!)
const keys = (edges: ResidualEdge[]) => edges.map(edge => edge.key)

describe('picking a path', () => {
  it('starts at S and follows the edges', () => {
    expect(pathNodes(graph, [])).toEqual([1])
    expect(pathNodes(graph, path('1:FORWARD', '3:FORWARD'))).toEqual([1, 2, 3])
  })

  it('is complete once it reaches T', () => {
    expect(reachedSink(graph, [])).toBe(false)
    expect(reachedSink(graph, path('1:FORWARD'))).toBe(false)
    expect(reachedSink(graph, path('1:FORWARD', '4:FORWARD'))).toBe(true)
  })

  it('offers the edges with capacity that lead from the last node to a new one', () => {
    expect(keys(nextEdges(graph, start, []))).toEqual(['1:FORWARD', '2:FORWARD'])
    expect(keys(nextEdges(graph, start, path('1:FORWARD')))).toEqual(['3:FORWARD', '4:FORWARD'])
    expect(nextEdges(graph, start, path('1:FORWARD', '4:FORWARD'))).toEqual([])
  })

  it('offers a backward edge once flow was sent over its edge, and never an empty edge', () => {
    const after = withEdits(start, moves['S-2-3-T first'].edits)

    expect(keys(nextEdges(graph, after, path('2:FORWARD')))).toEqual(['3:BACKWARD', '5:FORWARD'])
    expect(keys(nextEdges(graph, after, path('1:FORWARD')))).toEqual(['4:FORWARD'])
  })

  it('offers both edges when two lead to the same node', () => {
    const both = { ...graph, edges: [...graph.edges, { id: 6, from: 3, to: 2, capacity: 4 }] }
    const after = withEdits(startingSnapshot(both), moves['S-2-3-T first'].edits)

    expect(keys(nextEdges(both, after, path('2:FORWARD')).filter(edge => edge.to === 2))).toEqual(['3:BACKWARD', '6:FORWARD'])
  })

  it('lists the original edges under the path, in path order', () => {
    expect(pathOriginals(graph, path('2:FORWARD', '3:BACKWARD', '4:FORWARD')).map(edge => edge.id)).toEqual([2, 3, 4])
  })
})

describe('the path of a saved move', () => {
  it('gives its edges in order, for the list and the board', () => {
    expect(movePath(graph, moves['S-2-T'])).toEqual(path('1:FORWARD', '4:FORWARD'))
  })
})
