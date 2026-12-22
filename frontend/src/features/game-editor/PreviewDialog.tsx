import { RotateCw } from 'lucide-react'
import type { Graph } from '@/api/generated/models'
import { NetworkDiagram } from '@/components/network/NetworkDiagram'
import { Button } from '@/components/ui/button'
import {
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'

/**
 * A round's network, large enough to read every capacity, as players will first see it. It shows
 * no flow value: the host checks the shape, and the answer stays out of view on a shared screen.
 */
export function PreviewDialog({ roundNumber, graph, generating, onRegenerate }: {
  roundNumber: number
  graph: Graph | null
  generating: boolean
  onRegenerate: () => void
}) {
  return (
    <DialogContent showCloseButton={false} className="gap-6 p-6 sm:max-w-3xl">
      <DialogHeader>
        <DialogTitle className="text-xl font-semibold">Round {roundNumber} network</DialogTitle>
        <DialogDescription>Starting network and edge capacities.</DialogDescription>
      </DialogHeader>
      <div className="flex min-h-[320px] items-center justify-center rounded-lg border bg-background p-4">
        {generating || graph === null ? (
          <p className="flex flex-col items-center gap-2 text-sm text-muted-foreground">
            <RotateCw aria-hidden className="size-5 motion-safe:animate-spin" />
            Generating a problem…
          </p>
        ) : (
          <NetworkDiagram graph={graph} size="large" />
        )}
      </div>
      <DialogFooter className="-mx-6 -mb-6 gap-2 px-6 sm:justify-between">
        <Button type="button" variant="outline" className="h-11 px-4" disabled={generating} onClick={onRegenerate}>
          <RotateCw aria-hidden />
          Regenerate
        </Button>
        <DialogClose asChild>
          <Button type="button" variant="outline" className="h-11 px-5">Close</Button>
        </DialogClose>
      </DialogFooter>
    </DialogContent>
  )
}
