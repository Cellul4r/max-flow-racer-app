import { useRef } from 'react'
import type { ReactNode } from 'react'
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
import { useLastValue } from '@/lib/useLastValue'

/** `details` shows what the question is about, below its text. */
export type Asked = { title: string; text: string; details?: ReactNode; stay: string; go: string; onGo: () => void }

/** One question with two answers, asked before something can't be undone. It is open while there is something to ask. */
export function Question({ ask, onStay, whenGone }: {
  ask: Asked | null
  onStay: () => void
  /** Takes the keyboard focus when the button that led to the question is gone with the answer. */
  whenGone?: () => HTMLElement | null
}) {
  const shown = useLastValue(ask)
  const opener = useRef<HTMLElement>(null)
  return (
    <AlertDialog open={ask !== null} onOpenChange={open => { if (!open) onStay() }}>
      {shown ? (
        <AlertDialogContent
          onOpenAutoFocus={() => { opener.current = document.activeElement as HTMLElement }}
          onCloseAutoFocus={event => {
            // Radix only knows a button of its own to go back to.
            event.preventDefault()
            const back = opener.current?.isConnected ? opener.current : whenGone?.()
            back?.focus({ preventScroll: true })
          }}
        >
          <AlertDialogHeader>
            <AlertDialogTitle className="text-lg font-semibold">{shown.title}</AlertDialogTitle>
            <AlertDialogDescription>{shown.text}</AlertDialogDescription>
          </AlertDialogHeader>
          {shown.details}
          <AlertDialogFooter>
            <AlertDialogCancel className="h-11 px-4">{shown.stay}</AlertDialogCancel>
            <AlertDialogAction className="h-11 px-4" onClick={shown.onGo}>{shown.go}</AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      ) : null}
    </AlertDialog>
  )
}
