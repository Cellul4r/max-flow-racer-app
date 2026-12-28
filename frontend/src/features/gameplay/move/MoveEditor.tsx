import { useId, useLayoutEffect, useRef } from 'react'
import type { KeyboardEvent, ReactNode } from 'react'
import { ArrowRight } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { cn } from '@/lib/utils'
import { EdgeLine } from '../board/EdgeLegend'
import { Buttons, EditorSheet, Message, NumberQuestion, Steps, wrongField } from '../EditorParts'
import { PathStrip } from './PathStrip'
import { Question } from '../Question'
import { nodeName } from '../rules/residual'
import type { ResidualEdge } from '../rules/residual'
import { focusField, shake } from '../shake'
import { pathPairs } from './useMove'
import type { MoveEntry, MoveMessage, MoveStep } from './useMove'

const STEPS: MoveStep[] = ['path', 'bottleneck', 'residuals']
const STEP_NAMES = ['Path', 'Bottleneck', 'Residuals']
const SAVING: MoveMessage = { kind: 'hint', text: 'Saving…' }

/**
 * Enters a move in three steps. The first one is only two lines high, because on a phone the network
 * above it is the input then. `whenIdle` takes the place of the buttons until a path is started.
 */
export function MoveEditor({ move, saving = false, whenIdle }: {
  move: MoveEntry
  /** An answer takes long. Undo and the other actions of the list have no button here, so the message says it. */
  saving?: boolean
  whenIdle?: ReactNode
}) {
  const { path, step, form, reachesSink } = move
  const message = saving && step !== 'residuals' ? SAVING : move.message
  const messageId = useId()
  const wrong = message?.kind === 'problem' ? message.field : undefined
  const section = useRef<HTMLElement>(null)
  const fields = useRef<HTMLFormElement>(null)
  const firstEdge = path?.[0]?.edge
  useLayoutEffect(() => {
    if (step === 'bottleneck') focusField(fields.current, 'bottleneck')
    else if (step === 'residuals') focusField(fields.current, `capacities.${firstEdge}:FORWARD`)
  }, [step, firstEdge])
  const reason = useRef<HTMLSpanElement>(null)
  // Runs for each new message, so the same mistake shakes and leads to its field again.
  useLayoutEffect(() => {
    if (message?.kind !== 'problem') return
    shake(reason.current)
    if (wrong) shake(focusField(fields.current, wrong === 'bottleneck' ? wrong : `capacities.${wrong}`))
  }, [message, wrong])

  const described = (field: string) => wrong === field ? { 'aria-invalid': true, 'aria-describedby': messageId } : {}

  return (
    <EditorSheet ref={section} label="Move editor" small={step === 'path'}>
      <Steps label="Steps of a move" names={STEP_NAMES} current={STEPS.indexOf(step)} className={cn(message && 'max-md:hidden')} />
      {message ? <Message id={messageId} words={reason} kind={message.kind} praise={move.mode === 'GUIDED'}>{message.text}</Message> : null}
      <form
        ref={fields}
        noValidate
        className="flex min-h-0 flex-col"
        onSubmit={event => {
          if (step === 'residuals') void move.save(event)
          else {
            event.preventDefault()
            move.next()
          }
        }}
      >
        {step === 'path' ? (
          <div className="flex min-h-14 items-center gap-2 px-3 pb-2 md:min-h-16 md:px-5">
            {path === null ? (
              <>
                <p className="min-w-0 flex-1 text-[15px] leading-snug font-medium">Tap S to start your path.</p>
                {whenIdle}
              </>
            ) : (
              <>
                <div className="min-w-0 flex-1 pl-1"><PathStrip graph={move.graph} path={path} onNode={move.tapNode} /></div>
                {/* The key makes it leave with the path. Without one it would turn into `whenIdle`'s button, and keep the focus. */}
                <Button key="clear" variant="ghost" className="h-11 px-2.5" onClick={() => move.dropNumbers(() => move.clear())} type="button">Clear</Button>
                {/* Off when it appears, so it takes the focus only when the player comes back to this step. */}
                <Button className="h-11 px-5 text-base" type="submit" disabled={!reachesSink} autoFocus>Next</Button>
              </>
            )}
          </div>
        ) : step === 'bottleneck' ? (
          <div className="flex min-h-0 flex-col px-3 pt-1 pb-3 motion-safe:animate-in motion-safe:fade-in motion-safe:duration-150 md:px-5 md:pb-5">
            {/* Above a phone's keyboard a long path may have to scroll, so that the field and "Next" never do. */}
            <div className="min-h-11 touch-pan-y touch-pinch-zoom overflow-y-auto overscroll-contain pl-1">
              <PathStrip graph={move.graph} path={path!} snapshot={move.snapshot} onNode={move.tapNode} />
            </div>
            <NumberQuestion question="How much can this path carry?" {...described('bottleneck')} {...form.register('bottleneck')} />
            <Buttons onBack={move.back}>Next</Buttons>
          </div>
        ) : (
          <>
            <p className="px-3 pt-1 text-[15px] font-medium md:px-5">Type each edge&apos;s new capacity.</p>
            <div className="min-h-0 touch-pan-y touch-pinch-zoom overflow-y-auto overscroll-contain px-3 pb-1 md:overflow-visible motion-safe:animate-in motion-safe:fade-in motion-safe:duration-150 md:px-5" onKeyDown={toNextField}>
              <div aria-hidden className="sticky top-0 z-1 grid grid-cols-2 gap-3 bg-card min-[390px]:gap-5 py-1.5 text-xs text-muted-foreground">
                <span className="flex items-center gap-1.5"><EdgeLine kind="forward" />Forward edge</span>
                <span className="flex items-center gap-1.5"><EdgeLine kind="backward" />Backward edge</span>
              </div>
              {pathPairs(move.graph, path!).map((pair, row) => (
                <div key={pair[0].edge} className="grid grid-cols-2 gap-3 py-1 min-[390px]:gap-5">
                  {pair.map((edge, column) => (
                    <Capacity
                      key={edge.key}
                      move={move}
                      edge={edge}
                      onPath={path![row].key === edge.key}
                      last={row === path!.length - 1 && column === 1}
                      described={described(edge.key)}
                    />
                  ))}
                </div>
              ))}
            </div>
            <div className="px-3 pb-3 md:px-5 md:pb-5">
              <Buttons onBack={move.back} disabled={move.saving}>{saving ? 'Saving…' : move.mode === 'GUIDED' ? 'Check move' : 'Save move'}</Buttons>
            </div>
          </>
        )}
      </form>
      <Question
        ask={move.asking ? {
          title: 'Clear the numbers you typed?', text: "This move isn't saved yet.",
          stay: 'Keep them', go: 'Clear them', onGo: move.clearNumbers,
        } : null}
        onStay={move.keepNumbers}
        whenGone={() => section.current}
      />
    </EditorSheet>
  )
}

/** One residual edge: its name, its capacity now, and the field for the new one. */
function Capacity({ move, edge, onPath, last, described }: {
  move: MoveEntry
  edge: ResidualEdge
  onPath: boolean
  last: boolean
  described: object
}) {
  const [from, to] = [nodeName(move.graph, edge.from), nodeName(move.graph, edge.to)]
  const now = move.snapshot[edge.key]
  return (
    <div className="flex min-w-0 items-center gap-1.5">
      <span
        aria-hidden
        className={cn(
          'shrink-0 text-[15px] whitespace-nowrap',
          onPath ? 'font-bold' : 'font-medium',
          edge.direction === 'BACKWARD' ? 'text-(--edge-backward)' : onPath ? 'text-primary' : 'text-foreground',
        )}
      >
        {from}→{to}
      </span>
      <span aria-hidden className="flex flex-1 items-center justify-end gap-1 text-sm text-muted-foreground tabular-nums">
        {now}
        <ArrowRight className="size-3.5 max-[359px]:hidden" />
      </span>
      <Input
        aria-label={`New capacity ${from} to ${to}, now ${now}`}
        inputMode="numeric"
        autoComplete="off"
        enterKeyHint={last ? 'done' : 'next'}
        className={cn(wrongField, 'h-11 w-14 shrink-0 px-1 text-center font-semibold tabular-nums min-[390px]:w-16 md:w-16 md:text-base')}
        onFocus={event => event.currentTarget.select()}
        {...described}
        {...move.form.register(`capacities.${edge.key}`)}
      />
    </div>
  )
}

/** Enter goes to the next field; in the last one it presses the button, as in any form. */
function toNextField(event: KeyboardEvent<HTMLDivElement>) {
  if (event.key !== 'Enter') return
  const fields = [...event.currentTarget.querySelectorAll('input')]
  const next = fields[fields.indexOf(event.target as HTMLInputElement) + 1]
  if (!next) return
  event.preventDefault()
  next.focus()
}
