import { useEffect, useMemo, useRef } from 'react'
import type { ReactNode } from 'react'
import { X } from 'lucide-react'
import { ThemeToggle } from '@/components/layout/ThemeToggle'
import { Button } from '@/components/ui/button'
import type { Attempt } from '../rules/attempt'
import { BoardFrame } from '../BoardFrame'
import { BoardNetwork } from '../board/BoardNetwork'
import { EdgeLegend } from '../board/EdgeLegend'
import { EditorSheet } from '../EditorParts'
import { MODES } from '../rules/moves'
import { pathNodes } from '../rules/path'
import { replayMoves } from './replay'
import { nodeName } from '../rules/residual'
import { useReplay } from './useReplay'

/**
 * The player's own moves once more, one after the other, in a page as large as the window. It shows what
 * they typed and never says whether it was right. The attempt needs at least one move that counts.
 */
export function ReplayBoard({ attempt, longTitle, notice, onClose }: {
  attempt: Attempt
  /** From a tablet's width on, in place of 'Replay'. */
  longTitle?: string
  /** A message of the game, under the bar. */
  notice?: ReactNode
  onClose: () => void
}) {
  const { graph, mode } = attempt
  const moves = useMemo(() => replayMoves(attempt), [attempt])
  const { frame, playing, ended, playOrPause, previous, next } = useReplay(moves)
  const main = useRef<HTMLButtonElement>(null)
  // The button that opened this is gone.
  useEffect(() => main.current?.focus({ preventScroll: true }), [])

  const move = frame.move === null ? null : moves[frame.move]
  const { total, after } = move ?? moves.at(-1)!
  const shown = move && !frame.saved ? total - move.bottleneck : total
  const close = (className: string) => (
    <Button type="button" variant="ghost" className={className} onClick={onClose}><X aria-hidden className="size-5" />Close</Button>
  )

  return (
    <BoardFrame
      title="Replay"
      longTitle={longTitle}
      mode={MODES[mode]}
      notice={notice}
      // As high as the result's, so the network stays where it was.
      tall
      moves={close('h-11 gap-1.5 px-2')}
      tools={<>{close('h-11 gap-1.5 px-3')}<ThemeToggle /></>}
      board={(
        <BoardNetwork
          graph={graph} mode={move ? 'replay' : 'solved'} snapshot={move && !frame.saved ? move.before : after}
          path={move ? move.path.slice(0, frame.lit) : null} changed={move && frame.saved ? move.changed : []}
          showZero={false} locked onNode={() => {}} onEdge={() => {}}
        />
      )}
      legend={<EdgeLegend network={move ? 'replay' : 'flow'} />}
      editor={(
        <EditorSheet label="Replay" className="items-center justify-between px-3 pt-3 pb-3 text-center max-md:h-58 md:gap-6 md:px-5 md:pt-8 md:pb-5">
          <div role="status" className="grid gap-0.5 md:gap-2">
            <h2 className="text-lg leading-tight font-semibold md:text-2xl">{frame.move === null ? 'Your whole flow' : `Move ${frame.move + 1} of ${moves.length}`}</h2>
            {/* Keeps its line at the end, so nothing below moves. */}
            <p className="min-h-5 text-sm leading-5 text-balance text-muted-foreground md:text-base">
              {move ? `${pathNodes(graph, move.path).map(id => nodeName(graph, id)).join(' → ')} adds ${move.bottleneck}` : <span className="sr-only">Total flow {total}</span>}
            </p>
          </div>
          <p>
            <strong key={shown} data-testid="total" className="block text-6xl leading-none font-bold tracking-tight text-primary tabular-nums motion-safe:animate-tile-pop md:text-9xl">{shown}</strong>
            <span className="mt-1 block text-[15px] text-muted-foreground md:mt-3 md:text-base">
              {ended ? `Total flow, in ${moves.length} ${moves.length === 1 ? 'move' : 'moves'}` : 'Total flow'}
            </span>
          </p>
          <div className="flex w-full gap-2">
            <Step onClick={previous}>Previous</Step>
            <Button ref={main} type="button" className="h-12 flex-1 px-1 text-base" onClick={playOrPause}>{ended ? 'Play again' : playing ? 'Pause' : 'Play'}</Button>
            <Step onClick={next}>Next</Step>
          </div>
        </EditorSheet>
      )}
      more={null}
    />
  )
}

/** Without a click it only looks off. A disabled button would lose the keyboard at the first and last picture. */
function Step({ onClick, children }: { onClick?: () => void; children: ReactNode }) {
  return (
    <Button
      type="button" variant="outline" aria-disabled={!onClick} onClick={onClick}
      className="h-12 flex-1 px-1 text-base aria-disabled:cursor-default aria-disabled:opacity-50 aria-disabled:hover:bg-card aria-disabled:active:translate-y-0"
    >
      {children}
    </Button>
  )
}
