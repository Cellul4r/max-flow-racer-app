import { cn } from '@/lib/utils'

const dots = 'fill-none [stroke-dasharray:0_18] [stroke-linecap:round] motion-safe:animate-network-flow'

/**
 * Units of flow travelling along an edge's line. Decoration, never announced; with reduced motion they
 * stand still. A `rim` in the board's color keeps them apart from a thick line in their own color.
 */
export function FlowDots({ path, rim = false }: { path: string; rim?: boolean }) {
  return (
    <>
      {rim ? <path d={path} className={cn(dots, 'stroke-(--graph-canvas) stroke-[11]')} /> : null}
      <path d={path} data-testid="edge-flow" className={cn(dots, 'stroke-primary stroke-[6]')} />
    </>
  )
}
