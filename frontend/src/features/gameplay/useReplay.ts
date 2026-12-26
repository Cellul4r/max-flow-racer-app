import { useEffect, useMemo, useState } from 'react'
import { prefersLessMotion } from '@/lib/reducedMotion'
import { framesOf } from './replay'
import type { ReplayMove } from './replay'

/**
 * Plays the moves once, by itself. The player can stop it, and step from move to move. For players who
 * want less motion it has one picture per move, and waits at the first one.
 */
export function useReplay(moves: ReplayMove[]) {
  const [still] = useState(prefersLessMotion)
  const frames = useMemo(() => framesOf(moves, still), [moves, still])
  const [at, setAt] = useState(0)
  const [going, setGoing] = useState(!still)
  const frame = frames[at]
  const playing = going && frame.ms !== null

  useEffect(() => {
    if (!playing) return
    const timer = window.setTimeout(() => setAt(at + 1), frame.ms!)
    return () => window.clearTimeout(timer)
  }, [playing, at, frame])

  /** Stops at a whole move, or at the end, which comes after the last one. */
  const stopAt = (move: number) => () => {
    setAt(move === moves.length ? frames.length - 1 : frames.findIndex(frame => frame.move === move && frame.saved))
    setGoing(false)
  }
  const move = frame.move ?? moves.length

  return {
    frame,
    playing,
    /** Nothing follows until the replay starts over. */
    ended: frame.move === null,
    playOrPause: () => {
      if (frame.move === null) setAt(0)
      setGoing(!playing)
    },
    /** None at the first move. */
    previous: move > 0 ? stopAt(move - 1) : undefined,
    /** None at the end. */
    next: move < moves.length ? stopAt(move + 1) : undefined,
  }
}
