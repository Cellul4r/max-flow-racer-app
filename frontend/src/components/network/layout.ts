import type { Edge, Graph } from '@/api/generated/models'
import { asCubic, pointOn, round } from './curve'
import type { Curve, Point } from './curve'

export type NodeRole = 'source' | 'sink' | 'inner'

/** Which way a drawing runs from S to T. */
export type Direction = 'right' | 'down'

/** A node placed for drawing: its center in the layout's own units. */
export type PlacedNode = Point & { id: number; label: string; role: NodeRole }

/**
 * An edge drawn as a cubic curve from its source node through `controls` to its target node (a
 * straight line when the controls are a third and two thirds of the way along), with its capacity
 * label centered at `label`, a point on the curve.
 */
export type PlacedEdge = Edge & { controls: [Point, Point]; label: Point }

export type NetworkLayout = {
  nodes: PlacedNode[]
  edges: PlacedEdge[]
  width: number
  height: number
  nodeRadius: number
  labelSize: { width: number; height: number }
}

/** The distances in a drawing, along the way from S to T and across it. */
export type Spacing = {
  /** From one column to the next, and between the two nodes of a column. */
  along: number
  across: number
  /** Edges that skip a column run this far outside the rows of nodes, then a lane further out each. */
  outside: number
  lane: number
  /** How far along from each end an outside curve's controls sit (how gently it leaves and arrives), and how much closer in each lane further out. */
  reach: number
  reachStep: number
  leastReach: number
  /** How far an outside curve keeps from the center of every node it passes. */
  clearance: number
}

export const NODE_RADIUS = 24
/** The read-only pictures: one line per edge. */
const PICTURE: Spacing = { along: 140, across: 100, outside: 22, lane: 30, reach: 70, reachStep: 30, leastReach: 30, clearance: NODE_RADIUS }
// Room around the outermost circles, so halos and strokes are never cut off.
const MARGIN = NODE_RADIUS + 12
// Curves among the nodes keep this much further from them than outside curves, and how far a control point may move to get there.
const EXTRA_CLEARANCE = 8
const BEND_STEP = 15
const MAX_BEND = 20 * BEND_STEP
// A capacity label's pill, and room around each curve's midpoint for half of it plus a little air.
const LABEL_WIDTH = 26
const LABEL_HEIGHT = 22
const LABEL_ROOM = LABEL_HEIGHT / 2 + 5
// Room beyond a curve for its stroke and arrowhead.
const CURVE_ROOM = 8
// Points along a curve, at which it is checked against nodes and measured.
const SAMPLES = Array.from({ length: 41 }, (_, step) => step / 40)

export type Placement = {
  /** Each node's center, by ID. */
  centers: Map<number, Point>
  /** Each edge's line from center to center, by ID, and whether it runs outside the rows of nodes. */
  lines: Map<number, { curve: Curve; outside: boolean }>
}

/**
 * Places a flow network in columns of two, like a textbook drawing. Generated problems are the path
 * S→2→…→T plus edges that skip ahead, so the nodes are taken in path order: S alone in the first
 * column, T alone in the last, and the nodes between them paired, the earlier one on top. Every
 * edge then points right, or straight down inside a column. Edges between neighboring columns run
 * among the nodes, bending around any in their way; edges that skip a column run above or below
 * them all. From top to bottom it is the same drawing turned a quarter: the columns become rows,
 * with the earlier node of a pair on the left.
 */
export function placeNetwork(graph: Graph, spacing: Spacing, direction: Direction): Placement {
  const inner = pathOrder(graph).filter(id => id !== graph.source && id !== graph.sink)
  const columns = [[graph.source]]
  for (let index = 0; index < inner.length; index += 2) columns.push(inner.slice(index, index + 2))
  columns.push([graph.sink])

  const tallest = Math.max(...columns.map(column => column.length))
  const placed = new Map<number, Point>()
  columns.forEach((column, columnIndex) => column.forEach((id, row) => {
    // A column shorter than the tallest is shifted down by half the rows it lacks, so it is centered.
    const centeredRow = row + (tallest - column.length) / 2
    placed.set(id, { x: MARGIN + columnIndex * spacing.along, y: MARGIN + centeredRow * spacing.across })
  }))

  const middleY = MARGIN + ((tallest - 1) * spacing.across) / 2
  const outside = curvesAroundOutside(graph, columns, placed, spacing)
  const lines = new Map(graph.edges.map(edge => {
    const around = outside.get(edge.id)
    if (around) return [edge.id, { curve: around, outside: true }]
    const from = placed.get(edge.from)!
    const to = placed.get(edge.to)!
    const others = othersThan(edge, placed)
    return [edge.id, { curve: asCubic(from, controlAround(from, to, others, middleY, spacing.clearance + EXTRA_CLEARANCE), to), outside: false }]
  }))
  if (direction === 'right') return { centers: placed, lines }
  return {
    centers: new Map([...placed].map(([id, center]) => [id, turned(center)])),
    lines: new Map([...lines].map(([id, { curve, outside }]) => [id, {
      curve: { from: turned(curve.from), controls: [turned(curve.controls[0]), turned(curve.controls[1])], to: turned(curve.to) }, outside,
    }])),
  }
}

/** From left to right becomes from top to bottom, and from top to bottom becomes from left to right. */
function turned({ x, y }: Point): Point {
  return { x: y, y: x }
}

function othersThan(edge: Edge, placed: Map<number, Point>): Point[] {
  return [...placed].filter(([id]) => id !== edge.from && id !== edge.to).map(([, point]) => point)
}

/**
 * The read-only picture of a network, from left to right. Each capacity label sits on its own edge,
 * clear of nodes, other labels and other edges.
 */
export function layoutNetwork(graph: Graph): NetworkLayout {
  const { centers, lines } = placeNetwork(graph, PICTURE, 'right')
  const placed = [...centers.values()]
  const curves = graph.edges.map(edge => lines.get(edge.id)!.curve)
  const labels = placeLabels(curves, placed)

  // Curves bent outward may reach past the margin: grow the drawing to hold them and their labels.
  const nodesWidth = Math.max(...placed.map(point => point.x)) + MARGIN
  const nodesHeight = Math.max(...placed.map(point => point.y)) + MARGIN
  const curveYs = curves.flatMap(curve => SAMPLES.map(t => pointOn(curve, t).y))
  const top = Math.min(0, ...curveYs.map(y => y - CURVE_ROOM), ...labels.map(label => label.y - LABEL_ROOM))
  const bottom = Math.max(nodesHeight, ...curveYs.map(y => y + CURVE_ROOM), ...labels.map(label => label.y + LABEL_ROOM))

  const shift = (point: Point) => round({ x: point.x, y: point.y - top })
  const nodes = graph.nodes.map(node => ({ id: node.id, label: node.label, role: roleOf(node.id, graph), ...shift(centers.get(node.id)!) }))
  const edges = graph.edges.map((edge, index) => ({
    ...edge,
    controls: [shift(curves[index].controls[0]), shift(curves[index].controls[1])] as [Point, Point],
    label: shift(labels[index]),
  }))
  return {
    nodes,
    edges,
    width: nodesWidth,
    height: round({ x: 0, y: bottom - top }).y,
    nodeRadius: NODE_RADIUS,
    labelSize: { width: LABEL_WIDTH, height: LABEL_HEIGHT },
  }
}

type Side = 'above' | 'below'
type Row = 'top' | 'bottom' | 'single'

/**
 * Curves for the edges that skip a column. Each one leaves the rows of nodes and runs above or below
 * them, where nothing else is drawn, so the space between the nodes keeps only short edges. An edge
 * goes out on the side of the row it starts in, or of the row it ends in when it starts at a single
 * node, or on the less used side when both its nodes are single. Shorter edges run nearest the nodes,
 * and an edge that spans columns another edge on its side already spans runs a lane further out.
 */
function curvesAroundOutside(graph: Graph, columns: number[][], placed: Map<number, Point>, spacing: Spacing): Map<number, Curve> {
  const columnOf = new Map<number, number>()
  const rowOf = new Map<number, Row>()
  columns.forEach((column, index) => column.forEach((id, row) => {
    columnOf.set(id, index)
    rowOf.set(id, column.length === 1 ? 'single' : row === 0 ? 'top' : 'bottom')
  }))
  const span = (edge: Edge) => columnOf.get(edge.to)! - columnOf.get(edge.from)!
  const skipping = graph.edges
    .filter(edge => span(edge) >= 2)
    .toSorted((a, b) => span(a) - span(b) || columnOf.get(a.from)! - columnOf.get(b.from)! || a.id - b.id)

  const ys = [...placed.values()].map(point => point.y)
  const edgeOfRows = { above: Math.min(...ys) - NODE_RADIUS, below: Math.max(...ys) + NODE_RADIUS }
  const lanes: Record<Side, [number, number][][]> = { above: [], below: [] }
  const curves = new Map<number, Curve>()
  for (const edge of skipping) {
    const side = sideFor(rowOf.get(edge.from)!, rowOf.get(edge.to)!, lanes)
    const columnsSpanned: [number, number] = [columnOf.get(edge.from)!, columnOf.get(edge.to)!]
    let lane = lanes[side].findIndex(taken => taken.every(([start, end]) => end <= columnsSpanned[0] || columnsSpanned[1] <= start))
    if (lane === -1) lane = lanes[side].push([]) - 1
    lanes[side][lane].push(columnsSpanned)

    const from = placed.get(edge.from)!
    const to = placed.get(edge.to)!
    // Outer lanes leave and arrive more steeply, so curves sharing a node fan apart at once.
    const reach = Math.max(spacing.reach - lane * spacing.reachStep, spacing.leastReach)
    const around = (push: number, slide: number): Curve => {
      const distance = spacing.outside + lane * spacing.lane + push
      const peak = side === 'above' ? edgeOfRows.above - distance : edgeOfRows.below + distance
      // A cubic curve whose two controls are at height h passes (y0 + y1) / 8 + 3h / 4 at its middle.
      const height = ((peak - (from.y + to.y) / 8) * 4) / 3
      return { from, controls: [{ x: from.x + reach + slide, y: height }, { x: to.x - reach - slide, y: height }], to }
    }
    curves.set(edge.id, firstClear(around, othersThan(edge, placed), spacing.clearance))
  }
  return curves
}

// How an outside curve gets out of a node's way: further out, and with its bends moved along.
const PUSHES = Array.from({ length: 11 }, (_, step) => step * 4)
const SLIDES = [0, -10, -20, 15, 30, 45, 60]

/** The curve that moves least and keeps clear of these nodes; the unmoved one if none does. */
function firstClear(around: (push: number, slide: number) => Curve, nodes: Point[], clearance: number): Curve {
  for (const push of PUSHES) {
    for (const slide of SLIDES) {
      const curve = around(push, slide)
      if (clears(curve, nodes, clearance)) return curve
    }
  }
  return around(0, 0)
}

function sideFor(from: Row, to: Row, lanes: Record<Side, [number, number][][]>): Side {
  for (const row of [from, to]) {
    if (row === 'top') return 'above'
    if (row === 'bottom') return 'below'
  }
  const count = (side: Side) => lanes[side].flat().length
  return count('below') < count('above') ? 'below' : 'above'
}

/**
 * The control point for an edge: the midpoint (a straight line) when nothing is in the way,
 * otherwise pushed sideways in steps until the curve clears every other node. An edge in the upper
 * half tries bending up first and one in the lower half down, so curves leave the drawing's middle.
 */
function controlAround(from: Point, to: Point, others: Point[], middleY: number, clearance: number): Point {
  const middle = { x: (from.x + to.x) / 2, y: (from.y + to.y) / 2 }
  const length = Math.hypot(to.x - from.x, to.y - from.y)
  let normal = { x: -(to.y - from.y) / length, y: (to.x - from.x) / length }
  const outward = middle.y <= middleY ? -1 : 1
  if (Math.sign(normal.y) !== outward && normal.y !== 0) normal = { x: -normal.x, y: -normal.y }

  for (let bend = 0; bend <= MAX_BEND; bend += BEND_STEP) {
    for (const side of bend === 0 ? [1] : [1, -1]) {
      const control = { x: middle.x + normal.x * bend * side, y: middle.y + normal.y * bend * side }
      if (clears(asCubic(from, control, to), others, clearance)) return control
    }
  }
  return middle
}

// Where along its curve a label may sit, in the order tried: the middle first, then outward.
const LABEL_SPOTS = [0.5, 0.45, 0.55, 0.4, 0.6, 0.35, 0.65, 0.3, 0.7, 0.25, 0.75, 0.2, 0.8, 0.15, 0.85]
// Points close enough together along a curve that no line slips between them under a label.
const FINE_SAMPLES = Array.from({ length: 161 }, (_, step) => step / 160)

/**
 * A spot on each curve for its capacity label, one edge at a time: the curve's middle if that is
 * clear of the labels already placed, of every node and of every other edge's line, otherwise the
 * first clear spot further along. A label on another edge's line would read as that edge's.
 */
function placeLabels(curves: Curve[], nodes: Point[]): Point[] {
  const lines = curves.map(curve => FINE_SAMPLES.map(t => pointOn(curve, t)))
  const placed: Point[] = []
  curves.forEach((curve, index) => {
    const spots = LABEL_SPOTS.map(t => pointOn(curve, t))
    const clear = spots.find(spot =>
      placed.every(other => Math.abs(spot.x - other.x) >= LABEL_WIDTH || Math.abs(spot.y - other.y) >= LABEL_HEIGHT)
      && nodes.every(node => boxClearsCircle(spot, node))
      && lines.every((line, other) => other === index || line.every(point => !boxCovers(spot, point))))
    placed.push(clear ?? spots[0])
  })
  return placed
}

function boxCovers(center: Point, point: Point): boolean {
  return Math.abs(point.x - center.x) < LABEL_WIDTH / 2 + 1 && Math.abs(point.y - center.y) < LABEL_HEIGHT / 2 + 1
}

function boxClearsCircle(center: Point, node: Point): boolean {
  const dx = Math.max(Math.abs(center.x - node.x) - LABEL_WIDTH / 2, 0)
  const dy = Math.max(Math.abs(center.y - node.y) - LABEL_HEIGHT / 2, 0)
  return Math.hypot(dx, dy) > NODE_RADIUS
}

/** Whether a curve stays `clearance` away from the center of each of these nodes along its whole length. */
function clears(curve: Curve, nodes: Point[], clearance: number): boolean {
  return SAMPLES.every(t => {
    const { x, y } = pointOn(curve, t)
    return nodes.every(node => Math.hypot(x - node.x, y - node.y) >= clearance)
  })
}

export function roleOf(id: number, graph: Graph): NodeRole {
  return id === graph.source ? 'source' : id === graph.sink ? 'sink' : 'inner'
}

/**
 * The nodes in topological order, the lower id first when several are ready, so the result never
 * depends on the order the API lists them in. Nodes caught in a cycle (which the generator never
 * makes) follow at the end by id, so every node is still placed.
 */
function pathOrder(graph: Graph): number[] {
  const incoming = new Map(graph.nodes.map(node => [node.id, 0]))
  for (const edge of graph.edges) incoming.set(edge.to, incoming.get(edge.to)! + 1)

  const order: number[] = []
  const ready = graph.nodes.filter(node => incoming.get(node.id) === 0).map(node => node.id)
  while (ready.length > 0) {
    ready.sort((a, b) => a - b)
    const id = ready.shift()!
    order.push(id)
    for (const edge of graph.edges.filter(candidate => candidate.from === id)) {
      incoming.set(edge.to, incoming.get(edge.to)! - 1)
      if (incoming.get(edge.to) === 0) ready.push(edge.to)
    }
  }
  const left = graph.nodes.map(node => node.id).filter(id => !order.includes(id)).toSorted((a, b) => a - b)
  return [...order, ...left]
}
