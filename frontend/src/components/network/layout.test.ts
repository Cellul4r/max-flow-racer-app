import { describe, expect, it } from 'vitest'
import { easyGraph, graphFrom, hardGraph, mediumGraph } from '@/test/networks'
import { pointOn } from './curve'
import { layoutNetwork, placeNetwork } from './layout'

type Layout = ReturnType<typeof layoutNetwork>

function nodeAt(layout: Layout, label: string) {
  const node = layout.nodes.find(candidate => candidate.label === label)
  if (!node) throw new Error(`No node ${label}`)
  return node
}

/** The labels in each column, left to right, each column top to bottom. */
function columns(layout: Layout) {
  const xs = [...new Set(layout.nodes.map(node => node.x))].toSorted((a, b) => a - b)
  return xs.map(x => layout.nodes.filter(node => node.x === x).toSorted((a, b) => a.y - b.y).map(node => node.label))
}

/** The point at t (0 to 1) along an edge's cubic curve: from → controls[0] → controls[1] → to. */
function pointOnEdge(layout: Layout, edge: Layout['edges'][number], t: number) {
  const from = layout.nodes.find(node => node.id === edge.from)!
  const to = layout.nodes.find(node => node.id === edge.to)!
  const [first, second] = edge.controls
  const weights = [(1 - t) ** 3, 3 * (1 - t) ** 2 * t, 3 * (1 - t) * t ** 2, t ** 3]
  const points = [from, first, second, to]
  return {
    x: points.reduce((sum, point, index) => sum + weights[index] * point.x, 0),
    y: points.reduce((sum, point, index) => sum + weights[index] * point.y, 0),
  }
}

const generated = [
  ['Easy', easyGraph],
  ['Medium', mediumGraph],
  ['Hard', hardGraph],
] as const

describe('layoutNetwork', () => {
  it('puts the source in the first column and the sink in the last, even when a longer branch skips the sink', () => {
    // S→2→3→4 is the longest path, but 4 is a dead end; T is reached in two steps.
    const graph = graphFrom(5, [[1, 2, 1], [2, 3, 1], [3, 4, 1], [1, 5, 1], [2, 5, 1]])

    const layout = layoutNetwork(graph)

    const xs = layout.nodes.map(node => node.x)
    expect(nodeAt(layout, 'S').x).toBe(Math.min(...xs))
    expect(nodeAt(layout, 'T').x).toBe(Math.max(...xs))
    expect(nodeAt(layout, 'T').x).toBeGreaterThan(nodeAt(layout, '4').x)
  })

  it.each([
    ['Easy', easyGraph, [['S'], ['2', '3'], ['4'], ['T']]],
    ['Medium', mediumGraph, [['S'], ['2', '3'], ['4', '5'], ['6'], ['T']]],
    ['Hard', hardGraph, [['S'], ['2', '3'], ['4', '5'], ['6', '7'], ['8'], ['T']]],
  ])('pairs consecutive nodes of a generated %s problem in columns, the earlier one on top', (_, graph, expected) => {
    expect(columns(layoutNetwork(graph))).toEqual(expected)
  })

  it.each(generated)('draws every edge of a generated %s problem pointing right or straight down', (_, graph) => {
    const layout = layoutNetwork(graph)

    const at = new Map(layout.nodes.map(node => [node.id, node]))
    for (const edge of graph.edges) {
      const from = at.get(edge.from)!
      const to = at.get(edge.to)!
      const pointsRight = to.x > from.x
      const pointsDown = to.x === from.x && to.y > from.y
      expect(pointsRight || pointsDown, `edge ${from.label}->${to.label}`).toBe(true)
    }
  })

  it('places nodes the same way whatever order the API lists them in', () => {
    const reordered = { ...hardGraph, nodes: hardGraph.nodes.toReversed(), edges: hardGraph.edges.toReversed() }

    const positions = (layout: Layout) => Object.fromEntries(layout.nodes.map(node => [node.label, [node.x, node.y]]))

    expect(positions(layoutNetwork(reordered))).toEqual(positions(layoutNetwork(hardGraph)))
  })

  it('still places every node, apart from the others, when a graph has a cycle', () => {
    // The generator never makes one, but a drawing must not hang or stack nodes if it ever does.
    const graph = graphFrom(5, [[1, 2, 1], [2, 3, 1], [3, 2, 1], [3, 5, 1], [1, 4, 1], [4, 5, 1]])

    const layout = layoutNetwork(graph)

    expect(layout.nodes).toHaveLength(5)
    expect(new Set(layout.nodes.map(node => `${node.x},${node.y}`)).size).toBe(5)
  })

  it('fits every node circle inside the drawing and centers single nodes on the pairs', () => {
    const layout = layoutNetwork(easyGraph)

    for (const node of layout.nodes) {
      expect(node.x - layout.nodeRadius).toBeGreaterThan(0)
      expect(node.y - layout.nodeRadius).toBeGreaterThan(0)
      expect(node.x + layout.nodeRadius).toBeLessThan(layout.width)
      expect(node.y + layout.nodeRadius).toBeLessThan(layout.height)
    }
    const middle = (nodeAt(layout, '2').y + nodeAt(layout, '3').y) / 2
    for (const single of ['S', '4', 'T']) expect(nodeAt(layout, single).y).toBe(middle)
  })

  it.each(generated)('keeps the circles of a generated %s problem apart', (_, graph) => {
    const layout = layoutNetwork(graph)

    for (const [index, a] of layout.nodes.entries()) {
      for (const b of layout.nodes.slice(index + 1)) {
        expect(Math.hypot(a.x - b.x, a.y - b.y), `${a.label} and ${b.label}`).toBeGreaterThan(2 * layout.nodeRadius)
      }
    }
  })

  it('draws an edge with nothing in its way as a straight line', () => {
    const layout = layoutNetwork(easyGraph)

    const s = nodeAt(layout, 'S')
    const two = nodeAt(layout, '2')
    const sToTwo = layout.edges.find(edge => edge.from === s.id && edge.to === two.id)!
    // Control points a third and two thirds of the way along make the curve a straight line.
    expect(sToTwo.controls).toEqual([
      { x: s.x + (two.x - s.x) / 3, y: s.y + (two.y - s.y) / 3 },
      { x: s.x + (2 * (two.x - s.x)) / 3, y: s.y + (2 * (two.y - s.y)) / 3 },
    ].map(point => ({ x: Math.round(point.x * 10) / 10, y: Math.round(point.y * 10) / 10 })))
  })

  it.each(generated)('curves every edge of a generated %s problem around the nodes it does not join', (_, graph) => {
    const layout = layoutNetwork(graph)

    const at = new Map(layout.nodes.map(node => [node.id, node]))
    for (const edge of layout.edges) {
      const from = at.get(edge.from)!
      const to = at.get(edge.to)!
      for (let step = 1; step < 40; step++) {
        const { x, y } = pointOnEdge(layout, edge, step / 40)
        for (const other of layout.nodes.filter(node => node !== from && node !== to)) {
          expect(Math.hypot(x - other.x, y - other.y), `edge ${from.label}->${to.label} near ${other.label}`)
            .toBeGreaterThan(layout.nodeRadius + 4)
        }
      }
    }
  })

  it.each(generated)('sends every edge of a generated %s problem that skips a column around the outside', (_, graph) => {
    const layout = layoutNetwork(graph)

    const columnXs = [...new Set(layout.nodes.map(node => node.x))].toSorted((a, b) => a - b)
    const top = Math.min(...layout.nodes.map(node => node.y)) - layout.nodeRadius
    const bottom = Math.max(...layout.nodes.map(node => node.y)) + layout.nodeRadius
    const outside = (y: number) => y < top || y > bottom
    const at = new Map(layout.nodes.map(node => [node.id, node]))

    const skipping = layout.edges.filter(edge =>
      columnXs.indexOf(at.get(edge.to)!.x) - columnXs.indexOf(at.get(edge.from)!.x) >= 2)
    expect(skipping.length).toBeGreaterThan(0)
    for (const edge of skipping) {
      const name = `edge ${at.get(edge.from)!.label}->${at.get(edge.to)!.label}`
      const skipped = columnXs.filter(x => x > at.get(edge.from)!.x && x < at.get(edge.to)!.x)
      for (const x of skipped) {
        // The curve runs left to right, so find where it crosses this column by halving the range of t.
        let [low, high] = [0, 1]
        for (let round = 0; round < 30; round++) {
          const middle = (low + high) / 2
          if (pointOnEdge(layout, edge, middle).x < x) low = middle
          else high = middle
        }
        expect(outside(pointOnEdge(layout, edge, low).y), `${name} at column x=${x}`).toBe(true)
      }
      expect(outside(edge.label.y), `${name}'s label`).toBe(true)
    }
  })

  it.each(generated)('places the capacity labels of a generated %s problem clear of each other and of the nodes', (_, graph) => {
    const layout = layoutNetwork(graph)

    const { width, height } = layout.labelSize
    const labels = layout.edges.map(edge => edge.label)
    for (const [index, a] of labels.entries()) {
      for (const b of labels.slice(index + 1)) {
        const apart = Math.abs(a.x - b.x) >= width || Math.abs(a.y - b.y) >= height
        expect(apart, `labels at ${a.x},${a.y} and ${b.x},${b.y}`).toBe(true)
      }
      for (const node of layout.nodes) {
        // The nearest point of the label's box to the node's center lies outside the circle.
        const dx = Math.max(Math.abs(a.x - node.x) - width / 2, 0)
        const dy = Math.max(Math.abs(a.y - node.y) - height / 2, 0)
        expect(Math.hypot(dx, dy), `label at ${a.x},${a.y} and node ${node.label}`).toBeGreaterThan(layout.nodeRadius)
      }
    }
  })

  it.each(generated)('keeps each capacity label of a generated %s problem off every other edge', (_, graph) => {
    const layout = layoutNetwork(graph)

    const { width, height } = layout.labelSize
    const name = (edge: Layout['edges'][number]) =>
      `${layout.nodes.find(node => node.id === edge.from)!.label}->${layout.nodes.find(node => node.id === edge.to)!.label}`
    for (const edge of layout.edges) {
      for (const other of layout.edges.filter(candidate => candidate !== edge)) {
        for (let step = 0; step <= 80; step++) {
          const { x, y } = pointOnEdge(layout, other, step / 80)
          const covered = Math.abs(x - edge.label.x) < width / 2 && Math.abs(y - edge.label.y) < height / 2
          expect(covered, `label of ${name(edge)} covers ${name(other)}`).toBe(false)
        }
      }
    }
  })

  it.each(generated)('lets edges of a generated %s problem that share a node part as soon as they leave it', (_, graph) => {
    const layout = layoutNetwork(graph)

    const at = new Map(layout.nodes.map(node => [node.id, node]))
    const name = (edge: Layout['edges'][number]) => `${at.get(edge.from)!.label}->${at.get(edge.to)!.label}`
    for (const [index, a] of layout.edges.entries()) {
      for (const b of layout.edges.slice(index + 1)) {
        const shared = [a.from, a.to].filter(id => id === b.from || id === b.to).map(id => at.get(id)!)
        if (shared.length === 0) continue
        const node = shared[0]
        // Points more than two radii from the shared node, where both lines are plainly outside its circle.
        const away = (edge: typeof a) => Array.from({ length: 81 }, (_, step) => pointOnEdge(layout, edge, step / 80))
          .filter(point => Math.hypot(point.x - node.x, point.y - node.y) > 2 * layout.nodeRadius)
        const others = away(b)
        for (const point of away(a)) {
          const nearest = Math.min(...others.map(other => Math.hypot(point.x - other.x, point.y - other.y)))
          expect(nearest, `${name(a)} and ${name(b)} near ${node.label}`).toBeGreaterThan(8)
        }
      }
    }
  })

  it.each(generated)('keeps every curved edge of a generated %s problem inside the drawing', (_, graph) => {
    const layout = layoutNetwork(graph)

    for (const edge of layout.edges) {
      for (let step = 0; step <= 40; step++) {
        const { y } = pointOnEdge(layout, edge, step / 40)
        expect(y, `edge ${edge.from}->${edge.to}`).toBeGreaterThan(0)
        expect(y, `edge ${edge.from}->${edge.to}`).toBeLessThan(layout.height)
      }
    }
  })
})

describe('placeNetwork', () => {
  const spacing = { along: 112, across: 136, outside: 20, lane: 28, reach: 60, reachStep: 20, leastReach: 20, clearance: 36 }

  it.each(generated)('draws a generated %s problem from top to bottom as the same drawing turned a quarter', (_, graph) => {
    const right = placeNetwork(graph, spacing, 'right')
    const down = placeNetwork(graph, spacing, 'down')

    const turned = ({ x, y }: { x: number; y: number }) => ({ x: y, y: x })
    for (const { id } of graph.nodes) expect(down.centers.get(id)).toEqual(turned(right.centers.get(id)!))
    for (const { id } of graph.edges) {
      const { curve, outside } = right.lines.get(id)!
      expect(down.lines.get(id)).toEqual({
        curve: { from: turned(curve.from), controls: curve.controls.map(turned), to: turned(curve.to) }, outside,
      })
    }
  })

  it('puts S at the top, T at the bottom and the earlier node of a pair on the left', () => {
    const { centers } = placeNetwork(hardGraph, spacing, 'down')

    const at = hardGraph.nodes.map(node => ({ label: node.label, ...centers.get(node.id)! }))
    const rows = [...new Set(at.map(node => node.y))].toSorted((a, b) => a - b)
      .map(y => at.filter(node => node.y === y).toSorted((a, b) => a.x - b.x).map(node => node.label))
    expect(rows).toEqual([['S'], ['2', '3'], ['4', '5'], ['6', '7'], ['8'], ['T']])
  })

  it('pushes an outside curve out until it is as far from the nodes it passes as the spacing asks', () => {
    // 2->7 gets the third lane here and would otherwise come down to 7 too close to 6.
    const crowded = graphFrom(9, [
      [1, 2, 1], [2, 3, 1], [3, 4, 1], [4, 5, 1], [5, 6, 1], [6, 7, 1], [7, 8, 1], [8, 9, 1],
      [1, 3, 1], [2, 9, 1], [3, 9, 1], [1, 4, 1], [2, 6, 1], [2, 7, 1], [4, 8, 1],
    ])
    for (const clearance of [24, 36]) {
      const { centers, lines } = placeNetwork(crowded, { ...spacing, clearance }, 'right')

      for (const edge of crowded.edges.filter(({ id }) => lines.get(id)!.outside)) {
        const { curve } = lines.get(edge.id)!
        for (const [id, center] of centers) {
          if (id === edge.from || id === edge.to) continue
          for (let step = 0; step <= 40; step++) {
            const { x, y } = pointOn(curve, step / 40)
            expect(Math.hypot(x - center.x, y - center.y), `${edge.from}->${edge.to} near ${id}`).toBeGreaterThanOrEqual(clearance)
          }
        }
      }
    }
  })
})
