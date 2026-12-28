import type { Edge, Graph, MoveRequest } from '@/api/generated/models'
import { residualEdges } from './residual'
import type { ResidualEdge, Snapshot } from './residual'

/** The nodes a path visits so far, S first. */
export function pathNodes(graph: Graph, path: ResidualEdge[]): number[] {
  return [graph.source, ...path.map(edge => edge.to)]
}

export function reachedSink(graph: Graph, path: ResidualEdge[]): boolean {
  return pathNodes(graph, path).at(-1) === graph.sink
}

/** The edges the path may continue on: they start at its last node, have capacity left and lead to a new node. */
export function nextEdges(graph: Graph, snapshot: Snapshot, path: ResidualEdge[]): ResidualEdge[] {
  if (reachedSink(graph, path)) return []
  const visited = pathNodes(graph, path)
  return residualEdges(graph).filter(edge =>
    edge.from === visited.at(-1) && !visited.includes(edge.to) && snapshot[edge.key] > 0)
}

/** The original edges under the path, in path order. A path never uses both directions of one edge. */
export function pathOriginals(graph: Graph, path: ResidualEdge[]): Edge[] {
  return path.map(({ edge }) => graph.edges.find(original => original.id === edge)!)
}

/** The edges of a saved move, in path order. */
export function movePath(graph: Graph, move: MoveRequest): ResidualEdge[] {
  const edges = residualEdges(graph)
  return move.path.map(id => edges.find(edge => edge.edge === id.edge && edge.direction === id.direction)!)
}
