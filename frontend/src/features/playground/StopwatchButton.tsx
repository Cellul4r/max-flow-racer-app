import { useRef } from 'react'
import { Pause, Play, Timer, TimerReset } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { formatTimer } from '@/lib/serverClock'
import { useNow } from '@/lib/useNow'
import { cn } from '@/lib/utils'
import { elapsed, isUsed, started, stopped, unused } from './stopwatch'
import type { Stopwatch } from './stopwatch'

/**
 * The stopwatch in the bar: one button that starts it, stops it, and lets it go on. It shows no time
 * before its first start, and only the time once the network is solved. A computer's bar has room for
 * "Reset timer" beside it; on a phone that is in the menu.
 */
export function StopwatchButton({ stopwatch, over, onChange }: {
  stopwatch: Stopwatch
  /** The network is solved, so there is nothing left to time. */
  over: boolean
  onChange: (stopwatch: Stopwatch) => void
}) {
  const button = useRef<HTMLButtonElement>(null)
  const used = isUsed(stopwatch)
  const running = stopwatch.since !== null
  if (over) return used ? <Time stopwatch={stopwatch} /> : null
  const Icon = running ? Pause : used ? Play : Timer
  const name = running ? 'Stop timer' : 'Start timer'

  /** The button for it goes with the time, so the focus moves to the one that stays. */
  function reset() {
    button.current?.focus()
    onChange(unused)
  }

  return (
    <>
      <div className={cn('relative flex h-11 items-center justify-center', used ? 'gap-1 px-1 max-[359px]:text-base md:gap-1.5 md:px-2' : 'min-w-11 gap-1.5 text-sm font-medium xl:px-3')}>
        {/* It lies under what it shows, so a screen reader reads the time by itself and not with every tick of the button. */}
        <Button
          ref={button} type="button" variant="ghost" className="absolute inset-0 size-full" aria-label={name} title={name}
          onClick={() => onChange((running ? stopped : started)(stopwatch, Date.now()))}
        />
        <Icon aria-hidden className={cn('pointer-events-none relative shrink-0', used ? 'size-4 fill-current md:size-5' : 'size-5')} />
        {used ? <Time stopwatch={stopwatch} /> : <span aria-hidden className="pointer-events-none relative max-xl:hidden">{name}</span>}
      </div>
      {used ? (
        <Button type="button" variant="ghost" size="icon" className="size-11 max-md:hidden" aria-label="Reset timer" title="Reset timer" onClick={reset}>
          <TimerReset aria-hidden className="size-5" />
        </Button>
      ) : null}
    </>
  )
}

function Time({ stopwatch }: { stopwatch: Stopwatch }) {
  return (
    <span role="timer" aria-label="Your time" className="pointer-events-none relative">
      {stopwatch.since === null ? formatTimer(stopwatch.before / 1000) : <Running stopwatch={stopwatch} />}
    </span>
  )
}

/** On its own, so that only the time is drawn again while it runs, and not the board. */
function Running({ stopwatch }: { stopwatch: Stopwatch }) {
  return formatTimer(elapsed(stopwatch, useNow()) / 1000)
}
