import { useEffect, useMemo, useRef, useState } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import {
  getGetMyAttemptQueryKey, moveMyAttemptToStep, redoMyMove, restartMyAttempt, submitMyFinalAnswer, submitMyMove, undoMyMove,
  useGetMyAttempt,
} from '@/api/generated/gameplay/gameplay'
import { getGetMyLobbyQueryKey } from '@/api/generated/live-sessions/live-sessions'
import type { ApiErrorResponse, AttemptReplyResponse, HistoryActionRequest, PlayerAttemptResponse } from '@/api/generated/models'
import { ApiError } from '@/api/http'
import type { Problem } from '@/features/gameplay/attempt'
import type { BoardActions, Outcome } from '@/features/gameplay/useBoard'
import { afterAnswer, afterHistoryAction, afterMove, attemptFrom, moveProblem } from './roundAttempt'

/** An action without an answer by then is sent again. */
const ANSWER_WITHIN_MS = 8_000
const LONGEST_WAIT_MS = 5_000
/** The page's clock can be a moment ahead of the server's, and then the round hasn't started yet. */
const NOT_STARTED_WAIT_MS = 300
const READS = 3

/** The request or its answer got lost, or the server is down. It may have done its work all the same. */
const noAnswer = (error: Error) => !(error instanceof ApiError) || error.status >= 500
const isStatus = (error: Error | null, ...statuses: number[]) => error instanceof ApiError && statuses.includes(error.status)
/** 1, 2, 4, then every 5 seconds. */
const wait = (tries: number) => Math.min(1_000 * 2 ** tries, LONGEST_WAIT_MS)

/** Sends an action with its ID and the revision the player saw. */
type Send<Reply> = (action: HistoryActionRequest, options: { signal: AbortSignal }) => Promise<Reply>

/**
 * The player's attempt in a real round. The server checks and saves every action (NFR-015). One without
 * an answer is sent again with the same ID until the round's page is gone, and the server counts it
 * once (NFR-012).
 */
export function useRoundAttempt({ sessionId, roundNumber, connected }: {
  sessionId: number
  roundNumber: number
  /** The live connection works. When it comes back, the attempt is read again. */
  connected: boolean
}) {
  const queryClient = useQueryClient()
  // The URL doesn't name the game, and a player may play another one in the same tab.
  const queryKey = useMemo(() => [...getGetMyAttemptQueryKey(roundNumber), sessionId], [roundNumber, sessionId])
  const onPage = useRef(true)
  useEffect(() => {
    onPage.current = true
    return () => { onPage.current = false }
  }, [])

  const { mutateAsync, isPending: sending } = useMutation({
    // Between two tries the round may have ended.
    mutationFn: (send: () => Promise<unknown>) => onPage.current ? send() : Promise.reject(new Error('The round is over')),
    retry: (_, error) => onPage.current && noAnswer(error),
    retryDelay: wait,
  })

  const { data: view, error, isError, refetch } = useGetMyAttempt(roundNumber, {
    query: {
      queryKey,
      // While an action is on its way, a read could show it before its answer comes.
      enabled: !sending,
      staleTime: Infinity,
      refetchOnMount: 'always',
      refetchOnWindowFocus: 'always',
      retry: (tries, error) => isStatus(error, 409) || (noAnswer(error) && tries < READS),
      retryDelay: (tries, error) => isStatus(error, 409) ? NOT_STARTED_WAIT_MS : wait(tries),
    },
  })
  const attempt = useMemo(() => view && attemptFrom(view), [view])

  // Only this page's own actions raise `known`. A higher revision comes from another tab of the same player.
  const [known, setKnown] = useState<number | null>(null)
  const [movedOn, setMovedOn] = useState(0)
  if (view && (known === null || view.revision > known)) {
    setKnown(view.revision)
    if (known !== null) setMovedOn(movedOn + 1)
  }

  const wasConnected = useRef(connected)
  useEffect(() => {
    if (connected && !wasConnected.current && !sending) void refetch()
    wasConnected.current = connected
  }, [connected, refetch, sending])

  // The lobby knows whether the player was removed, joined another game, or the round is over.
  const seatOrRoundGone = isStatus(error, 401, 404)
  useEffect(() => {
    if (seatOrRoundGone) void queryClient.invalidateQueries({ queryKey: getGetMyLobbyQueryKey() })
  }, [queryClient, seatOrRoundGone])

  /** Sends one action and keeps the position it leads to, or returns why the server refused it. */
  async function act<Reply>(
    send: Send<Reply>,
    after: (before: PlayerAttemptResponse, reply: Reply) => PlayerAttemptResponse,
    refused: (error: ApiErrorResponse) => Problem = ({ message }) => ({ message }),
  ): Promise<{ reply: Reply } | { problem: Problem }> {
    const before = queryClient.getQueryData<PlayerAttemptResponse>(queryKey)!
    const action = { clientActionId: crypto.randomUUID(), expectedRevision: before.revision }
    // A read that is still on its way would bring back the position before this action.
    void queryClient.cancelQueries({ queryKey })
    try {
      const reply = await mutateAsync(() => send(action, { signal: AbortSignal.timeout(ANSWER_WITHIN_MS) })) as Reply
      const next = after(before, reply)
      setKnown(next.revision)
      queryClient.setQueryData(queryKey, next)
      return { reply }
    } catch (error) {
      // Without an answer the player has left the round, and nobody sees this any more.
      if (!(error instanceof ApiError) || noAnswer(error)) return { problem: { message: '' } }
      if (error.status !== 400) {
        void queryClient.invalidateQueries({ queryKey: getGetMyLobbyQueryKey() })
        await refetch()
      }
      return { problem: refused(error.body as ApiErrorResponse) }
    }
  }

  const head = view?.head ?? undefined
  const goOn = async (send: Send<AttemptReplyResponse>, restart = false) => {
    const result = await act(send, (before, reply) => afterHistoryAction(before, reply, restart))
    return 'problem' in result ? result.problem : null
  }
  const actions: BoardActions<Promise<Outcome>> & { restart: () => Promise<Outcome> } = {
    async saveMove(move) {
      const result = await act(
        (action, options) => submitMyMove(roundNumber, { ...action, expectedHead: head, move }, options),
        (before, reply) => afterMove(before, move, reply),
        error => moveProblem(attempt!, move, error),
      )
      return 'problem' in result ? result.problem : null
    },
    undo: () => goOn((action, options) => undoMyMove(roundNumber, action, options)),
    redo: () => goOn((action, options) => redoMyMove(roundNumber, action, options)),
    restart: () => goOn((action, options) => restartMyAttempt(roundNumber, action, options), true),
    continueFrom: step => goOn((action, options) => moveMyAttemptToStep(roundNumber, { ...action, target: step ?? undefined }, options)),
    async submitAnswer(answer) {
      const result = await act(
        (action, options) => submitMyFinalAnswer(roundNumber, { ...action, expectedHead: head, ...answer }, options),
        afterAnswer,
      )
      if ('problem' in result) return result.problem
      const { failure, message } = result.reply
      if (failure) return { part: failure, message: message! }
      // The reply has no finish time.
      void refetch()
      return null
    },
  }

  return {
    /** The attempt as the server last showed it, and as the board takes it. */
    view, attempt,
    /** The attempt couldn't be read, and there is none to show. */
    failed: isError && !view && !seatOrRoundGone,
    readAgain: () => void refetch(),
    /** Goes up when the player went on somewhere else, so what they were entering here no longer fits. */
    movedOn,
    actions,
  }
}
