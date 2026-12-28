import { describe, expect, it } from 'vitest'
import { edgeKey, edgeName, residualEdges, startingSnapshot, withEdits } from './residual'
import { ruleExamples } from './ruleExamples'

const { graph } = ruleExamples

describe('residual edges', () => {
  it('gives every original edge a forward edge and a backward edge the other way', () => {
    const edges = residualEdges(graph)

    expect(edges).toHaveLength(10)
    expect(edges.slice(0, 2)).toEqual([
      { edge: 1, direction: 'FORWARD', key: '1:FORWARD', from: 1, to: 2 },
      { edge: 1, direction: 'BACKWARD', key: '1:BACKWARD', from: 2, to: 1 },
    ])
  })

  it('keeps an opposite original edge apart from another edge\'s backward edge', () => {
    const both = residualEdges({ ...graph, edges: [...graph.edges, { id: 6, from: 3, to: 2, capacity: 4 }] })

    expect(both.filter(edge => edge.from === 3 && edge.to === 2).map(edge => edge.key)).toEqual(['3:BACKWARD', '6:FORWARD'])
  })

  it('starts with the full capacity forward and none backward', () => {
    expect(startingSnapshot(graph)).toMatchObject({ '1:FORWARD': 3, '1:BACKWARD': 0, '5:FORWARD': 3, '5:BACKWARD': 0 })
  })

  it('puts typed numbers into a new snapshot and leaves the old one alone', () => {
    const start = startingSnapshot(graph)
    const after = withEdits(start, [{ edge: 1, direction: 'BACKWARD', capacity: 7 }])

    expect(after).toEqual({ ...startingSnapshot(graph), '1:BACKWARD': 7 })
    expect(start).toEqual(startingSnapshot(graph))
  })

  it('names an edge in the direction it points, with the labels on the network', () => {
    const letters = { ...graph, nodes: graph.nodes.map(node => node.id === 2 ? { ...node, label: 'A' } : node) }

    expect(edgeName(graph, { edge: 1, direction: 'FORWARD' })).toBe('Edge S->2')
    expect(edgeName(graph, { edge: 5, direction: 'BACKWARD' })).toBe('Edge T->3')
    expect(edgeName(letters, { edge: 1, direction: 'BACKWARD' })).toBe('Edge A->S')
  })

  it('has one key per residual edge', () => {
    expect(edgeKey({ edge: 12, direction: 'BACKWARD' })).toBe('12:BACKWARD')
  })
})
