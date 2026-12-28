import type { GameSessionResponse } from '@/api/generated/models'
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
import { useDialogClose } from '@/components/ui/useDialogClose'
import { useLastValue } from '@/lib/useLastValue'
import { formatJoinCode, HOST_AWAY_LIMIT_MINUTES } from '../format'

/**
 * Asked before the host leaves an unfinished game (FR-104, FR-107). Leaving only closes this page:
 * nothing is sent to the server, which notices the host is away and closes the game after 7 minutes
 * (FR-109). Ending the game at once is `EndGameDialog`.
 */
export function ExitGameDialog({ session, onStay, onExit }: {
  session: GameSessionResponse
  /** The dialog has closed and the host is still here. */
  onStay: () => void
  onExit: () => void
}) {
  const { open, close, onCloseAutoFocus } = useDialogClose(onStay)

  // The game may end while the question is open. It keeps its words while it closes.
  const finished = session.state === 'FINISHED'
  if (finished && open) close()
  const { title, ending, facts } = whatHappens(useLastValue(finished ? null : session) ?? session)

  return (
    <AlertDialog open={open} onOpenChange={isOpen => { if (!isOpen) close() }}>
      <AlertDialogContent onCloseAutoFocus={onCloseAutoFocus} className="data-[size=default]:max-w-[calc(100%-2rem)] data-[size=default]:sm:max-w-md">
        <AlertDialogHeader className="place-items-start text-left">
          <AlertDialogTitle>{title}</AlertDialogTitle>
          <AlertDialogDescription asChild>
            <div className="grid gap-2">
              <p className="font-medium text-foreground">Come back within {HOST_AWAY_LIMIT_MINUTES} minutes, or the game will end{ending}.</p>
              <ul className="grid list-disc gap-1.5 pl-5">
                {facts.map(fact => <li key={fact}>{fact}</li>)}
                <li>
                  To come back, use your browser&apos;s Back button. Choosing Host live again starts a
                  separate game with a new PIN.
                </li>
              </ul>
            </div>
          </AlertDialogDescription>
        </AlertDialogHeader>
        <AlertDialogFooter>
          <AlertDialogCancel className="h-11 px-4">Stay here</AlertDialogCancel>
          <AlertDialogAction className="h-11 px-4" onClick={onExit}>Exit to My games</AlertDialogAction>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  )
}

function whatHappens(session: GameSessionResponse): { title: string; ending: string; facts: string[] } {
  const rounds = session.rounds.toSorted((a, b) => a.roundNumber - b.roundNumber)
  const running = rounds.find(round => round.state === 'COUNTDOWN' || round.state === 'ACTIVE')
  const next = rounds.find(round => round.state === 'PENDING')
  const nextWaits = next ? [`Round ${next.roundNumber} won't start until you come back and start it.`] : []

  if (session.state === 'LOBBY') {
    return {
      title: 'Exit this lobby?',
      ending: '',
      facts: [`Until then, players stay in the lobby and PIN ${formatJoinCode(session.joinCode)} still works.`, ...nextWaits],
    }
  }
  if (running) {
    return {
      title: `Exit while round ${running.roundNumber} is running?`,
      // A running round is never cut short, however long the host is away.
      ending: ` after round ${running.roundNumber}`,
      facts: [
        `Round ${running.roundNumber} keeps running. It ends when time is up or everyone has finished.`,
        ...nextWaits,
      ],
    }
  }
  return { title: 'Exit this game?', ending: '', facts: ['Results so far are kept.', ...nextWaits] }
}
