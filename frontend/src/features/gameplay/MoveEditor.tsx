import { useId, useLayoutEffect, useRef } from 'react'
import type { KeyboardEvent, ReactNode, Ref } from 'react'
import { ArrowRight, Check, CircleAlert, CircleCheck, CornerDownRight } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { cn } from '@/lib/utils'
import { EdgeLine } from './EdgeLegend'
import { PathStrip } from './PathStrip'
import { Question } from './Question'
import { nodeName } from './residual'
import type { ResidualEdge } from './residual'
import { pathPairs } from './useMove'
import type { MoveEntry, MoveMessage, MoveStep } from './useMove'

const STEPS: [MoveStep, string][] = [['path', 'Path'], ['bottleneck', 'Bottleneck'], ['residuals', 'Residuals']]

/**
 * Enters a move in three steps. The first one is only two lines high, because on a phone the network
 * above it is the input then. `whenIdle` takes the place of the buttons until a path is started.
 */
export function MoveEditor({ move, whenIdle }: { move: MoveEntry; whenIdle?: ReactNode }) {
  const { path, step, message, form, saving, reachesSink } = move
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
    <section
      ref={section}
      tabIndex={-1}
      aria-label="Move editor"
      className={cn(
        'flex outline-none min-h-0 flex-col max-md:overflow-hidden max-md:rounded-t-2xl max-md:border-t max-md:bg-card max-md:shadow-[0_-6px_24px_var(--shadow-soft)] md:shrink-0',
        // BoardFrame keeps this much free below the network. The other steps slide up over it.
        step === 'path' ? 'max-md:h-25' : 'max-md:motion-safe:animate-in max-md:motion-safe:duration-200 max-md:motion-safe:slide-in-from-bottom-24',
      )}
    >
      <Steps step={step} className={cn(message && 'max-md:hidden')} />
      {message ? <Message id={messageId} words={reason} message={message} praise={move.mode === 'GUIDED'} /> : null}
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
            <label htmlFor="bottleneck" className="mt-2 mb-1.5 block text-[15px] font-medium">How much can this path carry?</label>
            <Input
              id="bottleneck"
              inputMode="numeric"
              autoComplete="off"
              enterKeyHint="next"
              className={cn(wrongField, 'h-13 shrink-0 text-center text-2xl font-semibold tabular-nums md:text-2xl')}
              onFocus={event => event.currentTarget.select()}
              {...described('bottleneck')}
              {...form.register('bottleneck')}
            />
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
              <Buttons onBack={move.back} disabled={saving}>{move.mode === 'GUIDED' ? 'Check move' : 'Save move'}</Buttons>
            </div>
          </>
        )}
      </form>
      <Question
        ask={move.asking ? {
          title: 'Clear the numbers you typed?', text: 'A new path starts this move over.',
          stay: 'Keep them', go: 'Clear them', onGo: move.clearNumbers,
        } : null}
        onStay={move.keepNumbers}
        whenGone={() => section.current}
      />
    </section>
  )
}

const wrongField = 'aria-invalid:border-2 aria-invalid:border-(--destructive-border)! aria-invalid:bg-(--destructive-surface)'

function Steps({ step, className }: { step: MoveStep; className?: string }) {
  const current = STEPS.findIndex(([name]) => name === step)
  return (
    <ol aria-label="Steps of a move" className={cn('flex h-10 shrink-0 items-center justify-between gap-2 px-3 text-[13px] text-muted-foreground md:h-14 md:px-5 md:text-sm', className)}>
      {STEPS.map(([name, label], index) => (
        <li key={name} aria-current={index === current ? 'step' : undefined} className={cn('flex items-center gap-1.5', index === current && 'font-semibold text-foreground')}>
          <span
            aria-hidden
            className={cn(
              'grid size-5 place-items-center rounded-full text-xs font-semibold tabular-nums',
              index === current ? 'bg-primary text-primary-foreground' : index < current ? 'bg-accent text-accent-foreground' : 'bg-muted',
            )}
          >
            {index < current ? <Check className="size-3" strokeWidth={3} /> : index + 1}
          </span>
          {label}
        </li>
      ))}
    </ol>
  )
}

/** On a phone it takes the place of the step names, so the sheet keeps its height and fits above the keyboard. */
function Message({ id, words, message: { kind, text }, praise }: { id: string; words: Ref<HTMLSpanElement>; message: MoveMessage; praise: boolean }) {
  const Icon = kind === 'problem' ? CircleAlert : kind === 'done' ? CircleCheck : CornerDownRight
  return (
    <p
      id={id}
      role={kind === 'problem' ? 'alert' : 'status'}
      className={cn(
        'flex min-h-10 shrink-0 items-center px-3 text-[13px] leading-tight font-medium md:mx-5 md:mb-3 md:rounded-lg md:py-2 md:text-sm md:leading-snug',
        kind === 'problem' ? 'bg-(--destructive-surface) text-destructive'
          : kind === 'done' && praise ? 'bg-(--success-surface) text-(--success)' : 'bg-accent text-accent-foreground',
      )}
    >
      <span ref={words} className="flex items-center gap-2">
        <Icon aria-hidden className="size-4 shrink-0" />
        {text}
      </span>
    </p>
  )
}

function Buttons({ onBack, disabled, children }: { onBack: () => void; disabled?: boolean; children: ReactNode }) {
  return (
    <div className="mt-3 flex shrink-0 gap-2">
      <Button type="button" variant="outline" className="h-12 px-5 text-base" onClick={onBack}>Back</Button>
      <Button type="submit" className="h-12 flex-1 text-base" disabled={disabled}>{children}</Button>
    </div>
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

/** Right away, unlike the form's own setFocus: that waits, and then an iPhone keeps its keyboard closed. */
function focusField(form: HTMLFormElement | null, name: string) {
  const field = form?.elements.namedItem(name) as HTMLInputElement | null
  field?.focus()
  return field
}

/**
 * Something was refused: a few pixels left and right, once. Only for what the player is told anyway,
 * so a wrong Challenge move that was saved never shakes (FR-075).
 */
function shake(element: HTMLElement | null) {
  if (!element?.animate || window.matchMedia?.('(prefers-reduced-motion: reduce)').matches) return
  element.animate({ transform: ['none', 'translateX(-6px)', 'translateX(5px)', 'translateX(-3px)', 'none'], easing: 'ease-in-out' }, 300)
}
