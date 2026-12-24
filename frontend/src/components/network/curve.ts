export type Point = { x: number; y: number }

/** A cubic curve from one point to another, pulled towards its two controls on the way. */
export type Curve = { from: Point; controls: [Point, Point]; to: Point }

const mix = (a: Point, b: Point, t: number): Point => ({ x: a.x + (b.x - a.x) * t, y: a.y + (b.y - a.y) * t })

/** A straight line: its controls are a third and two thirds of the way along. */
export function straight(from: Point, to: Point): Curve {
  return asCubic(from, mix(from, to, 0.5), to)
}

/** The cubic curve that traces exactly the quadratic curve from → control → to. */
export function asCubic(from: Point, control: Point, to: Point): Curve {
  const twoThirdsTo = (end: Point) => ({ x: end.x + (2 * (control.x - end.x)) / 3, y: end.y + (2 * (control.y - end.y)) / 3 })
  return { from, controls: [twoThirdsTo(from), twoThirdsTo(to)], to }
}

/** The point at t along a curve, from 0 at its start to 1 at its end. */
export function pointOn({ from, controls: [first, second], to }: Curve, t: number): Point {
  const [a, b, c, d] = [(1 - t) ** 3, 3 * (1 - t) ** 2 * t, 3 * (1 - t) * t ** 2, t ** 3]
  return { x: a * from.x + b * first.x + c * second.x + d * to.x, y: a * from.y + b * first.y + c * second.y + d * to.y }
}

/** Evenly spread points along a curve, both its ends included. */
export function pointsAlong(curve: Curve, count = 33): Point[] {
  return Array.from({ length: count }, (_, step) => pointOn(curve, step / (count - 1)))
}

export type Bounds = { left: number; top: number; right: number; bottom: number }

/** The smallest box that holds these points. */
export function boundsOf(points: Point[]): Bounds {
  const bounds = { left: Infinity, top: Infinity, right: -Infinity, bottom: -Infinity }
  for (const { x, y } of points) {
    bounds.left = Math.min(bounds.left, x)
    bounds.top = Math.min(bounds.top, y)
    bounds.right = Math.max(bounds.right, x)
    bounds.bottom = Math.max(bounds.bottom, y)
  }
  return bounds
}

/** The same line in the other direction. */
export function turnedAround({ from, controls: [first, second], to }: Curve): Curve {
  return { from: to, controls: [second, first], to: from }
}

/**
 * The line that runs to the right-hand side of a curve, seen in its direction: `middle` away from it
 * halfway, and `ends` away where it starts and ends. The same distance for both makes it parallel.
 */
export function beside({ from, controls: [first, second], to }: Curve, middle: number, ends = 0): Curve {
  const [leaving, crossing, arriving] = [rightOf(from, first), rightOf(first, second), rightOf(second, to)]
  // The middle of a cubic curve moves by a quarter of what its ends move, as far as they move the
  // same way, and by three quarters of what its controls move.
  const sameWay = (dot(leaving, crossing) + dot(arriving, crossing)) / 2
  const reach = (4 * middle - ends * sameWay) / 3
  return {
    from: moved(from, leaving, ends),
    controls: [moved(first, corner(leaving, crossing), reach), moved(second, corner(crossing, arriving), reach)],
    to: moved(to, arriving, ends),
  }
}

function moved(point: Point, direction: Point, by: number): Point {
  return { x: point.x + direction.x * by, y: point.y + direction.y * by }
}

/** The direction to the right-hand side of a step from one point to another (y grows downwards). */
function rightOf(from: Point, to: Point): Point {
  const { x, y } = unit(from, to)
  return { x: -y, y: x }
}

/** Where the corner between two lines goes when both move 1 to their side. */
function corner(a: Point, b: Point): Point {
  const shared = 1 + dot(a, b)
  return { x: (a.x + b.x) / shared, y: (a.y + b.y) / shared }
}

const dot = (a: Point, b: Point) => a.x * b.x + a.y * b.y

type Circle = { center: Point; radius: number }

/** The part of a line that is outside a circle where it starts and one where it ends. */
export function trimmed(curve: Curve, start: Circle, end: Circle): Curve {
  const first = leaves(curve, start)
  const last = 1 - leaves(turnedAround(curve), end)
  return {
    from: blend(curve, first, first, first),
    controls: [blend(curve, first, first, last), blend(curve, first, last, last)],
    to: blend(curve, last, last, last),
  }
}

/** How far along a line, from 0 to 0.5, it leaves the circle it starts in. */
function leaves(curve: Curve, { center, radius }: Circle): number {
  let [inside, outside] = [0, radius > 0 ? 0.5 : 0]
  for (let halving = 0; halving < 20; halving++) {
    const t = (inside + outside) / 2
    const { x, y } = pointOn(curve, t)
    if (Math.hypot(x - center.x, y - center.y) < radius) inside = t
    else outside = t
  }
  return outside
}

/** De Casteljau's construction with its own t in each round, which gives the ends and controls of any part of a curve. */
function blend({ from, controls, to }: Curve, ...ts: [number, number, number]): Point {
  return ts.reduce<Point[]>((points, t) => points.slice(1).map((point, index) => mix(points[index], point, t)), [from, ...controls, to])[0]
}

/** The curve as an SVG path. */
export function curvePath({ from, controls: [first, second], to }: Curve): string {
  return `M${pair(from, ' ')} C${pair(first, ' ')} ${pair(second, ' ')} ${pair(to, ' ')}`
}

const ARROW_LENGTH = 10
const ARROW_HALF_WIDTH = 5

/** The corners of an SVG polygon: an arrowhead whose tip is the curve's end, pointing the way the curve arrives. */
export function arrowhead({ controls: [, second], to: tip }: Curve): string {
  const into = unit(second, tip)
  const base = { x: tip.x - into.x * ARROW_LENGTH, y: tip.y - into.y * ARROW_LENGTH }
  const side = { x: -into.y * ARROW_HALF_WIDTH, y: into.x * ARROW_HALF_WIDTH }
  return [tip, { x: base.x + side.x, y: base.y + side.y }, { x: base.x - side.x, y: base.y - side.y }]
    .map(point => pair(point, ',')).join(' ')
}

/** The direction from one point to another, as a step of length 1. */
export function unit(from: Point, to: Point): Point {
  const length = Math.hypot(to.x - from.x, to.y - from.y)
  return { x: (to.x - from.x) / length, y: (to.y - from.y) / length }
}

/** One decimal place is plenty for SVG and keeps the markup small. */
export function round({ x, y }: Point): Point {
  return { x: Math.round(x * 10) / 10, y: Math.round(y * 10) / 10 }
}

function pair(point: Point, separator: string): string {
  const { x, y } = round(point)
  return `${x}${separator}${y}`
}
