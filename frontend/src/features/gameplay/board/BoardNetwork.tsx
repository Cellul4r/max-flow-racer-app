import { lazy, Suspense } from 'react'
import type { ComponentProps } from 'react'

const FlowCanvas = lazy(() => import('./FlowCanvas').then(module => ({ default: module.FlowCanvas })))

/** The network, once its code is there. The board and the replay share it, so going from one to the other shows no loading line. */
export function BoardNetwork(props: ComponentProps<typeof FlowCanvas>) {
  return (
    <Suspense fallback={<div role="status" className="grid h-full place-items-center text-sm text-muted-foreground">Opening your network…</div>}>
      <FlowCanvas {...props} />
    </Suspense>
  )
}
