import { useEffect, useState } from 'react'
import type { Dispatch, SetStateAction } from 'react'
import { House, RotateCcw, TimerReset, Users, Waypoints } from 'lucide-react'
import type { LucideIcon } from 'lucide-react'
import { Link } from 'react-router'
import type { Graph } from '@/api/generated/models'
import { ThemeToggle } from '@/components/layout/ThemeToggle'
import { Button } from '@/components/ui/button'
import { moveToStep, redo, startAttempt, submitFinalAnswer, submitMove, undo } from '@/features/gameplay/rules/attempt'
import type { AttemptResult } from '@/features/gameplay/rules/attempt'
import type { FinalAnswer } from '@/features/gameplay/rules/finalAnswer'
import { GameBoard } from '@/features/gameplay/GameBoard'
import { MODES } from '@/features/gameplay/rules/moves'
import type { Mode } from '@/features/gameplay/rules/moves'
import { Question } from '@/features/gameplay/Question'
import { ReplayBoard } from '@/features/gameplay/replay/ReplayBoard'
import { useBoard } from '@/features/gameplay/useBoard'
import { cn } from '@/lib/utils'
import { network } from './network'
import { NewNetwork } from './NewNetwork'
import { PracticeResult } from './PracticeResult'
import { savedPractice, savePractice } from './savedPractice'
import type { Practice } from './savedPractice'
import { isUsed, stopped, unused } from './stopwatch'
import type { Stopwatch } from './stopwatch'
import { StopwatchButton } from './StopwatchButton'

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
  const finished = attempt.status !== 'SOLVING'
  // The mode to start over in, while the player is asked about it.
  const [restart, setRestart] = useState<Mode | null>(null)
  const [replay, setReplay] = useState<'open' | 'closed' | null>(null)
  const board = useBoard(attempt, {
    saveMove: move => take(submitMove(attempt, move)),
    undo: () => take(undo(attempt)),
    redo: () => take(redo(attempt)),
    continueFrom: step => take(moveToStep(attempt, step)),
    submitAnswer,
  })

  /** Keeps what an action leads to, or returns why it was refused. */
  function take(result: AttemptResult, more?: (before: Practice) => Partial<Practice>) {
    if ('problem' in result) return result.problem
    onChange(before => ({ ...before, attempt: result.attempt, ...more?.(before) }))
    return null
  }

  function submitAnswer(answer: FinalAnswer) {
    const now = Date.now()
    return take(submitFinalAnswer(attempt, answer), before => ({ answer, stopwatch: stopped(before.stopwatch, now) }))
  }

  function startOver(next: Mode) {
    onChange(newPractice(graph, next))
    board.clear()
    setRestart(null)
    setReplay(null)
  }

  // A solved network is over, and a time alone is not worth a question.
  const somethingToLose = !finished && (attempt.steps.length > 0 || board.move.path !== null || board.answer.started)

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

  if (replay === 'open') return <ReplayBoard attempt={attempt} onClose={() => setReplay('closed')} />
  return (
    <>
      <GameBoard
        board={board}
        title="Playground"
        mode={MODES[mode]}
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
        solution={solution}
        result={(
          <PracticeResult
            attempt={attempt} stopwatch={stopwatch} replayed={replay === 'closed'}
            onAgain={() => startOver(mode)} onNew={() => onNewNetwork(false)} onReplay={() => setReplay('open')}
          />
        )}
        listNote={<p className="text-[13px] text-muted-foreground">{KEPT}</p>}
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
