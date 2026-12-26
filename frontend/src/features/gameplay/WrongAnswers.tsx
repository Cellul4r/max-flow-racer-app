import { cn } from '@/lib/utils'
import { pointsLost } from './penalty'
import type { WrongAnswerCount } from './penalty'

/** Shows from the first wrong final answer on. */
export function WrongAnswers({ count, costPoints, className }: WrongAnswerCount & { className?: string }) {
  if (count === 0) return null
  return (
    <span className={cn('block tabular-nums', className)}>
      Incorrect final submissions: {count}{costPoints ? ` (−${pointsLost(count)} pts)` : null}
    </span>
  )
}
