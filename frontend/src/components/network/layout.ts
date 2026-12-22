import type { Edge, Graph } from '@/api/generated/models'

export type NodeRole = 'source' | 'sink' | 'inner'

type Point = { x: number; y: number }

/** A node placed for drawing: its center in the layout's own units. */
export type PlacedNode = Point & { id: number; label: string; role: NodeRole }

/**
 * An edge drawn as a cubic curve from its source node through `controls` to its target node (a
 * straight line when the controls are a third and two thirds of the way along), with its capacity
 * label centered at `label`, a point on the curve.
 */
export type PlacedEdge = Edge & { controls: [Point, Point]; label: Point }

type Curve = { from: Point; controls: [Point, Point]; to: Point }

export type NetworkLayout = {
  nodes: PlacedNode[]
  edges: PlacedEdge[]
  width: number
  height: number
  nodeRadius: number
  labelSize: { width: number; height: number }
}

const COLUMN_GAP = 140
const ROW_GAP = 100
const NODE_RADIUS = 24
// Room around the outermost circles, so halos and strokes are never cut off.
const MARGIN = NODE_RADIUS + 12
// How far a curve keeps from the circles it passes, and how far a control point may move to get there.
const CLEARANCE = NODE_RADIUS + 8
const BEND_STEP = 15
const MAX_BEND = 20 * BEND_STEP
// A capacity label's pill, and room around each curve's midpoint for half of it plus a little air.
const LABEL_WIDTH = 26
const LABEL_HEIGHT = 22
const LABEL_ROOM = LABEL_HEIGHT / 2 + 5
// Edges that skip a column run this far outside the rows of nodes, then a lane further out each.
const OUTSIDE_GAP = 22
const LANE_GAP = 30
// How far along from each end an outside curve's controls sit (how gently it leaves and arrives),
// and how much closer they sit in each lane further out.
const OUTSIDE_REACH = COLUMN_GAP / 2
const OUTSIDE_REACH_STEP = 30
// Room beyond a curve for its stroke and arrowhead.
const CURVE_ROOM = 8
// Points along a curve, at which it is checked against nodes and measured.
const SAMPLES = Array.from({ length: 41 }, (_, step) => step / 40)

/**
 * Places a flow network in columns of two, like a textbook drawing. Generated problems are the path
 * S→2→…→T plus edges that skip ahead, so the nodes are taken in path order: S alone in the first
 * column, T alone in the last, and the nodes between them paired, the earlier one on top. Every
 * edge then points right, or straight down inside a column. Edges between neighboring columns run
 * among the nodes, bending around any in their way; edges that skip a column run above or below
 * them all. Each capacity label sits on its own edge, clear of nodes, other labels and other edges.
 */
export function layoutNetwork(graph: Graph): NetworkLayout {
  const inner = pathOrder(graph).filter(id => id !== graph.source && id !== graph.sink)
  const columns = [[graph.source]]
  for (let index = 0; index < inner.length; index += 2) columns.push(inner.slice(index, index + 2))
  columns.push([graph.sink])

  const tallest = Math.max(...columns.map(column => column.length))
  const placed = new Map<number, Point>()
  columns.forEach((column, columnIndex) => column.forEach((id, row) => {
    // A column shorter than the tallest is shifted down by half the rows it lacks, so it is centered.
    const centeredRow = row + (tallest - column.length) / 2
    placed.set(id, { x: MARGIN + columnIndex * COLUMN_GAP, y: MARGIN + centeredRow * ROW_GAP })
  }))

  const middleY = MARGIN + ((tallest - 1) * ROW_GAP) / 2
  const outside = curvesAroundOutside(graph, columns, placed)
  const curves = graph.edges.map(edge => {
    const around = outside.get(edge.id)
    if (around) return around
    const from = placed.get(edge.from)!
    const to = placed.get(edge.to)!
    const others = [...placed.entries()].filter(([id]) => id !== edge.from && id !== edge.to).map(([, point]) => point)
    return asCubic(from, controlAround(from, to, others, middleY), to)
  })
  const labels = placeLabels(curves, [...placed.values()])

  // Curves bent outward may reach past the margin: grow the drawing to hold them and their labels.
  const nodesHeight = 2 * MARGIN + (tallest - 1) * ROW_GAP
  const curveYs = curves.flatMap(curve => SAMPLES.map(t => pointOn(curve, t).y))
  const top = Math.min(0, ...curveYs.map(y => y - CURVE_ROOM), ...labels.map(label => label.y - LABEL_ROOM))
  const bottom = Math.max(nodesHeight, ...curveYs.map(y => y + CURVE_ROOM), ...labels.map(label => label.y + LABEL_ROOM))

  const shift = (point: Point) => round({ x: point.x, y: point.y - top })
  const nodes = graph.nodes.map(node => ({ id: node.id, label: node.label, role: roleOf(node.id, graph), ...shift(placed.get(node.id)!) }))
  const edges = graph.edges.map((edge, index) => ({
    ...edge,
    controls: [shift(curves[index].controls[0]), shift(curves[index].controls[1])] as [Point, Point],
    label: shift(labels[index]),
  }))
  return {
    nodes,
    edges,
    width: 2 * MARGIN + (columns.length - 1) * COLUMN_GAP,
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
function curvesAroundOutside(graph: Graph, columns: number[][], placed: Map<number, Point>): Map<number, Curve> {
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

    const distance = OUTSIDE_GAP + lane * LANE_GAP
    const peak = side === 'above' ? edgeOfRows.above - distance : edgeOfRows.below + distance
    const from = placed.get(edge.from)!
    const to = placed.get(edge.to)!
    // A cubic curve whose two controls are at height h passes (y0 + y1) / 8 + 3h / 4 at its middle.
    const height = ((peak - (from.y + to.y) / 8) * 4) / 3
    // Outer lanes leave and arrive more steeply, so curves sharing a node fan apart at once.
    const reach = Math.max(OUTSIDE_REACH - lane * OUTSIDE_REACH_STEP, OUTSIDE_REACH_STEP)
    curves.set(edge.id, { from, controls: [{ x: from.x + reach, y: height }, { x: to.x - reach, y: height }], to })
  }
  return curves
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
function controlAround(from: Point, to: Point, others: Point[], middleY: number): Point {
  const middle = { x: (from.x + to.x) / 2, y: (from.y + to.y) / 2 }
  const length = Math.hypot(to.x - from.x, to.y - from.y)
  let normal = { x: -(to.y - from.y) / length, y: (to.x - from.x) / length }
  const outward = middle.y <= middleY ? -1 : 1
  if (Math.sign(normal.y) !== outward && normal.y !== 0) normal = { x: -normal.x, y: -normal.y }

  for (let bend = 0; bend <= MAX_BEND; bend += BEND_STEP) {
    for (const side of bend === 0 ? [1] : [1, -1]) {
      const control = { x: middle.x + normal.x * bend * side, y: middle.y + normal.y * bend * side }
      if (others.every(point => clears(asCubic(from, control, to), point))) return control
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

/** The cubic curve that traces exactly the quadratic curve from → control → to. */
function asCubic(from: Point, control: Point, to: Point): Curve {
  const twoThirdsTo = (end: Point) => ({ x: end.x + (2 * (control.x - end.x)) / 3, y: end.y + (2 * (control.y - end.y)) / 3 })
  return { from, controls: [twoThirdsTo(from), twoThirdsTo(to)], to }
}

function pointOn({ from, controls: [first, second], to }: Curve, t: number): Point {
  const weights = [(1 - t) ** 3, 3 * (1 - t) ** 2 * t, 3 * (1 - t) * t ** 2, t ** 3]
  const points = [from, first, second, to]
  return {
    x: points.reduce((sum, point, index) => sum + weights[index] * point.x, 0),
    y: points.reduce((sum, point, index) => sum + weights[index] * point.y, 0),
  }
}

/** Whether a curve stays CLEARANCE away from a node's center along its whole length. */
function clears(curve: Curve, point: Point): boolean {
  return SAMPLES.every(t => {
    const { x, y } = pointOn(curve, t)
    return Math.hypot(x - point.x, y - point.y) >= CLEARANCE
  })
}

/** One decimal place is plenty for SVG and keeps the markup small. */
function round(point: Point): Point {
  return { x: Math.round(point.x * 10) / 10, y: Math.round(point.y * 10) / 10 }
}

function roleOf(id: number, graph: Graph): NodeRole {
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
