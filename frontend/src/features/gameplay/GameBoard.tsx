import { lazy, Suspense, useRef, useState } from 'react'
import type { ComponentProps, ReactNode } from 'react'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle, DialogTrigger } from '@/components/ui/dialog'
import { snapshotAt, visibleHistory } from './attempt'
import { BoardFrame } from './BoardFrame'
import { EdgeLegend } from './EdgeLegend'
import type { FinalAnswer } from './finalAnswer'
import { FinalAnswerEditor } from './FinalAnswerEditor'
import { MoveEditor } from './MoveEditor'
import { MoveCount, MoveList } from './MoveList'
import { EditorPlace, MovePreview } from './MovePreview'
import { movePath } from './path'
import type { WrongAnswerCount } from './penalty'
import { phoneSheet } from './phoneSheet'
import { Question } from './Question'
import type { Board } from './useBoard'
import { WrongAnswers } from './WrongAnswers'

const FlowCanvas = lazy(() => import('./FlowCanvas').then(module => ({ default: module.FlowCanvas })))

/**
 * The network with its editors and the list of moves, in a page as large as the window. The playground
 * and a real round both use it, and give it their own bar.
 */
export function GameBoard({ board, wrongAnswers, solution, result, listNote, ...frame }: {
  board: Board
  /** Shown where wrong final answers are counted: a Challenge round. */
  wrongAnswers?: WrongAnswerCount
  /** The right answer, once the network is solved. */
  solution?: FinalAnswer | null
  /** Takes the editor's place once the attempt is over. */
  result?: ReactNode
  /** Computers: below the list of moves. */
  listNote?: ReactNode
} & Pick<ComponentProps<typeof BoardFrame>, 'title' | 'longTitle' | 'mode' | 'timer' | 'notice' | 'menu' | 'tools'>) {
  const { attempt, move, answer, viewed, saving } = board
  const { graph } = attempt
  const [showZero, setShowZero] = useState(false)
  const preview = useRef<HTMLElement>(null)
  const movesButton = useRef<HTMLButtonElement>(null)
  const finished = attempt.status !== 'SOLVING'
  const viewedMove = visibleHistory(attempt).find(entry => entry.step === viewed?.step)
  // Looking back shows that move's network and path, in place of whatever the player was doing.
  const shows = viewed ? 'augment' : finished ? 'solved' : answer.stage ?? 'augment'
  const viewedPath = viewedMove ? movePath(graph, viewedMove.move) : null

  const submitButton = (className: string) => (
    <Button type="button" variant="outline" className={className} disabled={move.path !== null || viewed !== null} onClick={answer.open}>Submit solution</Button>
  )
  const moveList = (
    <MoveList
      attempt={attempt} viewed={viewed} onOpen={board.lookAt} onUndo={board.undo} onRedo={board.redo}
      onRestart={board.canRestart ? board.askToRestart : undefined}
    />
  )

  return (
    <>
      <BoardFrame
        {...frame}
        tall={shows === 'solved'}
        moves={(
          <Dialog open={board.movesOpen} onOpenChange={board.setMovesOpen}>
            <DialogTrigger asChild>
              <Button ref={movesButton} type="button" variant="ghost" className="h-11 gap-1.5 px-2">Moves <MoveCount attempt={attempt} /></Button>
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
                {wrongAnswers ? <WrongAnswers {...wrongAnswers} className="text-[13px] text-muted-foreground" /> : null}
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
              <MovePreview ref={preview} attempt={attempt} step={viewed.step} saving={saving} onBack={board.lookBack} onContinue={board.continueHere} />
            ) : null}
          >
            {finished ? result
              : answer.stage ? <FinalAnswerEditor answer={answer} saving={saving} wrongAnswers={wrongAnswers} />
                : <MoveEditor move={move} saving={saving} whenIdle={submitButton('h-11 px-3 md:hidden')} />}
          </EditorPlace>
        )}
        more={(
          <>
            {finished || answer.stage ? null : (
              <div className="px-5 pb-5">
                {submitButton('h-11 w-full')}
                {move.path ? <p className="mt-2 text-sm text-muted-foreground">Save or clear your move first.</p> : null}
                {wrongAnswers ? <WrongAnswers {...wrongAnswers} className="mt-2 text-sm text-muted-foreground" /> : null}
              </div>
            )}
            <section aria-labelledby="your-moves" className="grid gap-3 border-t p-5">
              <h2 id="your-moves" className="flex items-center gap-2 font-semibold">Your moves <MoveCount attempt={attempt} /></h2>
              {moveList}
              {listNote}
            </section>
          </>
        )}
      />
      <Question
        ask={board.asksToRestart ? {
          title: 'Restart?', text: 'Your moves are cleared. The time goes on, and incorrect final submissions still count.',
          stay: 'Cancel', go: 'Restart', onGo: board.restart,
        } : null}
        onStay={board.keepMoves}
        // On a phone "Restart" was in the list, which is closed by now.
        whenGone={() => movesButton.current}
      />
    </>
  )
}
