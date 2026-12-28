import { useEffect, useRef } from 'react'
import type { ReactNode, Ref } from 'react'
import { Button } from '@/components/ui/button'
import { cn } from '@/lib/utils'
import { visibleHistory } from '../rules/attempt'
import type { Attempt } from '../rules/attempt'

/**
 * The editor's place. While the player looks back, the editor waits there out of sight with everything
 * typed in it, and `preview` shows instead: alone on a phone, and over it on a computer, where the
 * editor keeps its space so that nothing below moves.
 */
export function EditorPlace({ preview, inUse, children }: {
  preview: ReactNode
  /** The player has begun something in the editor, so the keyboard goes back to it afterwards. */
  inUse: boolean
  children: ReactNode
}) {
  const editor = useRef<HTMLDivElement>(null)
  const lookingBack = Boolean(preview)
  const wasLookingBack = useRef(false)
  useEffect(() => {
    if (wasLookingBack.current && !lookingBack && inUse && document.activeElement === document.body) editor.current?.focus({ preventScroll: true })
    wasLookingBack.current = lookingBack
  }, [lookingBack, inUse])
  return (
    <div className="relative flex min-h-0 flex-col md:shrink-0">
      <div
        ref={editor}
        tabIndex={-1}
        inert={lookingBack}
        // Without a transition, or the buttons would fade out after everything else is gone.
        className={cn('flex min-h-0 flex-col outline-none', lookingBack && 'max-md:hidden md:invisible md:**:transition-none')}
      >
        {children}
      </div>
      {preview}
    </div>
  )
}

/** Whose numbers show while the player looks at an earlier network, and the ways on from there. */
export function MovePreview({ attempt, step, saving = false, onBack, onContinue, ref }: {
  attempt: Attempt
  /** The move whose numbers show, null for the start. */
  step: number | null
  /** An answer takes long. */
  saving?: boolean
  onBack: () => void
  /** Makes that move the current one. */
  onContinue: () => void
  ref?: Ref<HTMLElement>
}) {
  const number = visibleHistory(attempt).find(move => move.step === step)?.number
  const canContinue = attempt.status === 'SOLVING' && step !== attempt.head
  return (
    <section
      ref={ref}
      tabIndex={-1}
      aria-label="Looking back"
      // As high as the editor's first step, on a computer also with a message in it.
      className="flex h-25 shrink-0 flex-col justify-between bg-accent px-3 pb-2 text-accent-foreground outline-none max-md:rounded-t-2xl max-md:border-t max-md:shadow-[0_-6px_24px_var(--shadow-soft)] md:absolute md:inset-0 md:h-auto md:max-h-42 md:min-h-30 md:px-5 md:pb-4"
    >
      <p role="status" className="flex flex-1 items-center text-[15px] leading-snug font-medium">
        {number === undefined ? 'This is the network before your first move.' : `This is your network after move ${number}.`}
      </p>
      <div className="flex gap-2">
        <Button type="button" variant="outline" className="h-11 flex-1 px-2.5" onClick={onBack}>{canContinue ? 'Back to current' : 'Back'}</Button>
        {canContinue ? <Button type="button" className="h-11 flex-1 px-2.5" onClick={onContinue}>{saving ? 'Saving…' : 'Continue from here'}</Button> : null}
      </div>
    </section>
  )
}
