import { useMemo } from 'react'
import type { Graph } from '@/api/generated/models'
import { cn } from '@/lib/utils'
import { layoutNetwork, type NodeRole, type PlacedEdge, type PlacedNode } from './layout'

// The playground's node look (playground.css .network-node): S outlined in cobalt, T filled.
const nodeStyle: Record<NodeRole, { circle: string; text: string }> = {
  source: { circle: 'fill-card stroke-primary stroke-2', text: 'fill-primary' },
  sink: { circle: 'fill-foreground stroke-foreground stroke-2', text: 'fill-card' },
  inner: { circle: 'fill-card stroke-(--input) stroke-[1.5]', text: 'fill-foreground' },
}

type Props = {
  graph: Graph
  /** 'large' (the Preview dialog) also lists the edges for screen readers; a thumbnail is one picture. */
  size?: 'thumbnail' | 'large'
  /** Units moving along each edge, by edge ID; shows them travelling. Decoration, never announced. */
  flow?: Record<number, number>
  className?: string
}

/** A read-only drawing of a flow network in the game's graph style. */
export function NetworkDiagram({ graph, size = 'thumbnail', flow, className }: Props) {
  const layout = useMemo(() => layoutNetwork(graph), [graph])
  const at = new Map(layout.nodes.map(node => [node.id, node]))

  return (
    <>
      {/* Drawn at its natural size; max-w-full and h-auto let it shrink to fit, never grow. */}
      <svg
        width={layout.width}
        height={layout.height}
        className={cn('h-auto max-w-full', className)}
        role="img"
        aria-label={`Network with ${graph.nodes.length} nodes and ${graph.edges.length} edges`}
        viewBox={`0 0 ${layout.width} ${layout.height}`}
      >
        {layout.edges.map(edge => (
          <EdgeLine key={edge.id} edge={edge} from={at.get(edge.from)!} to={at.get(edge.to)!} radius={layout.nodeRadius} flowing={(flow?.[edge.id] ?? 0) > 0} />
        ))}
        {layout.edges.map(edge => <CapacityLabel key={edge.id} edge={edge} size={layout.labelSize} />)}
        {layout.nodes.map(node => <NodeCircle key={node.id} node={node} radius={layout.nodeRadius} />)}
      </svg>
      {size === 'large' ? (
        <ul aria-label="Edges" className="sr-only">
          {graph.edges.map(edge => (
            <li key={edge.id}>{`${at.get(edge.from)!.label} to ${at.get(edge.to)!.label}, capacity ${edge.capacity}`}</li>
          ))}
        </ul>
      ) : null}
    </>
  )
}

type EdgeProps = { edge: PlacedEdge; from: PlacedNode; to: PlacedNode }

const ARROW_LENGTH = 10
const ARROW_HALF_WIDTH = 5
// Air between an arrow's tip and the circle it points at.
const TIP_GAP = 1

/**
 * The edge's curve, trimmed so it starts at the source circle and stops at the target circle, and
 * an arrowhead whose tip is the curve's end. Both follow the curve's direction at each end.
 */
function EdgeLine({ edge, from, to, radius, flowing }: EdgeProps & { radius: number; flowing: boolean }) {
  const [first, second] = edge.controls
  const out = unit(first.x - from.x, first.y - from.y)
  const into = unit(to.x - second.x, to.y - second.y)
  const start = { x: from.x + out.x * radius, y: from.y + out.y * radius }
  const tip = { x: to.x - into.x * (radius + TIP_GAP), y: to.y - into.y * (radius + TIP_GAP) }
  const base = { x: tip.x - into.x * ARROW_LENGTH, y: tip.y - into.y * ARROW_LENGTH }
  const side = { x: -into.y * ARROW_HALF_WIDTH, y: into.x * ARROW_HALF_WIDTH }

  const curve = `M${fixed(start.x)} ${fixed(start.y)} C${first.x} ${first.y} ${second.x} ${second.y} ${fixed(tip.x)} ${fixed(tip.y)}`

  return (
    <g className="text-(--graph-arc)">
      <path d={curve} className="fill-none stroke-current stroke-[1.8]" />
      {flowing ? (
        <path
          d={curve}
          data-testid="edge-flow"
          className="fill-none stroke-primary stroke-[6] [stroke-dasharray:0_18] [stroke-linecap:round] motion-safe:animate-network-flow"
        />
      ) : null}
      <polygon
        points={[tip, { x: base.x + side.x, y: base.y + side.y }, { x: base.x - side.x, y: base.y - side.y }]
          .map(point => `${fixed(point.x)},${fixed(point.y)}`).join(' ')}
        className="fill-current"
      />
    </g>
  )
}

function unit(x: number, y: number) {
  const length = Math.hypot(x, y)
  return { x: x / length, y: y / length }
}

/** One decimal place: plenty for SVG, and short markup. */
function fixed(value: number) {
  return Math.round(value * 10) / 10
}

/** The capacity on an opaque pill where the layout placed it, readable whatever runs beneath it. */
function CapacityLabel({ edge, size }: { edge: PlacedEdge; size: { width: number; height: number } }) {
  const { x, y } = edge.label
  return (
    <g>
      <rect x={x - size.width / 2} y={y - size.height / 2} width={size.width} height={size.height} rx={6} className="fill-card stroke-border" />
      <text x={x} y={y} dy="0.35em" textAnchor="middle" className="fill-foreground text-[13px] font-semibold tabular-nums">
        {edge.capacity}
      </text>
    </g>
  )
}

function NodeCircle({ node, radius }: { node: PlacedNode; radius: number }) {
  const style = nodeStyle[node.role]
  return (
    <g>
      <circle cx={node.x} cy={node.y} r={radius} className={style.circle} />
      <text x={node.x} y={node.y} dy="0.35em" textAnchor="middle" className={cn('text-lg font-semibold', style.text)}>
        {node.label}
      </text>
    </g>
  )
}
