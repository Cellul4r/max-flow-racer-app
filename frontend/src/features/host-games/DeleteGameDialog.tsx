import { useQueryClient } from '@tanstack/react-query'
import { Trash2 } from 'lucide-react'
import {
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

/**
 * Confirms and deletes one game. Mount it only while a game is chosen, so each opening starts
 * with a fresh request state. Sessions already launched from the game keep their own copy (FR-018).
 */
export function DeleteGameDialog({ game, onClose }: { game: GameConfigurationResponse; onClose: () => void }) {
  const queryClient = useQueryClient()
  const remove = useDeleteGameConfiguration({
    mutation: {
      onSettled: (_data, error) => {
        // A 404 means the game is already gone (for example, deleted in another tab): the goal is met.
        if (error && !(error instanceof ApiError && error.status === 404)) return
        void queryClient.invalidateQueries({ queryKey: getListGameConfigurationsQueryKey() })
        onClose()
      },
    },
  })
  const failed = remove.isError && !(remove.error instanceof ApiError && remove.error.status === 404)

  return (
    <AlertDialog open onOpenChange={open => { if (!open && !remove.isPending) onClose() }}>
      <AlertDialogContent>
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
          <AlertDialogCancel disabled={remove.isPending}>Cancel</AlertDialogCancel>
          {/* A plain button, not AlertDialogAction, so the dialog stays open while deleting and after a failure. */}
          <Button
            className="bg-destructive text-white hover:bg-destructive/90 active:bg-destructive/80"
            disabled={remove.isPending}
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
