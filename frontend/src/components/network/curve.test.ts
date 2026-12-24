import { describe, expect, it } from 'vitest'
import { arrowhead, beside, curvePath, pointOn, straight, trimmed, turnedAround } from './curve'
import type { Curve, Point } from './curve'

// Pointing right, so its right-hand side is down (y grows downwards).
const flat = straight({ x: 0, y: 0 }, { x: 120, y: 0 })
// Leaves steeply, runs far outside and comes back, like an edge that skips columns.
const arch: Curve = { from: { x: 0, y: 0 }, controls: [{ x: 60, y: -150 }, { x: 240, y: -150 }], to: { x: 300, y: 0 } }

const along = (curve: Curve) => Array.from({ length: 401 }, (_, step) => pointOn(curve, step / 400))
const distance = (a: Point, b: Point) => Math.hypot(a.x - b.x, a.y - b.y)
const distanceTo = (curve: Curve, point: Point) => Math.min(...along(curve).map(other => distance(point, other)))

describe('beside', () => {
  it('bows a line to its right-hand side and keeps its ends', () => {
    const side = beside(flat, 12)

    expect(pointOn(side, 0.5)).toEqual({ x: 60, y: 12 })
    expect([side.from, side.to]).toEqual([flat.from, flat.to])
  })

  it('runs a line parallel to a curve when its ends move as far as its middle', () => {
    for (const point of along(beside(arch, 7, 7))) {
      expect(distanceTo(arch, point)).toBeGreaterThan(6)
      expect(distanceTo(arch, point)).toBeLessThan(8)
    }
  })

  it('puts the two directions of an edge on opposite sides', () => {
    const there = pointOn(beside(arch, 7, 7), 0.5)
    const back = pointOn(beside(turnedAround(arch), 7, 7), 0.5)

    expect(there.y).toBeCloseTo(pointOn(arch, 0.5).y + 7, 5)
    expect(back.y).toBeCloseTo(pointOn(arch, 0.5).y - 7, 5)
  })
})

describe('trimmed', () => {
  it('leaves the part of a line outside a circle at each end', () => {
    const part = trimmed(arch, { center: arch.from, radius: 30 }, { center: arch.to, radius: 20 })

    expect(distance(part.from, arch.from)).toBeCloseTo(30, 1)
    expect(distance(part.to, arch.to)).toBeCloseTo(20, 1)
    for (const t of [0, 0.25, 0.5, 0.75, 1]) expect(distanceTo(arch, pointOn(part, t))).toBeLessThan(0.6)
  })

  it('keeps the whole line when the circles have no size', () => {
    expect(trimmed(flat, { center: flat.from, radius: 0 }, { center: flat.to, radius: 0 })).toEqual(flat)
  })
})

describe('drawing a curve', () => {
  it('writes it as an SVG path, and an arrowhead whose tip is its end', () => {
    expect(curvePath(flat)).toBe('M0 0 C40 0 80 0 120 0')
    expect(arrowhead(flat)).toBe('120,0 110,5 110,-5')
    expect(arrowhead(turnedAround(flat))).toBe('0,0 10,-5 10,5')
  })
})
