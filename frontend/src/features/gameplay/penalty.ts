/** The wrong final answers in a round (FR-083), and whether they cost points in this game (FR-078). */
export type WrongAnswerCount = { count: number; costPoints: boolean }

const COST = 50
/** No wrong answer costs more after this many. */
const MOST = 5

/** For showing only: the score itself comes from the server. */
export function pointsLost(wrongAnswers: number): number {
  return Math.min(wrongAnswers, MOST) * COST
}

/** What the player should know before they send an answer; nothing when it is free. */
export function costOfAnother({ count, costPoints }: WrongAnswerCount): string {
  return costPoints && count < MOST ? ` A wrong answer costs ${COST} points.` : ''
}
