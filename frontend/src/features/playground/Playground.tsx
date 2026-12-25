import { lazy, Suspense, useRef, useState } from 'react'
import { House, RotateCcw, Users } from 'lucide-react'
import { Link, useSearchParams } from 'react-router'
import type { MoveRequest } from '@/api/generated/models'
import { ThemeToggle } from '@/components/layout/ThemeToggle'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle, DialogTrigger } from '@/components/ui/dialog'
import { moveToStep, redo, snapshotAt, startAttempt, submitFinalAnswer, submitMove, undo, visibleHistory } from '@/features/gameplay/attempt'
import type { Attempt, AttemptResult } from '@/features/gameplay/attempt'
import { BoardFrame } from '@/features/gameplay/BoardFrame'
import { EdgeLegend } from '@/features/gameplay/EdgeLegend'
import type { FinalAnswer } from '@/features/gameplay/finalAnswer'
import { FinalAnswerEditor } from '@/features/gameplay/FinalAnswerEditor'
import { MoveEditor } from '@/features/gameplay/MoveEditor'
import { MoveCount, MoveList } from '@/features/gameplay/MoveList'
import { EditorPlace, MovePreview } from '@/features/gameplay/MovePreview'
import type { Mode } from '@/features/gameplay/moves'
import { movePath } from '@/features/gameplay/path'
import { Question } from '@/features/gameplay/Question'
import { useFinalAnswer } from '@/features/gameplay/useFinalAnswer'
import { useMove } from '@/features/gameplay/useMove'
import { cn } from '@/lib/utils'
import { openedNetwork } from './exampleNetwork'
import { PracticeResult } from './PracticeResult'

const FlowCanvas = lazy(() => import('@/features/gameplay/FlowCanvas').then(module => ({ default: module.FlowCanvas })))

const MODES: Record<Mode, string> = { GUIDED: 'Guided', CHALLENGE: 'Challenge' }
const NOT_SAVED = "Practice isn't saved. A refresh starts over."

/** Practice on one network, checked in the browser. The board, the editor and their rules are the ones of a real round. */
export function Playground() {
  const [search] = useSearchParams()
  const [attempt, setAttempt] = useState(() => startAttempt(openedNetwork(search.get('network')), 'GUIDED'))
  const { graph, mode } = attempt
  const move = useMove(attempt, saveMove)
  const answer = useFinalAnswer(attempt, checkAnswer)
  const [showZero, setShowZero] = useState(false)
  const [movesOpen, setMovesOpen] = useState(false)
  // The move the player is looking at; its step is null for the start.
  const [viewed, setViewed] = useState<{ step: number | null } | null>(null)
  const preview = useRef<HTMLElement>(null)
  // The mode to start over in, while the player is asked about it.
  const [restart, setRestart] = useState<Mode | null>(null)
  const finished = attempt.status !== 'SOLVING'
  const viewedMove = visibleHistory(attempt).find(entry => entry.step === viewed?.step)
  // Looking back shows that move's network and path, in place of whatever the player was doing.
  const shows = viewed ? 'augment' : finished ? 'solved' : answer.stage ?? 'augment'
  const viewedPath = viewedMove ? movePath(graph, viewedMove.move) : null

  /** Keeps what an action leads to, or returns why it was refused. */
  function take(result: AttemptResult) {
    if ('problem' in result) return result.problem
    setAttempt(result.attempt)
    return null
  }

  function saveMove(request: MoveRequest) {
    return take(submitMove(attempt, request))
  }

  function checkAnswer(sent: FinalAnswer) {
    return take(submitFinalAnswer(attempt, sent))
  }

  /** Undo, Redo, and "Continue from here": the player goes on from another move in their list. */
  function goTo(action: (attempt: Attempt) => AttemptResult, said: string) {
    setMovesOpen(false)
    move.dropNumbers(() => {
      if (take(action(attempt))) return
      answer.close()
      setViewed(null)
      move.clear(said)
    })
  }

  function lookAt(step: number | null) {
    setMovesOpen(false)
    setViewed({ step })
  }

  function startOver(next: Mode) {
    answer.reset()
    setViewed(null)
    setAttempt(startAttempt(graph, next))
    move.clear()
    setRestart(null)
  }

  /** Asks first when there is something to lose. */
  function askToStartOver(next: Mode) {
    if (attempt.steps.length > 0 || move.path !== null || answer.started) setRestart(next)
    else startOver(next)
  }

  const modeSwitch = (after?: () => void) => (
    <ModeSwitch mode={mode} onChange={next => { after?.(); if (next !== mode) askToStartOver(next) }} />
  )
  const submitButton = (className: string) => (
    <Button type="button" variant="outline" className={className} disabled={move.path !== null || viewed !== null} onClick={answer.open}>Submit solution</Button>
  )

  const moveList = (
    <MoveList attempt={attempt} viewed={viewed} onOpen={lookAt} onUndo={() => goTo(undo, 'Move undone.')} onRedo={() => goTo(redo, 'Move redone.')} />
  )

  return (
    <>
      <BoardFrame
        title="Playground"
        mode={MODES[mode]}
        tall={shows === 'solved'}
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
            <DialogContent
              // At the current move, which may be far down a long list.
              onOpenAutoFocus={event => {
                event.preventDefault()
                ;(event.target as HTMLElement).querySelector<HTMLElement>('[aria-current]')?.focus()
              }}
              onCloseAutoFocus={event => {
                if (!preview.current) return
                event.preventDefault()
                preview.current.focus()
              }}
              className="flex flex-col overflow-hidden p-5 max-sm:top-auto max-sm:bottom-0 max-sm:max-w-full max-sm:translate-y-0 max-sm:rounded-b-none max-sm:pb-[max(1.25rem,env(safe-area-inset-bottom))] max-sm:motion-safe:[--dialog-away:translateY(100%)]"
            >
              <DialogHeader>
                <DialogTitle className="text-lg font-semibold">Your moves</DialogTitle>
                <DialogDescription className="sr-only">The moves you saved, the first one on top. Open one to see its network.</DialogDescription>
              </DialogHeader>
              {moveList}
            </DialogContent>
          </Dialog>
        )}
        board={(
          <Suspense fallback={<div role="status" className="grid h-full place-items-center text-sm text-muted-foreground">Opening your network…</div>}>
            <FlowCanvas
              graph={graph} snapshot={snapshotAt(attempt, viewed ? viewed.step : attempt.head)} showZero={showZero} mode={shows}
              path={viewed ? viewedPath : move.path}
              locked={finished || viewed !== null} selectedNodes={answer.nodes} selectedEdges={answer.edges}
              onNode={shows === 'augment' ? move.tapNode : answer.tapNode}
              onEdge={shows === 'augment' ? move.tapEdge : id => answer.tapEdge(Number(id))}
            />
            {viewed ? <div aria-hidden className="pointer-events-none absolute inset-0 border-2 border-primary" /> : null}
          </Suspense>
        )}
        legend={<EdgeLegend network={shows === 'solved' ? 'solved' : shows === 'cut' ? 'original' : 'residual'} showZero={showZero} onShowZero={setShowZero} />}
        editor={(
          <EditorPlace
            inUse={move.path !== null || answer.stage !== null || finished}
            preview={viewed ? (
              <MovePreview
                ref={preview}
                attempt={attempt}
                step={viewed.step}
                onBack={() => setViewed(null)}
                onContinue={() => goTo(from => moveToStep(from, viewed.step), viewedMove ? `You're now at move ${viewedMove.number}.` : "You're now at the start.")}
              />
            ) : null}
          >
            {finished ? <PracticeResult attempt={attempt} onAgain={() => startOver(mode)} />
              : answer.stage ? <FinalAnswerEditor answer={answer} />
                : <MoveEditor move={move} whenIdle={submitButton('h-11 px-3 md:hidden')} />}
          </EditorPlace>
        )}
        more={(
          <>
            {finished || answer.stage ? null : (
              <div className="px-5 pb-5">
                {submitButton('h-11 w-full')}
                {move.path ? <p className="mt-2 text-sm text-muted-foreground">Save or clear your move first.</p> : null}
              </div>
            )}
            <section aria-labelledby="your-moves" className="grid gap-3 border-t p-5">
              <h2 id="your-moves" className="flex items-center gap-2 font-semibold">Your moves <MoveCount attempt={attempt} /></h2>
              {moveList}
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
