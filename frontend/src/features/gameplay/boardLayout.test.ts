import { describe, expect, it } from 'vitest'
import type { Graph } from '@/api/generated/models'
import { pointOn } from '@/components/network/curve'
import type { Curve, Point } from '@/components/network/curve'
import { NODE_RADIUS } from '@/components/network/layout'
import { easyGraph, graphFrom, hardGraph, shapes } from '@/test/networks'
import { layoutBoard, lineFor, nearestNumber, NUMBER } from './boardLayout'
import type { BoardLayout } from './boardLayout'

const every = (step: number, graphs: Iterable<Graph>) => [...graphs].filter((_, index) => index % step === 0)
/** The tightest fit: 2, 4, 5 and 6 all lead to 7, so five edges and their numbers share the room above it. */
const tightest = graphFrom(9, [
  [1, 2, 5], [2, 3, 5], [3, 4, 1], [4, 5, 8], [5, 6, 3], [6, 7, 16], [7, 8, 6], [8, 9, 17],
  [1, 3, 5], [2, 9, 5], [3, 9, 5], [1, 4, 3], [2, 7, 10], [4, 7, 16], [5, 7, 10],
])
/** All Easy shapes, an even sample of the others and the tightest one: enough to notice a broken rule, quick enough to run every time. */
const networks = [...shapes('easy'), ...every(50, shapes('medium')), ...every(500, shapes('hard')), tightest]
const directions = ['down', 'right'] as const

const distance = (a: Point, b: Point) => Math.hypot(a.x - b.x, a.y - b.y)
const samples = (curve: Curve, count = 40) => Array.from({ length: count + 1 }, (_, step) => pointOn(curve, step / count))
const describeEdges = (graph: Graph) => graph.edges.map(edge => `${edge.from}->${edge.to}`).join(' ')
const linesOf = (layout: BoardLayout) => layout.edges.flatMap(({ id, alone, forward, backward }) =>
  Object.entries({ alone, forward, backward }).map(([way, line]) => ({ id, way, ...line })))

/** The numbers that the line of another edge runs through; clipping a corner doesn't count. */
const crossed = (lines: { id: number; curve: Curve; label: Point }[]) => lines.filter(({ id, label }) => lines.some(other =>
  other.id !== id && samples(other.curve, 120).some(({ x, y }) =>
    Math.min(NUMBER.width / 2 - Math.abs(x - label.x), NUMBER.height / 2 - Math.abs(y - label.y)) > 4)))

/** How far the nearest point of a number's box is from a node's center. */
function fromBox(number: Point, node: Point) {
  return Math.hypot(
    Math.max(Math.abs(number.x - node.x) - NUMBER.width / 2, 0),
    Math.max(Math.abs(number.y - node.y) - NUMBER.height / 2, 0),
  )
}

describe.each(directions)('layoutBoard, %s', direction => {
  const drawn = networks.map(graph => ({ graph, name: describeEdges(graph), layout: layoutBoard(graph, direction) }))

  it('never lets a number cover a node, or a number of another edge, whichever edges are showing', () => {
    for (const { name, layout } of drawn) {
      const lines = linesOf(layout)
      for (const [index, line] of lines.entries()) {
        for (const node of layout.nodes) expect(fromBox(line.label, node), `${name}: ${line.id} ${line.way} on ${node.label}`).toBeGreaterThan(NODE_RADIUS)
        for (const other of lines.slice(index + 1)) {
          // An edge alone is never shown together with its own two directions.
          if (line.id === other.id && (line.way === 'alone' || other.way === 'alone')) continue
          const apart = Math.abs(line.label.x - other.label.x) >= NUMBER.width || Math.abs(line.label.y - other.label.y) >= NUMBER.height
          expect(apart, `${name}: ${line.id} ${line.way} on ${other.id} ${other.way}`).toBe(true)
        }
      }
    }
  })

  it('puts no number on the line of another edge while every edge shows one direction', () => {
    for (const { name, layout } of drawn) expect(crossed(linesOf(layout).filter(({ way }) => way === 'alone')).map(({ id }) => id), name).toEqual([])
  })

  it('keeps every line clear of the nodes it passes, and starts and ends it just outside its own', () => {
    for (const { graph, name, layout } of drawn) {
      const node = new Map(layout.nodes.map(placed => [placed.id, placed]))
      for (const line of linesOf(layout)) {
        const edge = graph.edges.find(({ id }) => id === line.id)!
        const [start, end] = line.way === 'backward' ? [edge.to, edge.from] : [edge.from, edge.to]
        expect(distance(line.curve.from, node.get(start)!), `${name}: ${line.id} ${line.way}`).toBeCloseTo(NODE_RADIUS + 7, 0)
        expect(distance(line.curve.to, node.get(end)!), `${name}: ${line.id} ${line.way}`).toBeCloseTo(NODE_RADIUS + 7, 0)
        for (const other of layout.nodes.filter(({ id }) => id !== start && id !== end)) {
          const nearest = Math.min(...samples(line.curve).map(point => distance(point, other)))
          expect(nearest, `${name}: ${line.id} ${line.way} near ${other.label}`).toBeGreaterThan(NODE_RADIUS + 4)
        }
      }
    }
  })

  it('runs the two directions of an edge side by side, each with its number on its own line', () => {
    for (const { name, layout } of drawn) {
      for (const { id, alone, forward, backward } of layout.edges) {
        const [there, back] = [samples(forward.curve), samples(backward.curve)]
        for (const point of there.slice(8, -8)) {
          expect(Math.min(...back.map(other => distance(point, other))), `${name}: ${id}`).toBeGreaterThan(10)
        }
        for (const { curve, label } of [alone, forward, backward]) {
          expect(Math.min(...samples(curve, 400).map(point => distance(point, label))), `${name}: ${id}`).toBeLessThan(1)
        }
      }
    }
  })

  it('holds every line and number, with nothing sticking out', () => {
    for (const { name, layout } of drawn) {
      for (const { id, curve, label } of linesOf(layout)) {
        const points = [...samples(curve), { x: label.x - NUMBER.width / 2, y: label.y - NUMBER.height / 2 }, { x: label.x + NUMBER.width / 2, y: label.y + NUMBER.height / 2 }]
        for (const { x, y } of points) {
          expect(x >= 0 && y >= 0 && x <= layout.width && y <= layout.height, `${name}: ${id} at ${x},${y}`).toBe(true)
        }
      }
    }
  })

  it('draws a network the same way whatever order the API lists it in', () => {
    const reordered = { ...hardGraph, nodes: hardGraph.nodes.toReversed(), edges: hardGraph.edges.toReversed() }
    const byId = ({ nodes, edges, ...size }: BoardLayout) => ({ nodes: nodes.toSorted((a, b) => a.id - b.id), edges: edges.toSorted((a, b) => a.id - b.id), ...size })

    expect(byId(layoutBoard(reordered, direction))).toEqual(byId(layoutBoard(hardGraph, direction)))
  })
})

describe('layoutBoard on a phone', () => {
  it('draws every network from S at the top to T at the bottom, with nodes of at least 44px in an area of 360 × 590', () => {
    for (const graph of networks) {
      const { nodes, width, height } = layoutBoard(graph, 'down')
      const ys = nodes.toSorted((a, b) => a.y - b.y).map(({ label }) => label)

      expect([ys[0], ys.at(-1)]).toEqual(['S', 'T'])
      expect(2 * NODE_RADIUS * Math.min(360 / width, 590 / height), describeEdges(graph)).toBeGreaterThanOrEqual(44)
    }
  })
})

describe('layoutBoard on a wide screen', () => {
  it('puts at most three numbers on lines of other edges, even when every edge shows both directions', () => {
    for (const graph of networks) {
      const both = linesOf(layoutBoard(graph, 'right')).filter(({ way }) => way !== 'alone')
      expect(crossed(both).length, describeEdges(graph)).toBeLessThanOrEqual(3)
    }
  })
})

describe('lineFor', () => {
  const [edge] = layoutBoard(easyGraph, 'down').edges

  it('runs along the middle while only one direction shows, the way that direction points', () => {
    const forward = lineFor(edge, 'FORWARD', false)
    const backward = lineFor(edge, 'BACKWARD', false)

    expect(forward).toEqual(edge.alone)
    expect([backward.curve.from, backward.curve.to]).toEqual([edge.alone.curve.to, edge.alone.curve.from])
    expect(backward.label).toEqual(edge.alone.label)
  })

  it('gives each direction its own line while both show', () => {
    expect(lineFor(edge, 'FORWARD', true)).toBe(edge.forward)
    expect(lineFor(edge, 'BACKWARD', true)).toBe(edge.backward)
  })
})

describe('nearestNumber', () => {
  const onAPhone = networks.map(graph => ({ name: describeEdges(graph), layout: layoutBoard(graph, 'down') }))
  // 22px on a phone where a Hard network is drawn at 65% of its size.
  const REACH = 34

  it('finds the edge whose number is closest to a tap', () => {
    for (const { name, layout } of onAPhone) {
      for (const { id, alone: { label } } of layout.edges) {
        expect(nearestNumber(layout, label, REACH), name).toBe(id)
        for (const [x, y] of [[18, 0], [-18, 0], [0, 18], [0, -18], [14, 14]]) {
          const tap = { x: label.x + x, y: label.y + y }
          if (layout.nodes.some(node => distance(node, tap) <= NODE_RADIUS)) continue
          const closest = layout.edges.toSorted((a, b) => distance(a.alone.label, tap) - distance(b.alone.label, tap))[0]
          expect(nearestNumber(layout, tap, REACH), `${name}: beside ${id}`).toBe(closest.id)
        }
      }
    }
  })

  it('finds nothing far from every number, and nothing on a node', () => {
    for (const { name, layout } of onAPhone) {
      expect(nearestNumber(layout, { x: -REACH, y: -REACH }, REACH), name).toBeNull()
      for (const node of layout.nodes) {
        for (const [x, y] of [[0, 0], [20, 0], [-20, 0], [0, 20], [0, -20]]) {
          expect(nearestNumber(layout, { x: node.x + x, y: node.y + y }, REACH), `${name}: on ${node.label}`).toBeNull()
        }
      }
    }
  })
})
