import { memo, useLayoutEffect, useRef, useState } from 'react'
import { Background, BaseEdge, Controls, EdgeLabelRenderer, Handle, MarkerType, Position, ReactFlow } from '@xyflow/react'
import type { Edge, EdgeProps, Node, NodeProps, ReactFlowInstance } from '@xyflow/react'
import { useTouchViewport } from './useTouchViewport'
import { arcs, availableArcs, pathNodes } from './model'
import type { Arc, Capacities, Network, Session } from './model'

export type CanvasMode = 'augment' | 'flow' | 'reachable' | 'cut'
type VertexData = { label: string; kind: string; chosen: boolean; current: boolean; available: boolean; disabled: boolean; mode: CanvasMode }
type VertexNode = Node<VertexData, 'vertex'>
type ArcData = { arc: Arc; capacity: number; bend: number; sourceCenter: [number, number]; targetCenter: [number, number]; available: boolean; chosen: boolean; original: boolean; disabled: boolean; activate: () => void }
type ResidualEdge = Edge<ArcData, 'residual'>
const sides = { top: Position.Top, bottom: Position.Bottom, left: Position.Left, right: Position.Right }

const Vertex = memo(function Vertex({ data }: NodeProps<VertexNode>) {
  return <>
    {Object.entries(sides).flatMap(([name, position]) => [
      <Handle key={`in-${name}`} id={`in-${name}`} type="target" position={position} />,
      <Handle key={`out-${name}`} id={`out-${name}`} type="source" position={position} />,
    ])}
    <button type="button" data-testid={`node-${data.label}`} aria-label={`${data.chosen ? 'Unselect' : 'Select'} ${data.mode === 'reachable' ? 'reachable ' : ''}node ${data.label}${data.kind ? ` (${data.kind})` : ''}`}
      disabled={data.disabled} aria-pressed={data.chosen} data-available={data.available}
      aria-description={data.available ? 'Available next node in your displayed graph' : undefined}
      className={`network-node ${data.kind} ${data.chosen ? 'chosen' : ''} ${data.current ? 'current' : ''} ${data.available ? 'available' : ''}`}>
      {data.label}
    </button>
  </>
})

const Residual = memo(function Residual({ id, sourceX, sourceY, targetX, targetY, markerEnd, style, data }: EdgeProps<ResidualEdge>) {
  if (!data) return null
  const dx = targetX - sourceX
  const dy = targetY - sourceY
  const length = Math.hypot(dx, dy) || 1
  // Reversing direction flips the normal, separating the two residual arrows.
  const bend = data.bend
  const cx = (sourceX + targetX) / 2 - dy / length * bend
  const cy = (sourceY + targetY) / 2 + dx / length * bend
  const labelX = sourceX / 4 + cx / 2 + targetX / 4
  const labelY = sourceY / 4 + cy / 2 + targetY / 4
  // Clip against the circular nodes along each curve tangent, with room for
  // the arrow tip and the node's outer ring. Handles alone sit underneath nodes.
  const [sx, sy] = data.sourceCenter
  const [tx, ty] = data.targetCenter
  const startLength = Math.hypot(cx - sx, cy - sy) || 1
  const endLength = Math.hypot(cx - tx, cy - ty) || 1
  const startX = sx + (cx - sx) / startLength * 28
  const startY = sy + (cy - sy) / startLength * 28
  const endX = tx + (cx - tx) / endLength * 34
  const endY = ty + (cy - ty) / endLength * 34
  return <>
    <BaseEdge id={id} path={`M ${startX},${startY} Q ${cx},${cy} ${endX},${endY}`}
      markerEnd={markerEnd} style={style} interactionWidth={28} />
    <EdgeLabelRenderer>
      <button type="button" className={`arc-label nodrag ${data.arc.reverse ? 'reverse' : ''} ${data.available ? 'available' : ''} ${data.chosen ? 'chosen' : ''}`}
        data-testid={`${data.original ? 'edge' : 'arc'}-${id}`} data-available={data.available} aria-pressed={data.chosen} disabled={data.disabled}
        aria-description={data.available ? 'Available next arc in your displayed graph' : undefined} aria-label={`${data.original ? 'Select cut edge' : 'Select arc'} ${data.arc.source} to ${data.arc.target}, ${data.arc.reverse ? 'backward edge' : 'forward edge'}, ${data.original ? 'original capacity' : 'residual'} ${data.capacity}, edge ${data.arc.edgeId}`}
        title={`${data.arc.source} → ${data.arc.target}: ${data.capacity}${data.arc.reverse ? ' (backward edge)' : ''}`}
        style={{ transform: `translate(-50%, -50%) translate(${labelX}px, ${labelY}px)` }}
        onClick={event => { event.stopPropagation(); data.activate() }}>
        <span>{data.capacity}</span>
      </button>
    </EdgeLabelRenderer>
  </>
})

const nodeTypes = { vertex: Vertex }
const edgeTypes = { residual: Residual }

export function FlowCanvas({ graph, session, snapshot, showZero, mode = 'augment', selectedNodes = [], selectedEdges = [], onNode, onArc }: {
  graph: Network; session: Session; snapshot: Capacities; showZero: boolean
  mode?: CanvasMode; selectedNodes?: string[]; selectedEdges?: string[]
  onNode: (id: string) => void; onArc: (id: string) => void
}) {
  const container = useRef<HTMLDivElement>(null)
  const flow = useRef<Pick<ReactFlowInstance, 'getViewport' | 'setViewport'> | null>(null)
  useTouchViewport(container, flow)
  const [size, setSize] = useState({ width: 600, height: 380 })
  useLayoutEffect(() => {
    const element = container.current!
    const observer = new ResizeObserver(([entry]) => {
      const { width, height } = entry.contentRect
      if (width > 0 && height > 0) setSize({ width, height })
    })
    observer.observe(element)
    return () => observer.disconnect()
  }, [])
  const { width: w, height: fullHeight } = size
  const vertical = w < 580
  const h = vertical ? fullHeight - 58 : fullHeight
  const positions: Record<string, [number, number]> = vertical ? {
    S: [w / 2, 39], A: [w * .24, h * .35], B: [w * .76, h * .35],
    C: [w * .24, h * .67], D: [w * .76, h * .67], T: [w / 2, h - 39],
  } : {
    S: [50, h / 2], A: [w * .34, h * .25], B: [w * .34, h * .75],
    C: [w * .65, h * .25], D: [w * .65, h * .75], T: [w - 50, h / 2],
  }
  const originalView = mode === 'cut'
  const selected = mode === 'augment' ? (session.started ? pathNodes(session.path, graph) : []) : selectedNodes
  const next = mode === 'augment' ? availableArcs(session, graph) : []
  const nextIds = new Set(next.map(arc => arc.id))
  const nextNodes = new Set(next.map(arc => arc.target))
  const nodes: VertexNode[] = graph.nodes.map(node => ({
    id: node.id, type: 'vertex', position: { x: positions[node.id][0] - 24, y: positions[node.id][1] - 24 },
    data: { label: node.label, kind: node.id === graph.source ? 'source' : node.id === graph.sink ? 'sink' : '',
      chosen: selected.includes(node.id), current: mode === 'augment' && selected.at(-1) === node.id, available: nextNodes.has(node.id), mode,
      disabled: session.finished || (mode !== 'augment' && (mode !== 'reachable' || node.id === graph.source)) },
    draggable: false, selectable: false,
  }))
  const edges: ResidualEdge[] = arcs(graph).filter(arc => originalView ? !arc.reverse : showZero || snapshot[arc.id] > 0).map(arc => {
    const [sx, sy] = positions[arc.source]
    const [tx, ty] = positions[arc.target]
    const horizontal = Math.abs(tx - sx) > Math.abs(ty - sy)
    const from = horizontal ? (tx > sx ? 'right' : 'left') : (ty > sy ? 'bottom' : 'top')
    const to = horizontal ? (tx > sx ? 'left' : 'right') : (ty > sy ? 'top' : 'bottom')
    const chosen = originalView ? selectedEdges.includes(arc.edgeId) : mode === 'augment' && session.path.includes(arc.id)
    const available = nextIds.has(arc.id)
    const original = graph.edges.find(edge => edge.id === arc.edgeId)!
    // In portrait, bow a lower horizontal link upward into the open middle,
    // leaving space for the two arcs approaching the sink below it.
    const lowerLink = vertical && positions[original.source][1] === positions[original.target][1]
      && positions[original.source][1] > h / 2
    const bend = (!originalView && (showZero || snapshot[`${arc.edgeId}:${arc.reverse ? 'f' : 'r'}`] > 0) ? 56 : 18) * (lowerLink ? -1 : 1)
    const capacity = originalView ? original.capacity : snapshot[arc.id]
    const id = originalView ? arc.edgeId : arc.id
    const color = originalView && chosen ? 'var(--graph-selected)' : capacity === 0 ? 'var(--graph-arc-zero)' : arc.reverse
      ? 'var(--residual-reverse)' : chosen || available ? 'var(--graph-selected)' : 'var(--graph-arc)'
    return {
      id, source: arc.source, target: arc.target, type: 'residual',
      sourceHandle: `out-${from}`, targetHandle: `in-${to}`,
      data: { arc, capacity, bend, sourceCenter: positions[arc.source], targetCenter: positions[arc.target], available, chosen, original: originalView, disabled: session.finished || (mode !== 'augment' && mode !== 'cut'), activate: () => onArc(id) },
      style: { stroke: color, strokeWidth: chosen ? 3.5 : available ? 2.8 : 1.8, strokeDasharray: available ? '1 7' : arc.reverse ? '6 5' : undefined, strokeLinecap: 'round' },
      markerEnd: { type: MarkerType.ArrowClosed, color, width: 30, height: 30, markerUnits: 'userSpaceOnUse' },
      selectable: false, focusable: false, deletable: false,
    }
  })
  return <div className="graph-canvas" ref={container} aria-label={originalView ? 'Interactive original network' : 'Interactive residual network'}>
    <ReactFlow<VertexNode, ResidualEdge> nodes={nodes} edges={edges} nodeTypes={nodeTypes} edgeTypes={edgeTypes}
      onInit={instance => { flow.current = instance }}
      nodesDraggable={false} nodesConnectable={false} nodesFocusable={false} edgesFocusable={false}
      elementsSelectable={false} deleteKeyCode={null} zoomOnDoubleClick={false} zoomOnScroll={false}
      panOnDrag panOnScroll={false} paneClickDistance={6} nodeClickDistance={6}
      zoomOnPinch preventScrolling={false} minZoom={.6} maxZoom={2}
      onNodeClick={(_, node) => onNode(node.id)} onEdgeClick={(_, edge) => onArc(edge.id)}>
      <Background color="var(--graph-grid)" gap={24} size={1} />
      <Controls showInteractive={false} position="bottom-right" orientation={vertical ? 'horizontal' : 'vertical'} />
    </ReactFlow>
  </div>
}
