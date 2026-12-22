import { difficultyLabel } from '@/features/host-games/format'
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from '@/components/ui/alert-dialog'
import type { Difficulty } from './form'

/** Asked before a new difficulty replaces a saved game's problems, which can't be got back. */
export function ChangeDifficultyDialog({ difficulty, onCancel, onConfirm }: {
  difficulty: Difficulty | null
  onCancel: () => void
  onConfirm: () => void
}) {
  return (
    <AlertDialog open={difficulty !== null} onOpenChange={open => { if (!open) onCancel() }}>
      <AlertDialogContent>
        <AlertDialogHeader>
          <AlertDialogTitle>Change difficulty to {difficulty ? difficultyLabel[difficulty] : ''}?</AlertDialogTitle>
          <AlertDialogDescription>Every round gets a new problem.</AlertDialogDescription>
        </AlertDialogHeader>
        <AlertDialogFooter>
          <AlertDialogCancel className="h-11 px-4">Cancel</AlertDialogCancel>
          <AlertDialogAction className="h-11 px-4" onClick={onConfirm}>Change and regenerate</AlertDialogAction>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  )
}
