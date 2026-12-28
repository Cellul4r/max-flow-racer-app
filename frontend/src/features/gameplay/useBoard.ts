import { useEffect, useState } from 'react'
import type { MoveRequest } from '@/api/generated/models'
import { visibleHistory } from './rules/attempt'
import type { Attempt, Problem } from './rules/attempt'
import type { FinalAnswer } from './rules/finalAnswer'
import { useFinalAnswer } from './final-answer/useFinalAnswer'
import { useMove } from './move/useMove'

/** Why an action was refused, or null. */
export type Outcome = Problem | null

/** What a player can do with their attempt. The playground answers at once, a real round once the server has. */
export type BoardActions<Reply = Outcome | Promise<Outcome>> = {
  saveMove: (move: MoveRequest) => Reply
  undo: () => Reply
  redo: () => Reply
  /** Goes on from a listed move, or from the start (null). */
  continueFrom: (step: number | null) => Reply
  /** Clears the list of moves. The playground has "Start again" instead. */
  restart?: () => Reply
  submitAnswer: (answer: FinalAnswer) => Reply
}

export type Board = ReturnType<typeof useBoard>

const AT_START = "You're now at the start."
/** An answer that takes longer than this is worth a word. */
const LONG_MS = 1_000

/**
 * Everything a player does on a board: the move and the final answer they are entering, and looking back
 * at earlier moves. The actions belong to the page, so this doesn't know who checks them. It takes one
 * at a time. `said` is something to tell the player at the start.
 */
export function useBoard(attempt: Attempt, actions: BoardActions, said?: string) {
  const [sending, setSending] = useState(false)
  const saving = useLong(sending)
  const move = useMove(attempt, request => send(() => actions.saveMove(request)), { blocked: sending, said })
  const answer = useFinalAnswer(attempt, request => send(() => actions.submitAnswer(request)), sending)
  const [movesOpen, setMovesOpen] = useState(false)
  // The move the player is looking at; its step is null for the start.
  const [viewed, setViewed] = useState<{ step: number | null } | null>(null)
  const [asksToRestart, setAsksToRestart] = useState(false)

  /** Nothing can be done until the answer is there. One that comes at once changes nothing on the way. */
  async function send(action: () => Outcome | Promise<Outcome>): Promise<Outcome> {
    const outcome = action()
    if (!(outcome instanceof Promise)) return outcome
    setSending(true)
    try {
      return await outcome
    } finally {
      setSending(false)
    }
  }

  /** The player goes on from another move in their list, once that is accepted. */
  async function goOn(action: () => Outcome | Promise<Outcome>, words: string) {
    const problem = await send(action)
    if (problem) {
      move.refuse(problem.message)
      return
    }
    answer.close()
    setViewed(null)
    move.clear(words)
  }

  /** Undo, Redo, and "Continue from here". */
  function goTo(action: () => Outcome | Promise<Outcome>, words: string) {
    if (sending) return
    setMovesOpen(false)
    move.dropNumbers(() => void goOn(action, words))
  }

  return {
    attempt, move, answer, viewed, movesOpen, setMovesOpen,
    /** An answer has been on its way for a while. */
    saving,
    lookAt: (step: number | null) => {
      setMovesOpen(false)
      setViewed({ step })
    },
    lookBack: () => setViewed(null),
    undo: () => goTo(actions.undo, 'Move undone.'),
    redo: () => goTo(actions.redo, 'Move redone.'),
    /** Goes on from the move the player is looking at. */
    continueHere: () => {
      const step = viewed!.step
      const number = visibleHistory(attempt).find(entry => entry.step === step)?.number
      goTo(() => actions.continueFrom(step), number === undefined ? AT_START : `You're now at move ${number}.`)
    },
    canRestart: actions.restart !== undefined,
    asksToRestart,
    askToRestart: () => {
      if (sending) return
      setMovesOpen(false)
      setAsksToRestart(true)
    },
    keepMoves: () => setAsksToRestart(false),
    restart: () => {
      setAsksToRestart(false)
      void goOn(async () => {
        const problem = await actions.restart!()
        if (!problem) answer.reset()
        return problem
      }, AT_START)
    },
    /** Forgets everything that was entered, for a fresh start. */
    clear: () => {
      answer.reset()
      setViewed(null)
      move.clear()
    },
  }
}

/** True once something has gone on for more than a second, until it ends. */
function useLong(going: boolean): boolean {
  const [long, setLong] = useState(false)
  useEffect(() => {
    if (!going) return
    const timer = window.setTimeout(() => setLong(true), LONG_MS)
    return () => {
      window.clearTimeout(timer)
      setLong(false)
    }
  }, [going])
  return long
}
