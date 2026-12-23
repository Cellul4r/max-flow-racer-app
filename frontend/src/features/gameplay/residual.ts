import type { Graph, ResidualEdgeRequest, ResidualEditRequest } from '@/api/generated/models'

/** A residual edge as the API names it: the original edge's ID, and FORWARD (its own way) or BACKWARD. */
export type ResidualEdgeId = ResidualEdgeRequest

/** A residual edge with its key and the nodes it points from and to. */
export type ResidualEdge = ResidualEdgeId & { key: string; from: number; to: number }

/** The capacity of every residual edge, by its key. */
export type Snapshot = Record<string, number>

/** One text per residual edge, for lookups and React keys: '3:BACKWARD'. */
export function edgeKey({ edge, direction }: ResidualEdgeId): string {
  return `${edge}:${direction}`
}

export function oppositeEdge({ edge, direction }: ResidualEdgeId): ResidualEdgeId {
  return { edge, direction: direction === 'FORWARD' ? 'BACKWARD' : 'FORWARD' }
}

/** Both residual edges of every original edge, in the network's order. */
export function residualEdges(graph: Graph): ResidualEdge[] {
  return graph.edges.flatMap(({ id, from, to }) => [
    { edge: id, direction: 'FORWARD', key: edgeKey({ edge: id, direction: 'FORWARD' }), from, to },
    { edge: id, direction: 'BACKWARD', key: edgeKey({ edge: id, direction: 'BACKWARD' }), from: to, to: from },
  ])
}

/** The capacities before the first move: all of it forward, none backward. */
export function startingSnapshot(graph: Graph): Snapshot {
  const capacities = new Map(graph.edges.map(edge => [edge.id, edge.capacity]))
  return Object.fromEntries(residualEdges(graph).map(({ key, edge, direction }) =>
    [key, direction === 'FORWARD' ? capacities.get(edge)! : 0]))
}

/** The snapshot with the player's numbers in it, exactly as typed (FR-055, FR-062). */
export function withEdits(snapshot: Snapshot, edits: ResidualEditRequest[]): Snapshot {
  return { ...snapshot, ...Object.fromEntries(edits.map(edit => [edgeKey(edit), edit.capacity])) }
}

export function nodeName(graph: Graph, id: number): string {
  return graph.nodes.find(node => node.id === id)!.label
}

/** 'Edge S->2', written the way the edge points. The edge must be in the network. */
export function edgeName(graph: Graph, id: ResidualEdgeId): string {
  const { from, to } = residualEdges(graph).find(edge => edge.key === edgeKey(id))!
  return `Edge ${nodeName(graph, from)}->${nodeName(graph, to)}`
}
