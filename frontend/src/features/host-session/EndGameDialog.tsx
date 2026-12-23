import { useQueryClient } from '@tanstack/react-query'
import { getGetGameSessionQueryKey, useEndGame } from '@/api/generated/live-sessions/live-sessions'
import type { GameSessionResponse } from '@/api/generated/models'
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

/**
 * Asked before the host ends an unfinished game for everyone (FR-101). A running round ends with it
 * (owner, 2026-12-23). The host stays on the page, which then says that the game has ended.
 */
export function EndGameDialog({ session, onClosed }: { session: GameSessionResponse; onClosed: () => void }) {
  const { open, close, onCloseAutoFocus } = useDialogClose(onClosed)
  const queryClient = useQueryClient()
  const endGame = useEndGame({
    mutation: { onSuccess: ended => queryClient.setQueryData(getGetGameSessionQueryKey(session.id), ended) },
  })

  // A finished game has nothing left to ask. The question keeps its words while it closes.
  const finished = session.state === 'FINISHED'
  if (finished && open) close()
  const asked = useLastValue(finished ? null : session) ?? session
  const running = asked.rounds.find(round => round.state === 'COUNTDOWN' || round.state === 'ACTIVE')

  return (
    <AlertDialog open={open} onOpenChange={isOpen => { if (!isOpen && !endGame.isPending) close() }}>
      <AlertDialogContent onCloseAutoFocus={onCloseAutoFocus}>
        <AlertDialogHeader>
          <AlertDialogTitle>End this game for everyone?</AlertDialogTitle>
          <AlertDialogDescription>
            {running
              ? `Round ${running.roundNumber} ends now too, and players still solving get 0 points for it.`
              : 'The game closes now.'} This can&apos;t be undone.
          </AlertDialogDescription>
        </AlertDialogHeader>
        {endGame.isError ? (
          <p role="alert" className="rounded-lg border border-(--destructive-border) bg-(--destructive-surface) px-3 py-2 text-sm text-destructive">
            The game couldn&apos;t be ended. Try again.
          </p>
        ) : null}
        <AlertDialogFooter>
          <AlertDialogCancel className="h-11" disabled={endGame.isPending}>Cancel</AlertDialogCancel>
          <Button
            type="button"
            variant="destructive"
            className="h-11"
            disabled={endGame.isPending || !open}
            onClick={() => endGame.mutate({ id: session.id })}
          >
            {endGame.isPending ? 'Ending…' : 'End game'}
          </Button>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  )
}
