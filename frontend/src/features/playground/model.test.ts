import { describe, expect, it } from 'vitest'
import { activeHistory, arcs, availableArcs, currentCapacities, initialCapacities, initialSession, maximumFlow, network, recordMove, reachableNodes, replay, undoMove, verifySolution } from './model'
import type { Network, Session } from './model'

const firstPath = ['sa:f', 'ab:f', 'bd:f', 'dt:f']
const firstEdits = { 'sa:f': '5', 'sa:r': '3', 'ab:f': '0', 'ab:r': '3', 'bd:f': '3', 'bd:r': '3', 'dt:f': '4', 'dt:r': '3' }
const reversePath = ['sb:f', 'ab:r', 'ac:f', 'ct:f']
const reverseEdits = { 'sb:f': '2', 'sb:r': '3', 'ab:f': '3', 'ab:r': '0', 'ac:f': '2', 'ac:r': '3', 'ct:f': '1', 'ct:r': '3' }
function withPath(session: Session, path = firstPath): Session { return { ...session, started: true, path } }
function firstMove() { return recordMove(withPath(initialSession()), network, 3, firstEdits) }

describe('local graph playground', () => {
  it('uses a directed fixture without opposite original edges, but retains independent residual IDs', () => {
    const pairs = network.edges.map(edge => [edge.source, edge.target].sort().join(':'))
    expect(new Set(pairs).size).toBe(network.edges.length)
    expect(arcs(network)).toHaveLength(network.edges.length * 2)
    expect(new Set(arcs(network).map(arc => arc.id)).size).toBe(network.edges.length * 2)
    expect(initialCapacities(network)['sa:r']).toBe(0)
  })

  it('records a manually entered correct move without changing the original network', () => {
    const before = initialCapacities(network)
    const session = firstMove()
    expect(session.revision).toBe(1)
    expect(currentCapacities(session, network)).toMatchObject({ 'sa:f': 5, 'sa:r': 3, 'ab:f': 0, 'ab:r': 3 })
    expect(initialCapacities(network)).toEqual(before)
    expect(session.path).toEqual([])
  })

  it('rejects a wrong Guided bottleneck and preserves history and graph state', () => {
    const session = recordMove(withPath(initialSession()), network, 2, firstEdits)
    expect(session.notice?.text).toContain('bottleneck')
    expect(session.headId).toBeNull()
    expect(session.revision).toBe(0)
    expect(currentCapacities(session, network)).toEqual(initialCapacities(network))
  })

  it('rejects incorrect Guided residual edits instead of silently fixing them', () => {
    const session = recordMove(withPath(initialSession()), network, 3, { ...firstEdits, 'sa:r': '0' })
    expect(session.notice?.kind).toBe('error')
    expect(session.moves).toHaveLength(0)
    expect(currentCapacities(session, network)['sa:r']).toBe(0)
  })

  it('stores an incorrect Challenge snapshot and returns the same neutral acknowledgment as a correct draft', () => {
    const start = withPath(initialSession('challenge'))
    const wrong = recordMove(start, network, 99, { ...firstEdits, 'sa:f': '99', 'ab:r': '17' })
    const right = recordMove(start, network, 3, firstEdits)
    expect(wrong.notice).toEqual(right.notice)
    expect(wrong.notice?.kind).toBe('info')
    expect(currentCapacities(wrong, network)['sa:f']).toBe(99)
    expect(currentCapacities(wrong, network)['ab:r']).toBe(17)
    expect(replay(network, activeHistory(wrong)).error).not.toBeNull()
  })

  it('restores the exact previous incorrect Challenge snapshot on Undo', () => {
    const wrong = recordMove(withPath(initialSession('challenge')), network, 99, { ...firstEdits, 'sa:f': '99' })
    const again = recordMove(withPath(wrong, ['sa:f', 'ac:f', 'ct:f']), network, 1,
      { 'sa:f': '20', 'sa:r': '1', 'ac:f': '12', 'ac:r': '5', 'ct:f': '9', 'ct:r': '2' })
    const restored = undoMove(again)
    expect(restored.revision).toBe(3)
    expect(currentCapacities(restored, network)).toEqual(currentCapacities(wrong, network))
    expect(restored.moves).toHaveLength(2)
  })

  it('augments through a cancellation arc by restoring forward capacity', () => {
    const session = recordMove(withPath(firstMove(), reversePath), network, 3, reverseEdits)
    expect(session.notice?.kind).toBe('success')
    expect(currentCapacities(session, network)).toMatchObject({ 'ab:f': 3, 'ab:r': 0, 'sb:f': 2, 'ct:f': 1 })
    expect(replay(network, activeHistory(session)).error).toBeNull()
  })

  it('keeps an abandoned future immutable and validates only the replacement branch', () => {
    const second = recordMove(withPath(firstMove(), reversePath), network, 3, reverseEdits)
    const restored = undoMove(second)
    const branch = recordMove(withPath(restored, ['sa:f', 'ac:f', 'ct:f']), network, 4,
      { 'sa:f': '1', 'sa:r': '7', 'ac:f': '1', 'ac:r': '4', 'ct:f': '0', 'ct:r': '4' })
    expect(branch.revision).toBe(4)
    expect(branch.moves).toHaveLength(3)
    expect(activeHistory(branch).map(move => move.id)).toEqual(['move-1', 'move-3'])
    expect(branch.moves[1]).toEqual(second.moves[1])
    expect(replay(network, activeHistory(branch)).error).toBeNull()
  })

  it('does not conflate an opposite original edge with another edge’s cancellation arc', () => {
    const graph = { ...network, edges: [...network.edges, { id: 'ba', source: 'B', target: 'A', capacity: 2 }] }
    const first = recordMove(withPath(initialSession()), graph, 3, firstEdits)
    const options = availableArcs(withPath(first, ['sb:f']), graph, 'A')
    expect(options.map(arc => arc.id).sort()).toEqual(['ab:r', 'ba:f'])
  })

  it('rejects malformed numeric fields equally in both modes', () => {
    for (const mode of ['guided', 'challenge'] as const) {
      const session = recordMove(withPath(initialSession(mode)), network, 3, { ...firstEdits, 'sa:f': '-1' })
      expect(session.notice?.kind).toBe('error')
      expect(session.revision).toBe(0)
    }
  })

  it('checks the complete solution, including the submitted flow and minimum cut', () => {
    const graph: Network = { source: 'S', sink: 'T', nodes: [{ id: 'S', label: 'S' }, { id: 'T', label: 'T' }], edges: [{ id: 'st', source: 'S', target: 'T', capacity: 4 }] }
    const done = recordMove(withPath(initialSession('challenge'), ['st:f']), graph, 4, { 'st:f': '0', 'st:r': '4' })
    expect(verifySolution(done, graph, { flow: 4, reachableNodeIds: ['S'], cutEdgeIds: ['st'] })).toBe(true)
    expect(verifySolution(done, graph, { flow: 3, reachableNodeIds: ['S'], cutEdgeIds: ['st'] })).toBe(false)
    expect(verifySolution(done, graph, { flow: 4, reachableNodeIds: ['S', 'T'], cutEdgeIds: ['st'] })).toBe(false)
    expect(verifySolution(done, graph, { flow: 4, reachableNodeIds: [], cutEdgeIds: [] })).toBe(false)
    expect(maximumFlow(network)).toBe(11)
    expect(undoMove({ ...done, finished: true })).toEqual({ ...done, finished: true })
  })

  it('requires the actual residual-reachable set even when another minimum cut has the same capacity', () => {
    const graph: Network = { source: 'S', sink: 'T', nodes: ['S', 'A', 'T'].map(id => ({ id, label: id })), edges: [
      { id: 'sa', source: 'S', target: 'A', capacity: 4 }, { id: 'at', source: 'A', target: 'T', capacity: 4 },
    ] }
    const done = recordMove(withPath(initialSession(), ['sa:f', 'at:f']), graph, 4, { 'sa:f': '0', 'sa:r': '4', 'at:f': '0', 'at:r': '4' })
    expect(verifySolution(done, graph, { flow: 4, reachableNodeIds: ['S'], cutEdgeIds: ['sa'] })).toBe(true)
    expect(verifySolution(done, graph, { flow: 4, reachableNodeIds: ['S', 'A'], cutEdgeIds: ['at'] })).toBe(false)
    for (const cutEdgeIds of [[], ['at'], ['sa', 'at'], ['sa', 'sa'], ['unknown'], ['sa:f']]) {
      expect(verifySolution(done, graph, { flow: 4, reachableNodeIds: ['S'], cutEdgeIds })).toBe(false)
    }
    expect(verifySolution(done, graph, { flow: 4, reachableNodeIds: ['S', 'S'], cutEdgeIds: ['sa'] })).toBe(false)
    expect(verifySolution(done, graph, { flow: 4, reachableNodeIds: ['S', 'missing'], cutEdgeIds: ['sa'] })).toBe(false)
  })

  it('includes backward residual arcs when checking reachability', () => {
    const graph: Network = { source: 'S', sink: 'T', nodes: ['S', 'A', 'B', 'T'].map(id => ({ id, label: id })), edges: [
      { id: 'sa', source: 'S', target: 'A', capacity: 1 }, { id: 'sb', source: 'S', target: 'B', capacity: 1 },
      { id: 'ab', source: 'A', target: 'B', capacity: 1 }, { id: 'bt', source: 'B', target: 'T', capacity: 1 },
    ] }
    const done = recordMove(withPath(initialSession(), ['sa:f', 'ab:f', 'bt:f']), graph, 1, {
      'sa:f': '0', 'sa:r': '1', 'ab:f': '0', 'ab:r': '1', 'bt:f': '0', 'bt:r': '1',
    })
    expect(reachableNodes(graph, currentCapacities(done, graph)).sort()).toEqual(['A', 'B', 'S'])
    expect(verifySolution(done, graph, { flow: 1, reachableNodeIds: ['S', 'B', 'A'], cutEdgeIds: ['bt'] })).toBe(true)
    expect(verifySolution(done, graph, { flow: 1, reachableNodeIds: ['S', 'B'], cutEdgeIds: ['bt'] })).toBe(false)
  })

  it('keeps parallel and opposite original cut-edge identities separate', () => {
    const graph: Network = { source: 'S', sink: 'T', nodes: ['S', 'T'].map(id => ({ id, label: id })), edges: [
      { id: 'one', source: 'S', target: 'T', capacity: 2 }, { id: 'two', source: 'S', target: 'T', capacity: 3 },
      { id: 'opposite', source: 'T', target: 'S', capacity: 7 },
    ] }
    const first = recordMove(withPath(initialSession(), ['one:f']), graph, 2, { 'one:f': '0', 'one:r': '2' })
    const done = recordMove(withPath(first, ['two:f']), graph, 3, { 'two:f': '0', 'two:r': '3' })
    expect(verifySolution(done, graph, { flow: 5, reachableNodeIds: ['S'], cutEdgeIds: ['two', 'one'] })).toBe(true)
    expect(verifySolution(done, graph, { flow: 5, reachableNodeIds: ['S'], cutEdgeIds: ['one', 'opposite'] })).toBe(false)
  })

  it('accepts an empty cut for a disconnected zero-flow network and rejects invalid recorded math', () => {
    const graph: Network = { source: 'S', sink: 'T', nodes: ['S', 'T'].map(id => ({ id, label: id })), edges: [] }
    expect(verifySolution(initialSession(), graph, { flow: 0, reachableNodeIds: ['S'], cutEdgeIds: [] })).toBe(true)
    const wrong = recordMove(withPath(initialSession('challenge')), network, 99, firstEdits)
    expect(verifySolution(wrong, network, { flow: 11, reachableNodeIds: ['S', 'A', 'B'], cutEdgeIds: ['ac', 'bd'] })).toBe(false)
  })

})
