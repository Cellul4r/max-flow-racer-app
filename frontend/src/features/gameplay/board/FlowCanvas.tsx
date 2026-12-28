import { useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState, useSyncExternalStore } from 'react'
import type { FocusEvent, MouseEvent, ReactNode, RefObject } from 'react'
import { Background, Panel, Position, ReactFlow } from '@xyflow/react'
import type { NodeHandle, ReactFlowInstance, Viewport } from '@xyflow/react'
import { Minus, Plus } from 'lucide-react'
import type { Graph } from '@/api/generated/models'
import { BoardEdge } from './BoardEdge'
import type { DrawnEdge } from './BoardEdge'
import { layoutBoard, lineFor, nearestNumber, TAP_RADIUS } from './boardLayout'
import type { BoardLayout } from './boardLayout'
import { BoardNode } from './BoardNode'
import type { DrawnNode } from './BoardNode'
import { nextEdges, pathNodes } from '../rules/path'
import { edgeKey, nodeName, oppositeEdge, residualEdges } from '../rules/residual'
import type { ResidualEdge, Snapshot } from '../rules/residual'
import { useTouchViewport, ZOOM } from './useTouchViewport'

/** What the board is for: finding a path, giving the three parts of the final answer, the flow of a solved network, or a move played again. */
export type CanvasMode = 'augment' | 'flow' | 'reachable' | 'cut' | 'solved' | 'replay'
type Size = { width: number; height: number }

const nodeTypes = { board: BoardNode }
const edgeTypes = { board: BoardEdge }
// Every size and place is known, so React Flow needn't measure the nodes before it shows them.
const NODE_SIZE: Size = { width: 2 * TAP_RADIUS, height: 2 * TAP_RADIUS }
const HANDLES: NodeHandle[] = (['source', 'target'] as const).map(type => ({ type, position: Position.Top, x: TAP_RADIUS, y: TAP_RADIUS }))

// A narrower board runs from top to bottom, a wider one from left to right.
const WIDE = 640
// Small networks aren't drawn larger than this.
const LARGEST_SCALE = 1.5
// Room for the row of buttons above a wide network. On a phone nothing is ever drawn where "Fit" is.
const BUTTON_ROOM = 52
// A finger may miss a number's middle by this many pixels, which gives it a target of 44 by 44.
const FINGER = 22

/**
 * The network to play on, as large as fits in its frame. The player pans it with one finger or the
 * mouse, and zooms with two fingers or the buttons.
 */
export function FlowCanvas({ graph, snapshot, showZero, mode = 'augment', path, changed = [], locked = false, selectedNodes = [], selectedEdges = [], onNode, onEdge }: {
  graph: Graph
  snapshot: Snapshot
  /** Also show edges with capacity 0. */
  showZero: boolean
  mode?: CanvasMode
  /** The path so far, empty with only S on it, or null before the player starts one. Or the path of the move they look at. */
  path: ResidualEdge[] | null
  /** The keys of the residual edges whose new numbers pop once. */
  changed?: string[]
  /** Nothing can be chosen: the attempt is over, or the player looks at an earlier move. */
  locked?: boolean
  selectedNodes?: number[]
  selectedEdges?: number[]
  onNode: (id: number) => void
  /** The residual edge's key, or the original edge's ID while the original network shows. */
  onEdge: (id: string) => void
}) {
  const container = useRef<HTMLDivElement>(null)
  // Where the finger came down. A browser may move the click that follows to what it thinks was meant.
  const touched = useRef({ x: 0, y: 0 })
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
  // The next path starts at S. When the button that ended the last one, a look back or the final answer is gone, the keyboard goes on there.
  const waiting = path === null && !locked && mode === 'augment'
  const wasWaiting = useRef(true)
  useEffect(() => {
    const again = waiting && !wasWaiting.current
    wasWaiting.current = waiting
    if (!again) return
    // React Flow draws the nodes a moment later, and until then S may still be off.
    const frame = requestAnimationFrame(() => {
      if (document.activeElement !== document.body) return
      container.current?.querySelector<HTMLElement>(`.react-flow__node[data-id="${graph.source}"] button`)?.focus({ preventScroll: true })
    })
    return () => cancelAnimationFrame(frame)
  }, [waiting, graph.source])

  const originalView = mode === 'cut' || mode === 'solved'
  const pathShows = mode === 'augment' || mode === 'replay'
  const onPath = pathShows ? path : null
  const chosenNodes = pathShows ? (path ? pathNodes(graph, path) : []) : selectedNodes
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
      current: pathShows && chosenNodes.at(-1) === id,
      available: next.some(edge => edge.to === id),
      disabled: locked || (mode !== 'augment' && (mode !== 'reachable' || id === graph.source)),
      reachable: mode === 'reachable',
    },
  }))

  // The path of a saved move shows whole, also where nothing is left on it.
  const shows = (key: string) => showZero || snapshot[key] > 0 || !!onPath?.some(edge => edge.key === key)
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
          // What goes through an edge is what could go back.
          flowing: mode === 'solved' ? snapshot[edgeKey(oppositeEdge(edge))] > 0 : mode === 'replay' && !!onPath?.some(({ key }) => key === edge.key),
          pops: changed.includes(edge.key),
          disabled: locked || (mode !== 'augment' && mode !== 'cut'),
        },
      }
    })

  /**
   * A tap while the player chooses edges of the original network, on the line of `edge` or beside all
   * of them. The numbers are smaller than a finger there, so the closest one counts. A mouse is exact.
   */
  function tapBeside(event: MouseEvent, edge?: string) {
    if (!flow || !layout) return
    const exact = (event.nativeEvent as PointerEvent).pointerType === 'mouse' || (event.target as Element).closest('button')
    const closest = exact ? null : nearestNumber(layout, flow.screenToFlowPosition(touched.current), FINGER / flow.getZoom())
    const chosen = closest === null ? edge : String(closest)
    if (chosen) onEdge(chosen)
  }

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
      onPointerDownCapture={({ clientX, clientY }) => { touched.current = { x: clientX, y: clientY } }}
      className="relative size-full touch-none bg-(--graph-canvas) [--xy-attribution-background-color:var(--graph-canvas)] [--xy-background-color:var(--graph-canvas)] [&_.react-flow\_\_attribution_a]:text-muted-foreground!"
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
          onNodeClick={(_, node) => onNode(Number(node.id))}
          onEdgeClick={(event, edge) => mode === 'cut' ? tapBeside(event, edge.id) : onEdge(edge.id)}
          onPaneClick={mode === 'cut' ? event => tapBeside(event) : undefined}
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
    const observer = new ResizeObserver(onChange)
    observer.observe(ref.current!)
    return () => observer.disconnect()
  }, [ref])
  const width = useSyncExternalStore(subscribe, () => ref.current?.clientWidth ?? 0)
  const height = useSyncExternalStore(subscribe, () => ref.current?.clientHeight ?? 0)
  return useMemo(() => ({ width, height }), [width, height])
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
