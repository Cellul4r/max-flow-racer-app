import { useRef } from 'react'
import { RotateCw, TriangleAlert } from 'lucide-react'
import type { Graph } from '@/api/generated/models'
import { useGenerateProblemPreview } from '@/api/generated/problems/problems'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { phoneSheet } from '@/features/gameplay/phoneSheet'
import { difficulties } from '@/lib/difficulties'

type Difficulty = (typeof difficulties)[number]['value']

/** Asks for a level, and gets a new network of it from the server. The old one stays until the new one is here. */
export function NewNetwork({ open, onOpenChange, clears, onNetwork, whenGone }: {
  open: boolean
  onOpenChange: (open: boolean) => void
  /** The player has something here that a new network clears. */
  clears: boolean
  onNetwork: (graph: Graph) => void
  /** Takes the keyboard focus when the button that opened this is gone. */
  whenGone: () => HTMLElement | null
}) {
  // Without a connection it would wait for one, and the player would see nothing happen.
  const { mutate, reset, isPending, isError, data, variables } = useGenerateProblemPreview({ mutation: { networkMode: 'always' } })
  const opener = useRef<HTMLElement>(null)
  const asked = variables?.data.difficulty
  const failed = isError || (data !== undefined && !data.graph)

  function ask(difficulty: Difficulty) {
    if (isPending) return
    mutate({ data: { difficulty } }, { onSuccess: ({ graph }) => { if (graph) onNetwork(graph) } })
  }

  function change(next: boolean) {
    // A network that still arrives after this is dropped.
    if (!next && isPending) reset()
    onOpenChange(next)
  }

  return (
    <Dialog open={open} onOpenChange={change}>
      <DialogContent
        className={phoneSheet}
        onOpenAutoFocus={() => { opener.current = document.activeElement as HTMLElement }}
        onCloseAutoFocus={event => {
          event.preventDefault()
          reset()
          const back = opener.current?.isConnected ? opener.current : whenGone()
          back?.focus({ preventScroll: true })
        }}
      >
        <DialogHeader>
          <DialogTitle className="text-lg font-semibold">New network</DialogTitle>
          <DialogDescription>{clears ? 'Choose a level. Your moves here are cleared.' : 'Choose a level.'}</DialogDescription>
        </DialogHeader>
        <div className="grid gap-2">
          {difficulties.map(({ value, label, hint }) => {
            const loading = isPending && asked === value
            return (
              <Button
                key={value}
                type="button"
                variant="outline"
                className="h-14 justify-between px-4 text-base font-semibold"
                aria-busy={loading}
                disabled={isPending && !loading}
                onClick={() => ask(value)}
              >
                {label}
                {loading
                  ? <RotateCw aria-hidden className="size-5 text-muted-foreground motion-safe:animate-spin" />
                  : <span className="text-sm font-normal text-muted-foreground">{hint}</span>}
              </Button>
            )
          })}
        </div>
        {failed && asked ? (
          <div role="alert" className="flex items-center gap-3 text-sm text-destructive">
            <TriangleAlert aria-hidden className="size-4 shrink-0" />
            <p className="flex-1">A new network couldn't be loaded. Yours is still here.</p>
            <Button type="button" variant="outline" className="h-11 px-4 text-foreground" onClick={() => ask(asked)}>Try again</Button>
          </div>
        ) : null}
      </DialogContent>
    </Dialog>
  )
}
