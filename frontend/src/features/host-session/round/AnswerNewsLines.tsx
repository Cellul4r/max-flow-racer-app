import { Check, X } from 'lucide-react'
import { PlayerAvatar } from '@/components/session/PlayerAvatar'
import { formatTimeTaken } from '@/features/results/board'
import { cn } from '@/lib/utils'
import type { AnswerNews } from './useBoardNews'

const MOST_LINES = 2

/**
 * Says the latest right and wrong answers at the bottom of the screen, because the player's own row
 * may be scrolled out of view, and reads them out for screen readers. On a wide screen they share
 * one line, so they cover as little of the ranking as possible.
 */
export function AnswerNewsLines({ answers }: { answers: AnswerNews[] }) {
  return (
    <div
      role="status"
      aria-label="News"
      className="pointer-events-none fixed inset-x-4 bottom-4 z-30 flex flex-col items-center justify-center gap-2 [view-transition-name:stage-news] empty:[view-transition-name:none] lg:flex-row lg:gap-4"
    >
      {answers.slice(-MOST_LINES).map(({ id, avatar, nickname, answer, timeTakenMillis }) => {
        const Icon = answer === 'right' ? Check : X
        const right = answer === 'right'
        return (
          <div
            key={id}
            className={cn(
              'flex max-w-full min-w-0 items-center gap-3 rounded-2xl border border-stage-line/45 border-l-4 bg-stage-chrome py-2 pr-5 pl-2.5 text-base font-semibold text-stage-foreground shadow-[0_16px_36px_-8px_rgba(11,17,32,0.55)] motion-safe:animate-news-toast sm:text-lg lg:text-xl 2xl:text-3xl',
              right ? 'border-l-stage-flash-right' : 'border-l-stage-flash-wrong',
            )}
          >
            <PlayerAvatar avatar={avatar} className="size-10 rounded-full ring-2 ring-stage-line/45 2xl:size-14" />
            <span className={cn('grid size-8 shrink-0 place-items-center rounded-full text-stage-flash-foreground 2xl:size-10', right ? 'bg-stage-flash-right' : 'bg-stage-flash-wrong')}>
              <Icon aria-hidden strokeWidth={3} className="size-5 2xl:size-6" />
            </span>
            <p className="min-w-0 wrap-anywhere">
              {right ? (
                <>
                  {`${nickname} solved it`}
                  {timeTakenMillis === undefined ? null : (
                    <>
                      {' in '}
                      <span className="font-mono text-stage-gold">{formatTimeTaken(timeTakenMillis)}</span>
                    </>
                  )}
                </>
              ) : `${nickname} gave a wrong answer`}
            </p>
          </div>
        )
      })}
    </div>
  )
}
