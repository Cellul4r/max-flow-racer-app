import { useQueryClient } from '@tanstack/react-query'
import { Trash2 } from 'lucide-react'
import {
  getGetGameConfigurationQueryKey,
  getListGameConfigurationsQueryKey,
  useDeleteGameConfiguration,
} from '@/api/generated/game-configurations/game-configurations'
import type { GameConfigurationResponse } from '@/api/generated/models'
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

/**
 * Confirms and deletes one game. Mount it only while a game is chosen, so each opening starts
 * with a fresh request state. Sessions already launched from the game keep their own copy (FR-018).
 */
export function DeleteGameDialog({ game, onClose, onDeleted }: {
  game: GameConfigurationResponse
  /** The dialog has closed, with or without deleting. */
  onClose: () => void
  /** The game is gone (also when it was already deleted elsewhere). */
  onDeleted: () => void
}) {
  const { open, close, onCloseAutoFocus } = useDialogClose(onClose)
  const queryClient = useQueryClient()
  const remove = useDeleteGameConfiguration({
    mutation: {
      onSettled: (_data, error) => {
        // A 404 means the game is already gone (for example, deleted in another tab): the goal is met.
        if (error && !(error instanceof ApiError && error.status === 404)) return
        onDeleted()
        close()
        void queryClient.invalidateQueries({ queryKey: getListGameConfigurationsQueryKey() })
        queryClient.removeQueries({ queryKey: getGetGameConfigurationQueryKey(game.id) })
      },
    },
  })
  const failed = remove.isError && !(remove.error instanceof ApiError && remove.error.status === 404)

  return (
    <AlertDialog open={open} onOpenChange={isOpen => { if (!isOpen && !remove.isPending) close() }}>
      <AlertDialogContent onCloseAutoFocus={onCloseAutoFocus}>
        <AlertDialogHeader>
          <AlertDialogTitle>Delete "{game.title}"?</AlertDialogTitle>
          <AlertDialogDescription>
            Its rounds are deleted too. Games already running from it keep going.
          </AlertDialogDescription>
        </AlertDialogHeader>
        {failed && (
          <p role="alert" className="rounded-md bg-(--destructive-surface) px-3 py-2 text-sm text-destructive">
            The game couldn't be deleted. Try again.
          </p>
        )}
        <AlertDialogFooter>
          <AlertDialogCancel className="h-11 px-4" disabled={remove.isPending}>Cancel</AlertDialogCancel>
          {/* A plain button, not AlertDialogAction, so the dialog stays open while deleting and after a failure. */}
          <Button
            variant="destructive"
            className="h-11 px-4"
            disabled={remove.isPending || !open}
            onClick={() => remove.mutate({ id: game.id })}
          >
            <Trash2 aria-hidden />
            {remove.isPending ? 'Deleting…' : 'Delete game'}
          </Button>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  )
}
