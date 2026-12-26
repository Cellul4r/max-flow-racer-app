import { useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { LogOut } from 'lucide-react'
import { getGetMyLobbyQueryKey, useLeaveLobby } from '@/api/generated/live-sessions/live-sessions'
import {
  AlertDialog,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
  AlertDialogTrigger,
} from '@/components/ui/alert-dialog'
import { Button } from '@/components/ui/button'

/**
 * "Leave" and its question (FR-113). Leaving frees the player's place and nickname, and this
 * browser forgets its seat. The page shows it only in the lobby, so the question goes away with it
 * when the first round starts.
 */
export function LeaveGame({ onLeft }: { onLeft: () => void }) {
  const [open, setOpen] = useState(false)
  const queryClient = useQueryClient()
  const leave = useLeaveLobby({
    mutation: {
      onSuccess: onLeft,
      // The round may have started a moment ago, and then the page has to show it.
      onError: () => queryClient.invalidateQueries({ queryKey: getGetMyLobbyQueryKey() }),
    },
  })

  const changeOpen = (next: boolean) => {
    if (leave.isPending) return
    if (next) leave.reset()
    setOpen(next)
  }

  return (
    <AlertDialog open={open} onOpenChange={changeOpen}>
      <AlertDialogTrigger asChild>
        <Button type="button" variant="ghost" className="h-11 px-3">
          <LogOut aria-hidden />
          Leave
        </Button>
      </AlertDialogTrigger>
      <AlertDialogContent>
        <AlertDialogHeader>
          <AlertDialogTitle>Leave this game?</AlertDialogTitle>
          <AlertDialogDescription>
            Your place opens up for someone else. To come back, enter the PIN again.
          </AlertDialogDescription>
        </AlertDialogHeader>
        {leave.isError ? (
          <p role="alert" className="rounded-lg border border-(--destructive-border) bg-(--destructive-surface) px-3 py-2 text-sm text-destructive">
            You couldn&apos;t leave the game. Try again.
          </p>
        ) : null}
        <AlertDialogFooter>
          <AlertDialogCancel className="h-11" disabled={leave.isPending}>Cancel</AlertDialogCancel>
          <Button type="button" variant="destructive" className="h-11" disabled={leave.isPending} onClick={() => leave.mutate()}>
            {leave.isPending ? 'Leaving…' : 'Leave'}
          </Button>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  )
}
