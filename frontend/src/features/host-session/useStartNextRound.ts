import { useEffect, useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { getGetGameSessionQueryKey, useStartRound } from '@/api/generated/live-sessions/live-sessions'
import type { ApiErrorResponse, SessionRoundResponse } from '@/api/generated/models'
import { getGetProblemQueryOptions } from '@/api/generated/problems/problems'
import { ApiError } from '@/api/http'
import { networkQuery } from './round/networkQuery'

/**
 * Starts the round's countdown for everyone. Its network is loaded beforehand, because the
 * countdown that shows it is only 5 seconds long.
 */
export function useStartNextRound(sessionId: number, { roundNumber, problemId }: SessionRoundResponse) {
  const queryClient = useQueryClient()
  const startRound = useStartRound()
  const [error, setError] = useState<string | null>(null)
  useEffect(() => {
    void queryClient.prefetchQuery(getGetProblemQueryOptions(problemId, { query: networkQuery }))
  }, [problemId, queryClient])

  const start = async () => {
    setError(null)
    try {
      const updated = await startRound.mutateAsync({ sessionId, roundNumber })
      queryClient.setQueryData(getGetGameSessionQueryKey(sessionId), updated)
    } catch (caught) {
      const reason = caught instanceof ApiError && caught.status === 409
        ? (caught.body as ApiErrorResponse | undefined)?.message
        : undefined
      setError(reason || `Round ${roundNumber} couldn't be started. Try again.`)
      // The server refused: the game is not where this page thinks it is.
      if (reason) void queryClient.invalidateQueries({ queryKey: getGetGameSessionQueryKey(sessionId) })
    }
  }

  return { start: () => void start(), starting: startRound.isPending, error }
}
