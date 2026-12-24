import { lazy, Suspense, useState } from 'react'
import { House, RotateCcw, Users } from 'lucide-react'
import { Link, useSearchParams } from 'react-router'
import type { MoveRequest } from '@/api/generated/models'
import { ThemeToggle } from '@/components/layout/ThemeToggle'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle, DialogTrigger } from '@/components/ui/dialog'
import { currentSnapshot, startAttempt, submitMove, undo } from '@/features/gameplay/attempt'
import { BoardFrame } from '@/features/gameplay/BoardFrame'
import { EdgeLegend } from '@/features/gameplay/EdgeLegend'
import { MoveEditor } from '@/features/gameplay/MoveEditor'
import { MoveCount, MoveList } from '@/features/gameplay/MoveList'
import type { Mode } from '@/features/gameplay/moves'
import { Question } from '@/features/gameplay/Question'
import { useMove } from '@/features/gameplay/useMove'
import { cn } from '@/lib/utils'
import { openedNetwork } from './exampleNetwork'
import { FinalCheck } from './FinalCheck'
import { useFinalSubmission } from './useFinalSubmission'

const FlowCanvas = lazy(() => import('@/features/gameplay/FlowCanvas').then(module => ({ default: module.FlowCanvas })))

const MODES: Record<Mode, string> = { GUIDED: 'Guided', CHALLENGE: 'Challenge' }
const NOT_SAVED = "Practice isn't saved. A refresh starts over."

/** Practice on one network, checked in the browser. The board, the editor and their rules are the ones of a real round. */
export function Playground() {
  const [search] = useSearchParams()
  const [attempt, setAttempt] = useState(() => startAttempt(openedNetwork(search.get('network')), 'GUIDED'))
  const { graph, mode } = attempt
  const move = useMove(attempt, saveMove)
  const submission = useFinalSubmission(attempt, move.path !== null, setAttempt)
  const [showZero, setShowZero] = useState(false)
  const [movesOpen, setMovesOpen] = useState(false)
  // The mode to start over in, while the player is asked about it.
  const [restart, setRestart] = useState<Mode | null>(null)
  const finished = attempt.status !== 'SOLVING'

  function saveMove(request: MoveRequest) {
    const result = submitMove(attempt, request)
    if ('problem' in result) return result.problem
    setAttempt(result.attempt)
    return null
  }

  function undoLast() {
    setMovesOpen(false)
    move.dropNumbers(() => {
      const result = undo(attempt)
      if ('problem' in result) return
      submission.close()
      setAttempt(result.attempt)
      move.clear('Move undone.')
    })
  }

  function startOver(next: Mode) {
    submission.reset()
    setAttempt(startAttempt(graph, next))
    move.clear()
    setRestart(null)
  }

  /** Asks first when there is something to lose. */
  function askToStartOver(next: Mode) {
    if (attempt.steps.length > 0 || move.path !== null || submission.dirty) setRestart(next)
    else startOver(next)
  }

  const modeSwitch = (after?: () => void) => (
    <ModeSwitch mode={mode} onChange={next => { after?.(); if (next !== mode) askToStartOver(next) }} />
  )
  const submitButton = (className: string) => (
    <Button type="button" variant="outline" className={className} disabled={move.path !== null || finished} onClick={submission.open}>Submit solution</Button>
  )

  return (
    <>
      <BoardFrame
        title="Playground"
        mode={MODES[mode]}
        half={submission.stage !== null}
        menu={close => (
          <>
            {modeSwitch(close)}
            <Button type="button" variant="ghost" className={menuItem} onClick={() => { close(); askToStartOver(mode) }}><RotateCcw aria-hidden className="size-5" />Start again</Button>
            <ThemeToggle showLabel className={menuItem} />
            <Button asChild variant="ghost" className={menuItem}><Link to="/join"><Users aria-hidden className="size-5" />Join game</Link></Button>
            <Button asChild variant="ghost" className={menuItem}><Link to="/"><House aria-hidden className="size-5" />Home</Link></Button>
            <p className="px-2 pt-1 pb-1.5 text-[13px] text-muted-foreground">{NOT_SAVED}</p>
          </>
        )}
        tools={(
          <>
            {modeSwitch()}
            <Button type="button" variant="ghost" className="h-11 px-3" onClick={() => askToStartOver(mode)}>Start again</Button>
            <Button asChild variant="tonal" className="h-11 px-4"><Link to="/join">Join game</Link></Button>
            <ThemeToggle />
          </>
        )}
        moves={(
          <Dialog open={movesOpen} onOpenChange={setMovesOpen}>
            <DialogTrigger asChild>
              <Button type="button" variant="ghost" className="h-11 gap-1.5 px-2">Moves <MoveCount attempt={attempt} /></Button>
            </DialogTrigger>
            <DialogContent className="p-5 max-sm:top-auto max-sm:bottom-0 max-sm:max-w-full max-sm:translate-y-0 max-sm:rounded-b-none max-sm:pb-[max(1.25rem,env(safe-area-inset-bottom))] max-sm:motion-safe:[--dialog-away:translateY(100%)]">
              <DialogHeader>
                <DialogTitle className="text-lg font-semibold">Your moves</DialogTitle>
                <DialogDescription className="sr-only">The moves you saved, the first one on top.</DialogDescription>
              </DialogHeader>
              <MoveList attempt={attempt} onUndo={undoLast} />
            </DialogContent>
          </Dialog>
        )}
        board={(
          <Suspense fallback={<div role="status" className="grid h-full place-items-center text-sm text-muted-foreground">Opening your network…</div>}>
            <FlowCanvas
              graph={graph} snapshot={currentSnapshot(attempt)} showZero={showZero} mode={submission.stage ?? 'augment'}
              path={move.path} locked={finished} selectedNodes={submission.nodes} selectedEdges={submission.edges}
              onNode={submission.stage ? submission.toggleNode : move.tapNode}
              onEdge={submission.stage ? id => submission.toggleEdge(Number(id)) : move.tapEdge}
            />
          </Suspense>
        )}
        legend={<EdgeLegend original={submission.stage === 'cut'} showZero={showZero} onShowZero={setShowZero} />}
        editor={submission.stage ? <FinalCheck attempt={attempt} submission={submission} /> : <MoveEditor move={move} whenIdle={submitButton('h-11 px-3 md:hidden')} />}
        more={(
          <>
            {submission.stage ? null : (
              <div className="px-5 pb-5">
                {submitButton('h-11 w-full')}
                {move.path ? <p className="mt-2 text-sm text-muted-foreground">Record your current move or clear its path before checking your final solution.</p> : null}
              </div>
            )}
            <section aria-labelledby="your-moves" className="grid gap-3 border-t p-5">
              <h2 id="your-moves" className="flex items-center gap-2 font-semibold">Your moves <MoveCount attempt={attempt} /></h2>
              <MoveList attempt={attempt} onUndo={undoLast} />
              <p className="text-[13px] text-muted-foreground">{NOT_SAVED}</p>
            </section>
          </>
        )}
      />
      <Question
        ask={restart ? {
          title: restart === mode ? 'Start again?' : `Switch to ${MODES[restart]}?`,
          text: 'Your moves are cleared. The network stays the same.',
          stay: 'Cancel', go: restart === mode ? 'Start again' : 'Switch', onGo: () => startOver(restart),
        } : null}
        onStay={() => setRestart(null)}
      />
    </>
  )
}

const menuItem = 'h-11 w-full justify-start gap-3 px-2 text-[15px]'

function ModeSwitch({ mode, onChange }: { mode: Mode; onChange: (mode: Mode) => void }) {
  return (
    <div role="group" aria-label="Mode" className="flex rounded-lg bg-muted p-1 max-md:mb-1">
      {(Object.keys(MODES) as Mode[]).map(each => (
        <button
          key={each}
          type="button"
          aria-pressed={each === mode}
          onClick={() => onChange(each)}
          className={cn(
            'h-11 flex-1 cursor-pointer rounded-md px-3 text-sm font-semibold outline-none focus-visible:ring-3 focus-visible:ring-ring/50 md:h-10 md:px-4',
            each === mode ? 'bg-card text-primary shadow-sm hover:text-primary-hover' : 'text-muted-foreground hover:bg-interactive-hover hover:text-foreground active:bg-interactive-pressed',
          )}
        >
          {MODES[each]}
        </button>
      ))}
    </div>
  )
}
