import { render, screen, within } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { graphFrom, mediumGraph } from '@/test/networks'
import { layoutNetwork } from './layout'
import { NetworkDiagram } from './NetworkDiagram'

// The Easy fallback's shape with capacities 11 to 16, so no capacity reads like a node label.
const graph = graphFrom(5, [[1, 2, 11], [2, 3, 12], [3, 4, 13], [4, 5, 14], [2, 4, 15], [3, 5, 16]])

describe('NetworkDiagram', () => {
  it('is announced as one picture naming its size', () => {
    render(<NetworkDiagram graph={graph} />)

    expect(screen.getByRole('img', { name: 'Network with 5 nodes and 6 edges' })).toBeInTheDocument()
  })

  it('draws every node and every capacity', () => {
    render(<NetworkDiagram graph={graph} />)

    const drawing = within(screen.getByRole('img'))
    for (const label of ['S', '2', '3', '4', 'T', '11', '12', '13', '14', '15', '16']) {
      expect(drawing.getByText(label)).toBeInTheDocument()
    }
  })

  it('ends each edge at the edge of its target circle, under an arrowhead', () => {
    const { container } = render(<NetworkDiagram graph={graph} />)

    const centers = [...container.querySelectorAll('circle')].map(circle => ({
      x: Number(circle.getAttribute('cx')), y: Number(circle.getAttribute('cy')), r: Number(circle.getAttribute('r')),
    }))
    const tips = [...container.querySelectorAll('polygon')].map(polygon => {
      const [x, y] = polygon.getAttribute('points')!.split(' ')[0].split(',').map(Number)
      return { x, y }
    })
    const paths = [...container.querySelectorAll('path')]
    expect(paths).toHaveLength(6)
    expect(tips).toHaveLength(6)

    for (const path of paths) {
      const numbers = path.getAttribute('d')!.match(/-?[\d.]+/g)!.map(Number)
      const end = { x: numbers.at(-2)!, y: numbers.at(-1)! }
      // The nearest circle is the target: the line stops just outside it, where an arrowhead's tip is.
      const gaps = centers.map(center => Math.hypot(end.x - center.x, end.y - center.y) - center.r)
      expect(Math.min(...gaps)).toBeGreaterThanOrEqual(0)
      expect(Math.min(...gaps)).toBeLessThanOrEqual(3)
      expect(tips.some(tip => Math.hypot(tip.x - end.x, tip.y - end.y) < 0.2)).toBe(true)
    }
  })

  it('draws each capacity where the layout placed it, so crowded labels stay apart', () => {
    const { container } = render(<NetworkDiagram graph={mediumGraph} />)

    const centers = [...container.querySelectorAll('rect')].map(rect => ({
      x: Number(rect.getAttribute('x')) + Number(rect.getAttribute('width')) / 2,
      y: Number(rect.getAttribute('y')) + Number(rect.getAttribute('height')) / 2,
    }))
    expect(centers).toEqual(layoutNetwork(mediumGraph).edges.map(edge => edge.label))
  })

  it('declares its natural size, so a wide space never blows the text up', () => {
    render(<NetworkDiagram graph={mediumGraph} size="large" />)

    const { width, height } = layoutNetwork(mediumGraph)
    const drawing = screen.getByRole('img')
    expect(drawing).toHaveAttribute('width', String(width))
    expect(drawing).toHaveAttribute('height', String(height))
    expect(drawing).toHaveAttribute('viewBox', `0 0 ${width} ${height}`)
  })

  it('lists every edge for screen readers in the large drawing', () => {
    render(<NetworkDiagram graph={graph} size="large" />)

    const items = within(screen.getByRole('list', { name: 'Edges' })).getAllByRole('listitem').map(item => item.textContent)
    expect(items).toEqual([
      'S to 2, capacity 11',
      '2 to 3, capacity 12',
      '3 to 4, capacity 13',
      '4 to T, capacity 14',
      '2 to 4, capacity 15',
      '3 to T, capacity 16',
    ])
  })

  it('leaves the edge list out of a thumbnail', () => {
    render(<NetworkDiagram graph={graph} size="thumbnail" />)

    expect(screen.queryByRole('list')).not.toBeInTheDocument()
  })
})

describe('NetworkDiagram with a flow', () => {
  it('draws moving flow only on the edges that carry some', () => {
    render(<NetworkDiagram graph={graph} flow={{ 1: 9, 3: 0 }} />)
    expect(screen.getAllByTestId('edge-flow')).toHaveLength(1)
  })
})
