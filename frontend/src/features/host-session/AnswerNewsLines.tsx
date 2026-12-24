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
        return (
          <div
            key={id}
            className="flex max-w-full min-w-0 items-center gap-3 rounded-2xl bg-foreground py-2 pr-5 pl-2 text-base sm:text-lg font-semibold text-background motion-safe:animate-in motion-safe:duration-300 motion-safe:slide-in-from-bottom-8 lg:text-xl 2xl:text-3xl"
          >
            <PlayerAvatar avatar={avatar} className="size-10 2xl:size-14" />
            <span className={cn('grid size-8 shrink-0 place-items-center rounded-full text-card 2xl:size-10', answer === 'right' ? 'bg-(--success)' : 'bg-destructive')}>
              <Icon aria-hidden strokeWidth={3} className="size-5 2xl:size-6" />
            </span>
            <p className="min-w-0 wrap-anywhere">{answer === 'wrong'
              ? `${nickname} gave a wrong answer`
              : `${nickname} solved it${timeTakenMillis === undefined ? '' : ` in ${formatTimeTaken(timeTakenMillis)}`}`}</p>
          </div>
        )
      })}
    </div>
  )
}
