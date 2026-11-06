export type Mode = 'guided' | 'challenge'
export type Stage = 0 | 1 | 2
export type Capacities = Record<string, number>
export type Vertex = { id: string; label: string }
export type OriginalEdge = { id: string; source: string; target: string; capacity: number }
export type Network = {
  nodes: Vertex[]
  edges: OriginalEdge[]
  source: string
  sink: string
}
export type Arc = { id: string; edgeId: string; source: string; target: string; reverse: boolean }
export type RecordedMove = {
  id: string
  parentId: string | null
  path: string[]
  bottleneck: number
  snapshot: Capacities
}
export type Notice = { kind: 'info' | 'success' | 'error'; text: string; field?: string }
export type Session = {
  mode: Mode
  started: boolean
  path: string[]
  headId: string | null
  moves: RecordedMove[]
  revision: number
  notice: Notice | null
  finished: boolean
}

// Deterministic prototype data. There is only one original edge per unordered node pair.
export const network: Network = {
  source: 'S', sink: 'T',
  nodes: ['S', 'A', 'B', 'C', 'D', 'T'].map(id => ({ id, label: id })),
  edges: [
    { id: 'sa', source: 'S', target: 'A', capacity: 8 },
    { id: 'sb', source: 'S', target: 'B', capacity: 5 },
    { id: 'ab', source: 'A', target: 'B', capacity: 3 },
    { id: 'ac', source: 'A', target: 'C', capacity: 5 },
    { id: 'bd', source: 'B', target: 'D', capacity: 6 },
    { id: 'cd', source: 'C', target: 'D', capacity: 3 },
    { id: 'ct', source: 'C', target: 'T', capacity: 4 },
    { id: 'dt', source: 'D', target: 'T', capacity: 7 },
  ],
}

export function arcs(graph: Network): Arc[] {
  return graph.edges.flatMap(edge => [
    { id: `${edge.id}:f`, edgeId: edge.id, source: edge.source, target: edge.target, reverse: false },
    { id: `${edge.id}:r`, edgeId: edge.id, source: edge.target, target: edge.source, reverse: true },
  ])
}

export function initialCapacities(graph: Network): Capacities {
  return Object.fromEntries(graph.edges.flatMap(edge => [[`${edge.id}:f`, edge.capacity], [`${edge.id}:r`, 0]]))
}

export function initialSession(mode: Mode = 'guided'): Session {
  return { mode, started: false, path: [], headId: null, moves: [], revision: 0, notice: null, finished: false }
}

export function activeHistory(session: Session): RecordedMove[] {
  const byId = new Map(session.moves.map(move => [move.id, move]))
  const chain: RecordedMove[] = []
  let id = session.headId
  while (id) {
    const move = byId.get(id)
    if (!move) throw new Error('Missing active history step')
    chain.unshift(move)
    id = move.parentId
  }
  return chain
}

export function currentCapacities(session: Session, graph: Network): Capacities {
  return session.moves.find(move => move.id === session.headId)?.snapshot ?? initialCapacities(graph)
}

export function pathNodes(path: string[], graph: Network): string[] {
  const byId = new Map(arcs(graph).map(arc => [arc.id, arc]))
  return [graph.source, ...path.map(id => byId.get(id)!.target)]
}

export function completePath(path: string[], graph: Network): boolean {
  return path.length > 0 && pathNodes(path, graph).at(-1) === graph.sink
}

export function pathEdges(path: string[], graph: Network): OriginalEdge[] {
  const ids = new Set(path.map(id => arcs(graph).find(arc => arc.id === id)?.edgeId))
  return [...ids].flatMap(id => graph.edges.filter(edge => edge.id === id))
}

export function availableArcs(session: Session, graph: Network, target?: string): Arc[] {
  if (!session.started || session.finished) return []
  const nodes = pathNodes(session.path, graph)
  const from = nodes.at(-1)!
  if (from === graph.sink) return []
  const snapshot = currentCapacities(session, graph)
  return arcs(graph).filter(arc => arc.source === from && (!target || arc.target === target)
    && !nodes.includes(arc.target) && snapshot[arc.id] > 0)
}

function checkMove(graph: Network, previous: Capacities, path: string[], bottleneck: number, snapshot: Capacities): { text: string; field?: string } | null {
  const byId = new Map(arcs(graph).map(arc => [arc.id, arc]))
  const visited = new Set([graph.source])
  let current = graph.source
  let minimum = Infinity
  for (const id of path) {
    const arc = byId.get(id)
    if (!arc || arc.source !== current || visited.has(arc.target) || previous[id] <= 0) {
      return { text: 'Choose a continuous source-to-sink path using positive residual capacities.' }
    }
    visited.add(arc.target)
    current = arc.target
    minimum = Math.min(minimum, previous[id])
  }
  if (!path.length || current !== graph.sink) return { text: 'Complete your path from S to T first.' }
  if (minimum !== bottleneck) return { text: 'Check your bottleneck: it must equal the smallest residual capacity on the selected path.', field: 'bottleneck' }
  const expected = { ...previous }
  for (const id of path) {
    const arc = byId.get(id)!
    expected[id] -= bottleneck
    expected[`${arc.edgeId}:${arc.reverse ? 'f' : 'r'}`] += bottleneck
  }
  if (Object.keys(snapshot).length !== Object.keys(expected).length) return { text: 'The residual snapshot is incomplete.' }
  for (const arc of byId.values()) {
    if (snapshot[arc.id] !== expected[arc.id]) {
      return { text: `Check the residual pair for ${arc.source} → ${arc.target}. Update both directions by hand.`, field: arc.id }
    }
  }
  return null
}

export function replay(graph: Network, history: RecordedMove[]): { snapshot: Capacities; error: string | null } {
  let snapshot = initialCapacities(graph)
  for (const move of history) {
    const error = checkMove(graph, snapshot, move.path, move.bottleneck, move.snapshot)
    if (error) return { snapshot, error: error.text }
    snapshot = move.snapshot
  }
  return { snapshot, error: null }
}

export function recordMove(session: Session, graph: Network, bottleneck: number, edits: Record<string, string>): Session {
  if (session.finished) return session
  const fields = pathEdges(session.path, graph).flatMap(edge => [`${edge.id}:f`, `${edge.id}:r`])
  if (!completePath(session.path, graph) || !Number.isSafeInteger(bottleneck) || bottleneck <= 0
    || fields.some(id => !/^\d+$/.test(edits[id] ?? '') || !Number.isSafeInteger(Number(edits[id])))) {
    return { ...session, notice: { kind: 'error', text: 'Enter a positive whole-number bottleneck and a non-negative whole number for each residual field.' } }
  }
  const snapshot = { ...currentCapacities(session, graph) }
  for (const id of fields) snapshot[id] = Number(edits[id])
  if (session.mode === 'guided') {
    const previous = replay(graph, activeHistory(session))
    const error = previous.error ? { text: previous.error } : checkMove(graph, previous.snapshot, session.path, bottleneck, snapshot)
    if (error) return { ...session, notice: { kind: 'error', ...error } }
  }
  // Challenge storage deliberately does not call the mathematical validator.
  const id = `move-${session.moves.length + 1}`
  const move = { id, parentId: session.headId, path: [...session.path], bottleneck, snapshot }
  return {
    ...session, moves: [...session.moves, move], headId: id, revision: session.revision + 1,
    path: [], started: false,
    notice: session.mode === 'guided'
      ? { kind: 'success', text: 'Move checked and recorded locally. Your entered residual network is now displayed.' }
      : { kind: 'info', text: 'Draft recorded locally. Your moves will be checked with your final answer.' },
  }
}

export function undoMove(session: Session): Session {
  if (!session.headId || session.finished) return session
  const head = session.moves.find(move => move.id === session.headId)!
  return { ...session, headId: head.parentId, revision: session.revision + 1, path: [], started: false,
    notice: { kind: 'info', text: 'Last move undone. The exact previous entered snapshot has been restored.' } }
}

// Local reference calculation for the explicit final check only, never for canvas hints.
export function maximumFlow(graph: Network): number {
  const snapshot = initialCapacities(graph)
  const all = arcs(graph)
  let total = 0
  for (;;) {
    const parents = new Map<string, Arc>()
    const queue = [graph.source]
    const visited = new Set(queue)
    for (let index = 0; index < queue.length && !visited.has(graph.sink); index++) {
      for (const arc of all) {
        if (arc.source === queue[index] && snapshot[arc.id] > 0 && !visited.has(arc.target)) {
          visited.add(arc.target)
          parents.set(arc.target, arc)
          queue.push(arc.target)
        }
      }
    }
    if (!visited.has(graph.sink)) return total
    const path: Arc[] = []
    for (let node = graph.sink; node !== graph.source;) {
      const arc = parents.get(node)!
      path.unshift(arc)
      node = arc.source
    }
    const bottleneck = Math.min(...path.map(arc => snapshot[arc.id]))
    for (const arc of path) {
      snapshot[arc.id] -= bottleneck
      snapshot[`${arc.edgeId}:${arc.reverse ? 'f' : 'r'}`] += bottleneck
    }
    total += bottleneck
  }
}

export type FinalAnswer = { flow: number; reachableNodeIds: string[]; cutEdgeIds: string[] }

// Used only for explicit final verification, never to fill the player's answer.
export function reachableNodes(graph: Network, snapshot: Capacities): string[] {
  const visited = new Set([graph.source])
  const queue = [graph.source]
  const residual = arcs(graph)
  for (let index = 0; index < queue.length; index++) {
    for (const arc of residual) {
      if (arc.source === queue[index] && snapshot[arc.id] > 0 && !visited.has(arc.target)) {
        visited.add(arc.target)
        queue.push(arc.target)
      }
    }
  }
  return [...visited]
}

function sameIds(answer: string[], expected: string[]): boolean {
  return answer.length === new Set(answer).size && answer.length === expected.length
    && expected.every(id => answer.includes(id))
}

export function verifySolution(session: Session, graph: Network, answer: FinalAnswer): boolean {
  const history = activeHistory(session)
  const checked = replay(graph, history)
  if (!Number.isSafeInteger(answer.flow) || answer.flow < 0 || checked.error) return false
  const reachable = reachableNodes(graph, checked.snapshot)
  if (reachable.includes(graph.sink) || !sameIds(answer.reachableNodeIds, reachable)) return false
  const side = new Set(reachable)
  const cut = graph.edges.filter(edge => side.has(edge.source) && !side.has(edge.target))
  return sameIds(answer.cutEdgeIds, cut.map(edge => edge.id))
    && answer.flow === history.reduce((sum, move) => sum + move.bottleneck, 0)
    && answer.flow === maximumFlow(graph)
    && cut.reduce((sum, edge) => sum + edge.capacity, 0) === answer.flow
}
