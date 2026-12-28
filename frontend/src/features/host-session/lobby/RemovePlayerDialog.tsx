import { useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import {
  getListLobbyPlayersQueryKey,
  useRemoveLobbyPlayer,
} from '@/api/generated/live-sessions/live-sessions'
import type { ApiErrorResponse, HostLobbyPlayerResponse } from '@/api/generated/models'
import { ApiError } from '@/api/http'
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

/** Confirmation dialog for removing a player from the lobby before round 1 starts (FR-034). */
export function RemovePlayerDialog({
  sessionId,
  player,
  onClose,
}: {
  sessionId: number
  player: HostLobbyPlayerResponse
  onClose: () => void
}) {
  const { open, close, onCloseAutoFocus } = useDialogClose(onClose)
  const queryClient = useQueryClient()
  const remove = useRemoveLobbyPlayer()
  const [error, setError] = useState<string | null>(null)

  const confirm = async () => {
    setError(null)
    try {
      await remove.mutateAsync({ sessionId, playerId: player.playerId })
      queryClient.setQueryData<HostLobbyPlayerResponse[]>(getListLobbyPlayersQueryKey(sessionId), previous =>
        (previous ?? []).filter(entry => entry.playerId !== player.playerId),
      )
      close()
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 404) {
        queryClient.setQueryData<HostLobbyPlayerResponse[]>(getListLobbyPlayersQueryKey(sessionId), previous =>
          (previous ?? []).filter(entry => entry.playerId !== player.playerId),
        )
        close()
        return
      }
      if (caught instanceof ApiError && caught.status === 409) {
        const message = (caught.body as ApiErrorResponse | undefined)?.message
        setError(message || 'Players cannot be removed once the first round has started.')
        return
      }
      setError("This player couldn't be removed. Try again.")
    }
  }

  return (
    <AlertDialog open={open} onOpenChange={isOpen => { if (!isOpen && !remove.isPending) close() }}>
      <AlertDialogContent onCloseAutoFocus={onCloseAutoFocus}>
        <AlertDialogHeader>
          <AlertDialogTitle>Remove &ldquo;{player.nickname}&rdquo; from the game?</AlertDialogTitle>
          <AlertDialogDescription>
            They can join again with the PIN as a new player.
          </AlertDialogDescription>
        </AlertDialogHeader>
        {error ? (
          <p role="alert" className="rounded-lg border border-(--destructive-border) bg-(--destructive-surface) px-3 py-2 text-sm text-destructive">
            {error}
          </p>
        ) : null}
        <AlertDialogFooter>
          <AlertDialogCancel className="h-11" disabled={remove.isPending}>Cancel</AlertDialogCancel>
          <Button
            type="button"
            variant="destructive"
            className="h-11"
            disabled={remove.isPending || !open}
            onClick={() => void confirm()}
          >
            {remove.isPending ? 'Removing…' : 'Remove player'}
          </Button>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  )
}
