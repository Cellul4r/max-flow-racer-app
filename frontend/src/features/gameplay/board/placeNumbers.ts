import { boundsOf, pointOn, pointsAlong } from '@/components/network/curve'
import type { Bounds, Curve, Point } from '@/components/network/curve'

/** A line that needs a place for its number. An edge drawn `alone` is never shown with its own two directions. */
export type NumberedLine = { edge: number; alone: boolean; curve: Curve }

type Box = { width: number; height: number }
type Spot = { point: Point; cost: number }
type Slot = { line: NumberedLine; spots: Spot[]; spot: Spot }
/** A line as points. More of them would only find lines that clip a number's corner, not make the drawing clearer. */
type Traced = { line: NumberedLine; points: Point[]; bounds: Bounds }

// Where along its line a number may sit.
const PLACES = Array.from({ length: 41 }, (_, step) => 0.1 + step * 0.02)
// Room between two numbers, and between a number and a node or a line.
const AIR = 1
// Room between a number and the tip of its line's arrow.
const TIP_AIR = 6
// How bad a place is. A number on another number is never worth it; the rest is weighed against each other.
const COST = { onNumber: 400, onArrow: 40, onTapArea: 25, onLine: 14, onOtherDirection: 3, onLineSeldomShown: 3, perPoint: 0.5, offMiddle: 8 }

/**
 * A place on each line for the middle of its number: near the middle of the line, never on a node or
 * on another number that can show at the same time, and on another line only when the network is too
 * crowded to avoid it.
 */
export function placeNumbers(lines: NumberedLine[], nodes: Point[], radius: { node: number; tapArea: number }, size: Box): Point[] {
  const traced = lines.map(line => {
    const points = pointsAlong(line.curve)
    return { line, points, bounds: boundsOf(points) }
  })
  const slots = lines.map(line => {
    const spots = spotsOn(line, traced.filter(other => shownTogether(line, other.line)), nodes, radius, size)
    return { line, spots, spot: spots.reduce((best, spot) => spot.cost < best.cost ? spot : best) }
  })
  // The lines with the fewest free places choose first.
  const order = slots.toSorted((a, b) => a.spots.length - b.spots.length)
  settle(order, size)
  for (let round = 0; round < 3; round++) {
    const clashes = clashesIn(order, size)
    if (clashes.length === 0) break
    for (const [a, b] of clashes) moveTogether(a, b, order, size)
    settle(order, size)
  }
  return slots.map(({ spot }) => spot.point)
}

/** The places on a line that are free of nodes, each with what is bad about it. */
function spotsOn(line: NumberedLine, others: Traced[], nodes: Point[], radius: { node: number; tapArea: number }, size: Box): Spot[] {
  const spots = PLACES.map(t => {
    const point = pointOn(line.curve, t)
    const gap = Math.min(...nodes.map(node => distanceFromBox(point, node, size)))
    let cost = Math.abs(t - 0.5) * COST.offMiddle
    if (gap < radius.tapArea) cost += COST.onTapArea
    if (covers(point, line.curve.to, size, TIP_AIR)) cost += COST.onArrow
    for (const other of others) {
      if (!reaches(point, other.bounds, size)) continue
      const covered = other.points.filter(on => covers(point, on, size, AIR)).length
      if (covered > 0) cost += costOf(line, other.line) + covered * COST.perPoint
    }
    return { point, cost, free: gap > radius.node + AIR }
  })
  const free = spots.filter(spot => spot.free)
  return free.length > 0 ? free : spots
}

function costOf(line: NumberedLine, other: NumberedLine): number {
  if (line.edge === other.edge) return COST.onOtherDirection
  return line.alone === other.alone ? COST.onLine : COST.onLineSeldomShown
}

/** Moves one number at a time to its best place among the others, until none moves any more. */
function settle(slots: Slot[], size: Box) {
  for (let round = 0; round < 6; round++) {
    let moved = false
    for (const slot of slots) {
      const best = cheapest(slot.spots, spot => spot.cost + clashCost(slot, spot.point, slots, size))
      if (best !== slot.spot) moved = true
      slot.spot = best
    }
    if (!moved) return
  }
}

/** Moves two numbers that cover each other at the same time, when neither finds a place alone. */
function moveTogether(a: Slot, b: Slot, slots: Slot[], size: Box) {
  const others = slots.filter(slot => slot !== a && slot !== b)
  const withCosts = (slot: Slot) => slot.spots.map(spot => ({ spot, cost: spot.cost + clashCost(slot, spot.point, others, size) }))
  const [placesOfA, placesOfB] = [withCosts(a), withCosts(b)]
  const pairs = placesOfA.flatMap(first => placesOfB
    .filter(second => !overlap(first.spot.point, second.spot.point, size))
    .map(second => ({ first: first.spot, second: second.spot, cost: first.cost + second.cost })))
  if (pairs.length === 0) return
  const best = cheapest(pairs, pair => pair.cost)
  a.spot = best.first
  b.spot = best.second
}

function clashesIn(slots: Slot[], size: Box): [Slot, Slot][] {
  return slots.flatMap((a, index) => slots.slice(index + 1)
    .filter(b => shownTogether(a.line, b.line) && overlap(a.spot.point, b.spot.point, size))
    .map((b): [Slot, Slot] => [a, b]))
}

function clashCost(slot: Slot, point: Point, slots: Slot[], size: Box): number {
  let cost = 0
  for (const other of slots) {
    if (shownTogether(slot.line, other.line) && overlap(point, other.spot.point, size)) cost += COST.onNumber
  }
  return cost
}

/** Whether two different lines can be on the board at the same time. */
function shownTogether(a: NumberedLine, b: NumberedLine): boolean {
  return a !== b && (a.edge !== b.edge || (!a.alone && !b.alone))
}

function cheapest<T>(options: T[], costOf: (option: T) => number): T {
  let [best, least] = [options[0], Infinity]
  for (const option of options) {
    const cost = costOf(option)
    if (cost < least) [best, least] = [option, cost]
  }
  return best
}

function overlap(a: Point, b: Point, { width, height }: Box): boolean {
  return Math.abs(a.x - b.x) < width + AIR && Math.abs(a.y - b.y) < height + AIR
}

function covers(center: Point, point: Point, { width, height }: Box, air: number): boolean {
  return Math.abs(center.x - point.x) < width / 2 + air && Math.abs(center.y - point.y) < height / 2 + air
}

/** Whether a number at this place touches the box around a line at all, which is quicker than asking every point. */
function reaches({ x, y }: Point, { left, top, right, bottom }: Bounds, { width, height }: Box): boolean {
  const [aside, above] = [width / 2 + AIR, height / 2 + AIR]
  return x + aside > left && x - aside < right && y + above > top && y - above < bottom
}

/** How far a point is from the nearest edge of a box around a center; 0 inside it. */
function distanceFromBox(center: Point, point: Point, { width, height }: Box): number {
  return Math.hypot(Math.max(Math.abs(center.x - point.x) - width / 2, 0), Math.max(Math.abs(center.y - point.y) - height / 2, 0))
}
