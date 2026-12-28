import { getGetMyGameResultsQueryKey, getGetMyRoundResultsQueryKey } from '@/api/generated/live-sessions/live-sessions'

/**
 * Session-scoped query keys for a player's round and game results, so joining another game in the
 * same browser tab can never read cached results from the previous session (WEB-11c).
 */
export const myRoundResultsQueryKey = (roundNumber: number, sessionId: number) =>
  [...getGetMyRoundResultsQueryKey(roundNumber), sessionId] as const

export const myGameResultsQueryKey = (sessionId: number) =>
  [...getGetMyGameResultsQueryKey(), sessionId] as const
