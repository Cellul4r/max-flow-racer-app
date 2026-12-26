import { useQueryClient } from '@tanstack/react-query'
import { getGetGameSessionQueryKey, useEndRound } from '@/api/generated/live-sessions/live-sessions'
import {
  AlertDialog,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from '@/components/ui/alert-dialog'
import { Button } from '@/components/ui/button'
import { useDialogClose } from '@/components/ui/useDialogClose'
import { useLastValue } from '@/lib/useLastValue'

/** Asked before the host ends a round early, because players still solving get nothing for it (FR-048). */
export function EndRoundDialog({ sessionId, roundNumber, ended, consequence, onClosed }: {
  sessionId: number
  roundNumber: number
  /** The round is over, so there is nothing left to ask. */
  ended: boolean
  /** What ending the round now does to the players. */
  consequence: string
  onClosed: () => void
}) {
  const { open, close, onCloseAutoFocus } = useDialogClose(onClosed)
  const queryClient = useQueryClient()
  const endRound = useEndRound({
    mutation: { onSuccess: session => queryClient.setQueryData(getGetGameSessionQueryKey(sessionId), session) },
  })

  if (ended && open) close()
  // The question keeps its words while it closes.
  const text = useLastValue(ended ? null : consequence) ?? consequence

  return (
    <AlertDialog open={open} onOpenChange={isOpen => { if (!isOpen && !endRound.isPending) close() }}>
      <AlertDialogContent onCloseAutoFocus={onCloseAutoFocus}>
        <AlertDialogHeader>
          <AlertDialogTitle>End round {roundNumber} now?</AlertDialogTitle>
          <AlertDialogDescription>{text}</AlertDialogDescription>
        </AlertDialogHeader>
        {endRound.isError ? (
          <p role="alert" className="rounded-lg border border-(--destructive-border) bg-(--destructive-surface) px-3 py-2 text-sm text-destructive">
            The round couldn&apos;t be ended. Try again.
          </p>
        ) : null}
        <AlertDialogFooter>
          <AlertDialogCancel className="h-11" disabled={endRound.isPending}>Cancel</AlertDialogCancel>
          <Button
            type="button"
            variant="destructive"
            className="h-11"
            disabled={endRound.isPending || !open}
            onClick={() => endRound.mutate({ sessionId, roundNumber })}
          >
            {endRound.isPending ? 'Ending…' : 'End round'}
          </Button>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  )
}
