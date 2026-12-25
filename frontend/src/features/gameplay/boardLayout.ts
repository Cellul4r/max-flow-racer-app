import type { Graph, ResidualEdgeRequest } from '@/api/generated/models'
import { beside, boundsOf, pointsAlong, round, trimmed, turnedAround } from '@/components/network/curve'
import type { Curve, Point } from '@/components/network/curve'
import { NODE_RADIUS, placeNetwork, roleOf } from '@/components/network/layout'
import type { Direction, PlacedNode, Spacing } from '@/components/network/layout'
import { placeNumbers } from './placeNumbers'

/** A line of the board, from just outside one node to just outside the next, and the middle of its number. */
export type Line = { curve: Curve; label: Point }

/**
 * An edge's three lines. It is drawn `alone` along the middle while only one of its directions shows,
 * and as `forward` and `backward` side by side when both do.
 */
export type EdgeLines = { id: number; alone: Line; forward: Line; backward: Line }

export type BoardLayout = { nodes: PlacedNode[]; edges: EdgeLines[]; width: number; height: number }

/**
 * Wide enough for two lines per edge. A Hard network from top to bottom fits a 360 × 590 px area at
 * almost full size. The reach differs a lot from lane to lane, so lines that share a node soon part.
 */
const SPACING: Record<Direction, Spacing> = {
  down: { along: 112, across: 136, outside: 20, lane: 28, reach: 90, reachStep: 45, leastReach: 10, clearance: NODE_RADIUS + 12 },
  right: { along: 150, across: 132, outside: 20, lane: 28, reach: 100, reachStep: 50, leastReach: 10, clearance: NODE_RADIUS + 12 },
}
// Between neighboring nodes the two directions bow this far to their sides, so both numbers fit next
// to each other. In the lanes outside they run parallel, half a lane apart.
const BOW = 14
const PARALLEL = 7
// Lines stop here, clear of the outline around a node that is chosen or can come next.
const LINE_GAP = NODE_RADIUS + 7
/** A node can be tapped up to here, a little outside its circle. */
export const TAP_RADIUS = NODE_RADIUS + 6
/** The size of the label around a number. */
export const NUMBER = { width: 26, height: 22 }
// Room around the outermost lines, numbers and outlines.
const MARGIN = 8

/** Where the board draws a network, in its own units: every node, and for every edge its three lines with a place for each number. */
export function layoutBoard(graph: Graph, direction: Direction): BoardLayout {
  const { centers, lines } = placeNetwork(graph, SPACING[direction], direction)
  // By ID, so the drawing doesn't depend on the order the API lists the edges in.
  const edges = graph.edges.toSorted((a, b) => a.id - b.id).map(({ id, from, to }) => {
    const { curve, outside } = lines.get(id)!
    const between = (line: Curve, start: number, end: number) =>
      trimmed(line, { center: centers.get(start)!, radius: LINE_GAP }, { center: centers.get(end)!, radius: LINE_GAP })
    const aside = (line: Curve) => outside ? beside(line, PARALLEL, PARALLEL) : beside(line, BOW)
    return {
      id,
      alone: between(curve, from, to),
      forward: between(aside(curve), from, to),
      backward: between(aside(turnedAround(curve)), to, from),
    }
  })
  const numbered = edges.flatMap(({ id, alone, forward, backward }) => [
    { edge: id, alone: true, curve: alone }, { edge: id, alone: false, curve: forward }, { edge: id, alone: false, curve: backward },
  ])
  const labels = placeNumbers(numbered, [...centers.values()], { node: NODE_RADIUS, tapArea: TAP_RADIUS }, NUMBER)

  // Cut the drawing to what is in it, with a margin.
  const { left, top, right, bottom } = boundsOf([
    ...[...centers.values()].flatMap(center => cornersOf(center, 2 * TAP_RADIUS, 2 * TAP_RADIUS)),
    ...labels.flatMap(label => cornersOf(label, NUMBER.width, NUMBER.height)),
    ...numbered.flatMap(({ curve }) => pointsAlong(curve)),
  ])
  const shift = ({ x, y }: Point) => round({ x: x - left + MARGIN, y: y - top + MARGIN })
  const shiftCurve = ({ from, controls: [first, second], to }: Curve): Curve => ({ from: shift(from), controls: [shift(first), shift(second)], to: shift(to) })
  const line = (index: number): Line => ({ curve: shiftCurve(numbered[index].curve), label: shift(labels[index]) })
  return {
    nodes: graph.nodes.map(({ id, label }) => ({ id, label, role: roleOf(id, graph), ...shift(centers.get(id)!) })),
    edges: edges.map(({ id }, index) => ({ id, alone: line(3 * index), forward: line(3 * index + 1), backward: line(3 * index + 2) })),
    width: Math.ceil(right - left + 2 * MARGIN),
    height: Math.ceil(bottom - top + 2 * MARGIN),
  }
}

/** The line of one direction of an edge: along the middle, or on its own side while both directions show. */
export function lineFor({ alone, forward, backward }: EdgeLines, direction: ResidualEdgeRequest['direction'], bothShow: boolean): Line {
  if (bothShow) return direction === 'FORWARD' ? forward : backward
  return direction === 'FORWARD' ? alone : { ...alone, curve: turnedAround(alone.curve) }
}

/**
 * The original edge whose number is closest to a tap, no further than `reach` from its middle, or null.
 * On a phone the numbers are much smaller than a finger. A tap on a node is none for a number.
 */
export function nearestNumber({ nodes, edges }: BoardLayout, tap: Point, reach: number): number | null {
  const away = ({ x, y }: Point) => Math.hypot(x - tap.x, y - tap.y)
  if (nodes.some(node => away(node) <= NODE_RADIUS)) return null
  const near = edges.map(({ id, alone }) => ({ id, away: away(alone.label) })).filter(number => number.away <= reach)
  return near.toSorted((a, b) => a.away - b.away)[0]?.id ?? null
}

function cornersOf({ x, y }: Point, width: number, height: number): Point[] {
  return [{ x: x - width / 2, y: y - height / 2 }, { x: x + width / 2, y: y + height / 2 }]
}
