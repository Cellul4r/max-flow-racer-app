import { getGetMyAttemptQueryKey } from '@/api/generated/gameplay/gameplay'
import { ApiError } from '@/api/http'

/** Where a round's attempt is kept. The URL doesn't name the game, and a player may play another one in the same tab. */
export const attemptQueryKey = (roundNumber: number, sessionId: number) => [...getGetMyAttemptQueryKey(roundNumber), sessionId]

/** The request or its answer got lost, or the server is down. It may have done its work all the same. */
export const noAnswer = (error: Error) => !(error instanceof ApiError) || error.status >= 500
