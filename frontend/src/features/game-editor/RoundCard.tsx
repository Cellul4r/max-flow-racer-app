import { useEffect, useId, useRef, useState } from 'react'
import { useFormState, useWatch, type Control } from 'react-hook-form'
import { Eye, RotateCw, Trash2, TriangleAlert } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Dialog, DialogTrigger } from '@/components/ui/dialog'
import { NetworkDiagram } from '@/components/network/NetworkDiagram'
import { FieldError } from '@/components/form/FieldError'
import { errorId, fieldId } from '@/components/form/fieldIds'
import { PreviewDialog } from './PreviewDialog'
import { TimeLimitField } from './TimeLimitField'
import type { GameFormValues } from './form'
import type { Generation } from './useRoundProblems'

/** One round: its problem's thumbnail on the left; its number, time limit and actions on the right. */
export function RoundCard({ control, index, generation, onRegenerate, onRemove }: {
  control: Control<GameFormValues>
  index: number
  generation: Generation | undefined
  onRegenerate: () => void
  /** Left out while this is the game's only round. */
  onRemove?: () => void
}) {
  const number = index + 1
  const headingId = useId()
  const problemName = `rounds.${index}.problem` as const
  const problem = useWatch({ control, name: problemName })
  const { errors } = useFormState({ control, name: problemName })
  const problemError = errors.rounds?.[index]?.problem?.message
  const generating = generation === 'generating' || (problem === null && generation === undefined)
  const failed = generation === 'failed'
  const [confirmingRemove, setConfirmingRemove] = useState(false)
  const removeTriggerRef = useRef<HTMLButtonElement>(null)
  const cancelRemoveRef = useRef<HTMLButtonElement>(null)
  const askingRemove = confirmingRemove && Boolean(onRemove)

  useEffect(() => {
    if (askingRemove) cancelRemoveRef.current?.focus()
  }, [askingRemove])

  const cancelRemove = () => {
    setConfirmingRemove(false)
    queueMicrotask(() => removeTriggerRef.current?.focus())
  }

  return (
    <div
      role="group"
      id={fieldId(problemName)}
      tabIndex={-1}
      aria-labelledby={headingId}
      aria-describedby={problemError ? errorId(problemName) : undefined}
      className="grid gap-4 rounded-xl border bg-card p-4 outline-none focus-visible:ring-3 focus-visible:ring-ring/50 sm:grid-cols-[240px_1fr] data-[invalid=true]:border-destructive"
      data-invalid={problemError ? true : undefined}
    >
      <div className="grid content-start gap-2">
        <div className="flex h-[140px] items-center justify-center overflow-hidden rounded-lg border bg-background p-2">
          {generating ? (
            <p className="flex flex-col items-center gap-2 text-sm text-muted-foreground">
              <RotateCw aria-hidden className="size-5 motion-safe:animate-spin" />
              Generating a problem…
            </p>
          ) : problem === null ? (
            <div className="flex flex-col items-center gap-2 text-center text-sm">
              <p className="flex items-center gap-1.5 text-destructive">
                <TriangleAlert aria-hidden className="size-4" />
                This problem couldn't be generated.
              </p>
              <Button type="button" variant="outline" className="h-11 px-4" onClick={onRegenerate}>Try again</Button>
            </div>
          ) : (
            <NetworkDiagram graph={problem.graph} className="max-h-full motion-safe:animate-in motion-safe:fade-in motion-safe:duration-200" />
          )}
        </div>
      </div>

      <div className="flex flex-col justify-between gap-4">
        <div className="flex flex-wrap items-center justify-between gap-4">
          <h3 id={headingId} className="text-base font-semibold">Round {number}</h3>
          <TimeLimitField control={control} index={index} />
        </div>
        <FieldError name={problemName} message={problemError} />
        {failed && problem !== null ? (
          <p className="flex flex-wrap items-center gap-x-3 gap-y-1 text-sm text-destructive">
            <TriangleAlert aria-hidden className="size-4" />
            A new problem couldn't be generated.
            <Button type="button" variant="link" className="h-11 px-0" onClick={onRegenerate}>Try again</Button>
          </p>
        ) : null}
        {askingRemove ? (
          <div
            role="group"
            aria-label={`Confirm removing round ${number}`}
            onKeyDown={event => {
              if (event.key === 'Escape') {
                event.preventDefault()
                event.stopPropagation()
                cancelRemove()
              }
            }}
            className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-(--destructive-border) bg-(--destructive-surface) px-3.5 py-2.5"
          >
            <p className="text-sm font-medium text-foreground">Remove round {number}?</p>
            <div className="flex flex-wrap items-center gap-2">
              <Button
                ref={cancelRemoveRef}
                type="button"
                variant="outline"
                className="h-11 px-3.5"
                onClick={cancelRemove}
              >
                Cancel
              </Button>
              <Button
                type="button"
                variant="destructive"
                className="h-11 px-3.5"
                onClick={() => {
                  setConfirmingRemove(false)
                  onRemove?.()
                }}
              >
                Remove round
              </Button>
            </div>
          </div>
        ) : (
          <div className="flex flex-wrap items-center gap-2">
            <Dialog>
              <DialogTrigger asChild>
                <Button type="button" variant="outline" className="h-11 px-4" disabled={problem === null}>
                  <Eye aria-hidden />
                  Preview
                </Button>
              </DialogTrigger>
              <PreviewDialog roundNumber={number} graph={problem?.graph ?? null} generating={generating} onRegenerate={onRegenerate} />
            </Dialog>
            <Button type="button" variant="outline" className="h-11 px-4" disabled={generating} onClick={onRegenerate}>
              <RotateCw aria-hidden />
              Regenerate
            </Button>
            {onRemove ? (
              <Button
                ref={removeTriggerRef}
                type="button"
                variant="ghost"
                className="h-11 px-3 text-muted-foreground hover:bg-(--destructive-surface) hover:text-destructive sm:ml-auto"
                onClick={() => setConfirmingRemove(true)}
              >
                <Trash2 aria-hidden />
                Remove round
              </Button>
            ) : null}
          </div>
        )}
      </div>
    </div>
  )
}
