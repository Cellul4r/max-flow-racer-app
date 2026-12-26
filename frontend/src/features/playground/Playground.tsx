import { lazy, Suspense, useEffect, useRef, useState } from 'react'
import type { Dispatch, SetStateAction } from 'react'
import { House, RotateCcw, TimerReset, Users, Waypoints } from 'lucide-react'
import type { LucideIcon } from 'lucide-react'
import { Link } from 'react-router'
import type { Graph, MoveRequest } from '@/api/generated/models'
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
import { network } from './network'
import { NewNetwork } from './NewNetwork'
import { phoneSheet } from './phoneSheet'
import { PracticeResult } from './PracticeResult'
import { savedPractice, savePractice } from './savedPractice'
import type { Practice } from './savedPractice'
import { isUsed, stopped, unused } from './stopwatch'
import type { Stopwatch } from './stopwatch'
import { StopwatchButton } from './StopwatchButton'

const FlowCanvas = lazy(() => import('@/features/gameplay/FlowCanvas').then(module => ({ default: module.FlowCanvas })))

const MODES: Record<Mode, string> = { GUIDED: 'Guided', CHALLENGE: 'Challenge' }
const KEPT = 'Your practice stays in this tab until you close it.'

const newPractice = (graph: Graph, mode: Mode): Practice => ({ attempt: startAttempt(graph, mode), answer: null, stopwatch: unused })

/**
 * Practice on one network at a time, checked in the browser and kept in its tab. The board, the editor
 * and their rules are the ones of a real round.
 */
export function Playground() {
  const [practice, setPractice] = useState(() => savedPractice() ?? newPractice(network, 'GUIDED'))
  useEffect(() => savePractice(practice), [practice])
  // Counts the new networks. Everything on the board starts afresh with each one.
  const [networks, setNetworks] = useState(0)
  const [choosing, setChoosing] = useState(false)
  const [clears, setClears] = useState(false)

  return (
    <>
      <PracticeBoard
        key={networks}
        practice={practice}
        onChange={setPractice}
        onNewNetwork={somethingToLose => {
          setClears(somethingToLose)
          setChoosing(true)
        }}
      />
      <NewNetwork
        open={choosing}
        onOpenChange={setChoosing}
        clears={clears}
        onNetwork={graph => {
          setPractice(newPractice(graph, practice.attempt.mode))
          setNetworks(networks + 1)
          setChoosing(false)
        }}
        // The new board is there by then, and every path starts at S.
        whenGone={() => document.querySelector(`.react-flow__node[data-id="${practice.attempt.graph.source}"] button`)}
      />
    </>
  )
}

function PracticeBoard({ practice, onChange, onNewNetwork }: {
  practice: Practice
  onChange: Dispatch<SetStateAction<Practice>>
  /** Says whether the player has something here that a new network would clear. */
  onNewNetwork: (somethingToLose: boolean) => void
}) {
  const { attempt, answer: solution, stopwatch } = practice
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
  function take(result: AttemptResult, more?: (before: Practice) => Partial<Practice>) {
    if ('problem' in result) return result.problem
    onChange(before => ({ ...before, attempt: result.attempt, ...more?.(before) }))
    return null
  }

  function saveMove(request: MoveRequest) {
    return take(submitMove(attempt, request))
  }

  function checkAnswer(sent: FinalAnswer) {
    const now = Date.now()
    return take(submitFinalAnswer(attempt, sent), before => ({ answer: sent, stopwatch: stopped(before.stopwatch, now) }))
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
    onChange(newPractice(graph, next))
    move.clear()
    setRestart(null)
  }

  // A solved network is over, and a time alone is not worth a question.
  const somethingToLose = !finished && (attempt.steps.length > 0 || move.path !== null || answer.started)

  /** Asks first when there is something to lose. */
  function askToStartOver(next: Mode) {
    if (somethingToLose) setRestart(next)
    else startOver(next)
  }

  // Once the network is solved, the time belongs to the result.
  const canResetTimer = isUsed(stopwatch) && !finished
  const setStopwatch = (next: Stopwatch) => onChange(before => ({ ...before, stopwatch: next }))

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
        timer={<StopwatchButton stopwatch={stopwatch} over={finished} onChange={setStopwatch} />}
        menu={close => (
          <>
            {modeSwitch(close)}
            <Button type="button" variant="ghost" className={menuItem} onClick={() => { close(); onNewNetwork(somethingToLose) }}><Waypoints aria-hidden className="size-5" />New network</Button>
            <Button type="button" variant="ghost" className={menuItem} onClick={() => { close(); askToStartOver(mode) }}><RotateCcw aria-hidden className="size-5" />Start again</Button>
            {canResetTimer ? <Button type="button" variant="ghost" className={menuItem} onClick={() => { close(); setStopwatch(unused) }}><TimerReset aria-hidden className="size-5" />Reset timer</Button> : null}
            <ThemeToggle showLabel className={menuItem} />
            <Button asChild variant="ghost" className={menuItem}><Link to="/join"><Users aria-hidden className="size-5" />Join game</Link></Button>
            <Button asChild variant="ghost" className={menuItem}><Link to="/"><House aria-hidden className="size-5" />Home</Link></Button>
            <p className="px-2 pt-1 pb-1.5 text-[13px] text-muted-foreground">{KEPT}</p>
          </>
        )}
        tools={(
          <>
            {modeSwitch()}
            <Tool icon={Waypoints} name="New network" onClick={() => onNewNetwork(somethingToLose)} />
            <Tool icon={RotateCcw} name="Start again" onClick={() => askToStartOver(mode)} />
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
              className={phoneSheet}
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
              locked={finished || viewed !== null} selectedNodes={solution?.sourceSide ?? answer.nodes} selectedEdges={solution?.cutEdges ?? answer.edges}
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
            {finished ? <PracticeResult attempt={attempt} stopwatch={stopwatch} onAgain={() => startOver(mode)} onNew={() => onNewNetwork(false)} />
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
              <p className="text-[13px] text-muted-foreground">{KEPT}</p>
            </section>
          </>
        )}
      />
      <Question
        ask={restart ? {
          title: restart === mode ? 'Start again?' : `Switch to ${MODES[restart]}?`,
          text: `Your moves ${isUsed(stopwatch) ? 'and time ' : ''}are cleared. The network stays the same.`,
          stay: 'Cancel', go: restart === mode ? 'Start again' : 'Switch', onGo: () => startOver(restart),
        } : null}
        onStay={() => setRestart(null)}
      />
    </>
  )
}

/** In a computer's bar. Only from 1280px on is there room for its name. */
function Tool({ icon: Icon, name, onClick }: { icon: LucideIcon; name: string; onClick: () => void }) {
  return (
    <Button type="button" variant="ghost" className="h-11 px-3 max-xl:w-11 max-xl:px-0" title={name} onClick={onClick}>
      <Icon aria-hidden className="size-5 xl:hidden" />
      <span className="max-xl:sr-only">{name}</span>
    </Button>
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
