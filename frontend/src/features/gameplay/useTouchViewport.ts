import { useEffect } from 'react'
import type { RefObject } from 'react'
import type { Viewport } from '@xyflow/react'

/** What this needs from React Flow's instance. */
type Flow = { getViewport: () => Viewport; setViewport: (viewport: Viewport) => Promise<boolean> }
/** How far the board can be zoomed out and in. */
export const ZOOM = { min: 0.6, max: 2 }
type Point = { x: number; y: number }
type Gesture = { points: Point[]; viewport: Viewport; moved: boolean }
const pointsOf = (touches: TouchList): Point[] => Array.from(touches).slice(0, 2).map(touch => ({ x: touch.clientX, y: touch.clientY }))
const midpoint = (points: Point[]): Point => points.length === 1 ? points[0] : {
  x: (points[0].x + points[1].x) / 2, y: (points[0].y + points[1].y) / 2,
}
const distance = (points: Point[]) => Math.hypot(points[1].x - points[0].x, points[1].y - points[0].y)

// XYFlow's underlying gesture library detects touch when it first mounts.
// Native listeners also support touch enabled later through browser device mode.
// Handle touch here; keep XYFlow's normal mouse, keyboard and control behavior.
export function useTouchViewport(container: RefObject<HTMLDivElement | null>, flow: Flow | null) {
  useEffect(() => {
    if (!flow) return
    const element = container.current!
    let gesture: Gesture | null = null
    let suppressClickUntil = 0
    function begin(touches: TouchList, moved = false) {
      if (!flow || !touches.length) return
      gesture = { points: pointsOf(touches), viewport: flow.getViewport(), moved }
    }
    function start(event: TouchEvent) {
      if (!gesture) suppressClickUntil = 0
      // The board's own buttons, and React Flow's link.
      if ((event.target as Element).closest('.react-flow__panel')) return
      event.stopPropagation()
      begin(event.touches, !!gesture?.moved || event.touches.length > 1)
    }
    function move(event: TouchEvent) {
      if (!gesture || !flow) return
      event.stopPropagation()
      if (event.cancelable) event.preventDefault()
      const points = pointsOf(event.touches)
      if (points.length !== gesture.points.length) { begin(event.touches, true); return }
      const from = midpoint(gesture.points)
      const to = midpoint(points)
      if (!gesture.moved && Math.hypot(to.x - from.x, to.y - from.y) <= 6) return
      gesture.moved = true
      const rect = element.getBoundingClientRect()
      const zoom = points.length === 2
        ? Math.max(ZOOM.min, Math.min(ZOOM.max, gesture.viewport.zoom * distance(points) / Math.max(1, distance(gesture.points))))
        : gesture.viewport.zoom
      const ratio = zoom / gesture.viewport.zoom
      void flow.setViewport({
        x: to.x - rect.left - (from.x - rect.left - gesture.viewport.x) * ratio,
        y: to.y - rect.top - (from.y - rect.top - gesture.viewport.y) * ratio,
        zoom,
      })
    }
    function end(event: TouchEvent) {
      if (!gesture) return
      event.stopPropagation()
      if (gesture.moved) {
        suppressClickUntil = Date.now() + 500
        if (event.cancelable) event.preventDefault()
      }
      if (event.touches.length && event.type !== 'touchcancel') begin(event.touches, gesture.moved)
      else gesture = null
    }
    function click(event: MouseEvent) {
      if (event.detail > 0 && Date.now() < suppressClickUntil) {
        event.preventDefault()
        event.stopPropagation()
      }
    }
    // These listeners must be non-passive: a drag belongs to the graph while
    // touch gestures outside the canvas continue to scroll the document.
    const options = { capture: true, passive: false }
    element.addEventListener('touchstart', start, options)
    element.addEventListener('touchmove', move, options)
    element.addEventListener('touchend', end, options)
    element.addEventListener('touchcancel', end, options)
    element.addEventListener('click', click, true)
    return () => {
      element.removeEventListener('touchstart', start, options)
      element.removeEventListener('touchmove', move, options)
      element.removeEventListener('touchend', end, options)
      element.removeEventListener('touchcancel', end, options)
      element.removeEventListener('click', click, true)
    }
  }, [container, flow])
}
