import type { Graph } from '@/api/generated/models'

/**
 * Builds a Graph the way the API sends one: node 1 is the source S, the last node is the sink T,
 * other nodes are labelled by their number, and edges are numbered in the order given.
 */
export function graphFrom(nodeCount: number, connections: [from: number, to: number, capacity: number][]): Graph {
  const nodes = Array.from({ length: nodeCount }, (_, index) => {
    const id = index + 1
    return { id, label: id === 1 ? 'S' : id === nodeCount ? 'T' : String(id) }
  })
  const edges = connections.map(([from, to, capacity], index) => ({ id: index + 1, from, to, capacity }))
  return { nodes, edges, source: 1, sink: nodeCount }
}

// The generator's frozen fallback problems (backend PrevalidatedFallbacks, requested seed 0),
// one per difficulty: real graph shapes at each size.
export const easyGraph = graphFrom(5, [[1, 2, 9], [2, 3, 3], [3, 4, 4], [4, 5, 9], [2, 4, 7], [3, 5, 7]])

export const mediumGraph = graphFrom(7, [
  [1, 2, 4], [2, 3, 12], [3, 4, 10], [4, 5, 2], [5, 6, 3], [6, 7, 5],
  [1, 5, 1], [1, 6, 4], [2, 7, 7], [2, 5, 15],
])

export const hardGraph = graphFrom(9, [
  [1, 2, 6], [2, 3, 6], [3, 4, 2], [4, 5, 11], [5, 6, 14], [6, 7, 17], [7, 8, 9], [8, 9, 17],
  [1, 3, 6], [2, 9, 6], [3, 9, 6], [2, 7, 4], [1, 7, 4], [4, 8, 1], [1, 5, 20],
])

const sizes = { easy: [5, 6], medium: [7, 10], hard: [9, 15] } as const

/**
 * Every shape the backend's generator (SeededDagGenerator) can give a network of this difficulty:
 * the path from S to T, Hard's three fixed edges, and every choice of further edges that skip ahead,
 * never straight from S to T. There are 10 Easy, 1,001 Medium and 10,626 Hard ones.
 */
export function* shapes(difficulty: keyof typeof sizes): Generator<Graph> {
  const [nodeCount, edgeCount] = sizes[difficulty]
  const path = Array.from({ length: nodeCount - 1 }, (_, index) => [index + 1, index + 2])
  const always = difficulty === 'hard' ? [...path, [1, 3], [2, nodeCount], [3, nodeCount]] : path
  const further: number[][] = []
  for (let from = 1; from < nodeCount; from++) {
    for (let to = from + 1; to <= nodeCount; to++) {
      const taken = always.some(edge => edge[0] === from && edge[1] === to)
      if (!taken && !(from === 1 && to === nodeCount)) further.push([from, to])
    }
  }
  function* choose(count: number, start: number): Generator<number[][]> {
    if (count === 0) yield []
    else for (let index = start; index < further.length; index++) {
      for (const rest of choose(count - 1, index + 1)) yield [further[index], ...rest]
    }
  }
  for (const chosen of choose(edgeCount - always.length, 0)) {
    yield graphFrom(nodeCount, [...always, ...chosen].map(([from, to], index) => [from, to, 1 + (index * 7) % 20]))
  }
}
