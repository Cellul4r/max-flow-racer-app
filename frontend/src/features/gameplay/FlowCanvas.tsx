import { useCallback, useLayoutEffect, useMemo, useRef, useState, useSyncExternalStore } from 'react'
import type { FocusEvent, ReactNode, RefObject } from 'react'
import { Background, Panel, Position, ReactFlow } from '@xyflow/react'
import type { NodeHandle, ReactFlowInstance, Viewport } from '@xyflow/react'
import { Minus, Plus } from 'lucide-react'
import type { Graph } from '@/api/generated/models'
import { BoardEdge } from './BoardEdge'
import type { DrawnEdge } from './BoardEdge'
import { layoutBoard, lineFor, TAP_RADIUS } from './boardLayout'
import type { BoardLayout } from './boardLayout'
import { BoardNode } from './BoardNode'
import type { DrawnNode } from './BoardNode'
import { nextEdges, pathNodes } from './path'
import { edgeKey, nodeName, oppositeEdge, residualEdges } from './residual'
import type { ResidualEdge, Snapshot } from './residual'
import { useTouchViewport, ZOOM } from './useTouchViewport'

/** What the player does on the board: find a path, or give the three parts of the final answer. */
export type CanvasMode = 'augment' | 'flow' | 'reachable' | 'cut'
type Size = { width: number; height: number }

const nodeTypes = { board: BoardNode }
const edgeTypes = { board: BoardEdge }
// Every size and place is known, so React Flow needn't measure the nodes before it shows them.
const NODE_SIZE: Size = { width: 2 * TAP_RADIUS, height: 2 * TAP_RADIUS }
const HANDLES: NodeHandle[] = (['source', 'target'] as const).map(type => ({ type, position: Position.Top, x: TAP_RADIUS, y: TAP_RADIUS }))

// A narrower board runs from top to bottom, a wider one from left to right.
const WIDE = 640
// Small networks aren't drawn larger than this, and no board is so low that a node is under 44px to tap.
const LARGEST_SCALE = 1.2
const SMALLEST_SCALE = 44 / (2 * TAP_RADIUS)
// Room for the row of buttons above a wide network. On a phone nothing is ever drawn where "Fit" is.
const BUTTON_ROOM = 52

/**
 * The network to play on, drawn to fit its width. The player pans it with one finger or the mouse, and
 * zooms with two fingers or the buttons.
 */
export function FlowCanvas({ graph, snapshot, showZero, mode = 'augment', path, locked = false, selectedNodes = [], selectedEdges = [], onNode, onEdge }: {
  graph: Graph
  snapshot: Snapshot
  /** Also show edges with capacity 0. */
  showZero: boolean
  mode?: CanvasMode
  /** The path so far, empty with only S on it, or null before the player starts one. */
  path: ResidualEdge[] | null
  /** The attempt is over: nothing can be chosen any more. */
  locked?: boolean
  selectedNodes?: number[]
  selectedEdges?: number[]
  onNode: (id: number) => void
  /** The residual edge's key, or the original edge's ID while the original network shows. */
  onEdge: (id: string) => void
}) {
  const container = useRef<HTMLDivElement>(null)
  const [flow, setFlow] = useState<ReactFlowInstance<DrawnNode, DrawnEdge> | null>(null)
  const size = useSize(container)
  const measured = size.width > 0
  const direction = size.width < WIDE ? 'down' : 'right'
  const above = direction === 'right' ? BUTTON_ROOM : 0
  const layout = useMemo(() => measured ? layoutBoard(graph, direction) : null, [measured, graph, direction])
  const fit = useMemo(() => layout && fitIn(size, layout, above), [size, layout, above])
  // Shows the whole network at first, and again whenever the board's size, direction or network changes.
  useLayoutEffect(() => {
    if (flow && fit) void flow.setViewport(fit)
  }, [flow, fit])
  useTouchViewport(container, flow)

  const originalView = mode === 'cut'
  const onPath = mode === 'augment' ? path : null
  const chosenNodes = mode === 'augment' ? (path ? pathNodes(graph, path) : []) : selectedNodes
  const next = onPath && !locked ? nextEdges(graph, snapshot, onPath) : []

  const nodes: DrawnNode[] = (layout?.nodes ?? []).map(({ id, label, role, x, y }) => ({
    id: String(id),
    type: 'board',
    position: { x: x - TAP_RADIUS, y: y - TAP_RADIUS },
    ...NODE_SIZE,
    measured: NODE_SIZE,
    handles: HANDLES,
    // Only the round button inside takes clicks: a number may sit in the corner of this square.
    style: { pointerEvents: 'none' },
    data: {
      label,
      role,
      chosen: chosenNodes.includes(id),
      current: mode === 'augment' && chosenNodes.at(-1) === id,
      available: next.some(edge => edge.to === id),
      disabled: locked || (mode !== 'augment' && (mode !== 'reachable' || id === graph.source)),
      reachable: mode === 'reachable',
    },
  }))

  const shows = (key: string) => showZero || snapshot[key] > 0
  const edges: DrawnEdge[] = !layout ? [] : residualEdges(graph)
    .filter(edge => originalView ? edge.direction === 'FORWARD' : shows(edge.key))
    .map(edge => {
      const lines = layout.edges.find(({ id }) => id === edge.edge)!
      const bothShow = !originalView && shows(edgeKey(oppositeEdge(edge)))
      const id = originalView ? String(edge.edge) : edge.key
      return {
        id,
        type: 'board',
        source: String(edge.from),
        target: String(edge.to),
        data: {
          line: lineFor(lines, edge.direction, bothShow),
          from: nodeName(graph, edge.from),
          to: nodeName(graph, edge.to),
          capacity: originalView ? graph.edges.find(({ id }) => id === edge.edge)!.capacity : snapshot[edge.key],
          backward: edge.direction === 'BACKWARD',
          original: originalView,
          chosen: originalView ? selectedEdges.includes(edge.edge) : !!onPath?.some(({ key }) => key === edge.key),
          available: next.some(({ key }) => key === edge.key),
          disabled: locked || (mode !== 'augment' && mode !== 'cut'),
        },
      }
    })

  /** A node or number that gets the keyboard focus outside the view moves into it. */
  function reveal({ target }: FocusEvent) {
    if (!flow || !target.matches(':focus-visible')) return
    // By then React Flow has undone the browser's own scrolling inside the board.
    requestAnimationFrame(() => {
      if (!container.current) return
      const [view, box] = [container.current, target].map(element => element.getBoundingClientRect())
      const [right, down] = [shiftInto(box.left, box.right, view.left, view.right), shiftInto(box.top, box.bottom, view.top, view.bottom)]
      if (right === 0 && down === 0) return
      const { x, y, zoom } = flow.getViewport()
      void flow.setViewport({ x: x + right, y: y + down, zoom })
    })
  }

  return (
    <div
      ref={container}
      onFocus={reveal}
      style={{ height: layout ? heightFor(layout, size.width, above) : undefined }}
      className="relative w-full touch-none bg-(--graph-canvas) [--xy-attribution-background-color:var(--graph-canvas)] [--xy-background-color:var(--graph-canvas)] [&_.react-flow__attribution]:text-[9px]! [&_.react-flow__attribution_a]:text-muted-foreground!"
    >
      {layout && (
        <ReactFlow<DrawnNode, DrawnEdge>
          aria-label={originalView ? 'Interactive original network' : 'Interactive residual network'}
          className={flow ? undefined : 'opacity-0'}
          nodes={nodes} edges={edges} nodeTypes={nodeTypes} edgeTypes={edgeTypes}
          onInit={setFlow}
          nodesDraggable={false} nodesConnectable={false} nodesFocusable={false} edgesFocusable={false}
          elementsSelectable={false} deleteKeyCode={null} zoomOnDoubleClick={false} zoomOnScroll={false}
          panOnDrag panOnScroll={false} paneClickDistance={6} nodeClickDistance={6}
          zoomOnPinch preventScrolling={false} minZoom={ZOOM.min} maxZoom={ZOOM.max}
          onNodeClick={(_, node) => onNode(Number(node.id))} onEdgeClick={(_, edge) => onEdge(edge.id)}
        >
          <Background color="var(--graph-grid)" gap={24} size={1} />
          <Panel position="top-right" className="m-2! flex gap-2">
            {direction === 'right' && (
              <>
                <BoardButton label="Zoom out" onClick={() => void flow?.zoomOut()}><Minus className="size-4.5" aria-hidden /></BoardButton>
                <BoardButton label="Zoom in" onClick={() => void flow?.zoomIn()}><Plus className="size-4.5" aria-hidden /></BoardButton>
              </>
            )}
            <BoardButton label="Fit the whole network" onClick={() => { if (fit) void flow?.setViewport(fit) }}>Fit</BoardButton>
          </Panel>
        </ReactFlow>
      )}
    </div>
  )
}

function BoardButton({ label, onClick, children }: { label: string; onClick: () => void; children: ReactNode }) {
  return (
    <button
      type="button"
      aria-label={label}
      title={label}
      onClick={onClick}
      className="grid size-11 cursor-pointer place-items-center rounded-lg border bg-card text-sm font-semibold text-foreground shadow-sm hover:bg-interactive-hover focus-visible:outline-3 focus-visible:outline-offset-2 focus-visible:outline-ring active:bg-interactive-pressed"
    >
      {children}
    </button>
  )
}

/** An element's size, up to date before each paint; 0 by 0 until it is on the page. */
function useSize(ref: RefObject<HTMLElement | null>): Size {
  const subscribe = useCallback((onChange: () => void) => {
    // In the next frame, because the answer can change this element's height again.
    const observer = new ResizeObserver(() => requestAnimationFrame(onChange))
    observer.observe(ref.current!)
    return () => observer.disconnect()
  }, [ref])
  const width = useSyncExternalStore(subscribe, () => ref.current?.clientWidth ?? 0)
  const height = useSyncExternalStore(subscribe, () => ref.current?.clientHeight ?? 0)
  return useMemo(() => ({ width, height }), [width, height])
}

/** As tall as the network needs at this width, up to 70% of the screen, and never too low to tap its nodes. */
function heightFor(layout: BoardLayout, width: number, above: number): string {
  const scale = Math.min(LARGEST_SCALE, width / layout.width)
  const [least, most] = [Math.min(SMALLEST_SCALE, scale), scale].map(each => Math.ceil(layout.height * each) + above)
  return `clamp(${least}px, 70svh, ${most}px)`
}

/** The view that shows the whole network in the middle of the board, below the room for the buttons. */
function fitIn({ width, height }: Size, layout: BoardLayout, above: number): Viewport {
  const zoom = Math.min(LARGEST_SCALE, width / layout.width, (height - above) / layout.height)
  return { zoom, x: (width - layout.width * zoom) / 2, y: above + (height - above - layout.height * zoom) / 2 }
}

/** How far something from `start` to `end` has to move to be inside `from` to `to`, with some air; 0 when it already is. */
function shiftInto(start: number, end: number, from: number, to: number): number {
  const air = 12
  if (start < from) return from - start + air
  return end > to ? to - end - air : 0
}
