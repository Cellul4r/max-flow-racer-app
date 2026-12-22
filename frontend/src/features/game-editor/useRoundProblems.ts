import { useCallback, useRef, useState } from 'react'
import { useGenerateProblemPreview } from '@/api/generated/problems/problems'
import { problemFromPreview, type Difficulty, type RoundProblem } from './form'

export type Generation = 'generating' | 'failed'

/**
 * Gets each round a problem from POST /api/problem-previews. Rounds are told apart by a key that
 * stays with the round when others are added or removed. Only a round's latest request counts: an
 * answer to an earlier click, or for a removed round, is dropped.
 */
export function useRoundProblems(onProblem: (key: string, problem: RoundProblem) => void) {
  const preview = useGenerateProblemPreview()
  const { mutateAsync } = preview
  const [generations, setGenerations] = useState<Record<string, Generation>>({})
  const latest = useRef(new Map<string, number>())

  const settle = useCallback((key: string, generation: Generation | null) => {
    setGenerations(current => {
      const next = { ...current }
      if (generation) next[key] = generation
      else delete next[key]
      return next
    })
  }, [])

  const generate = useCallback((key: string, difficulty: Difficulty) => {
    const ticket = (latest.current.get(key) ?? 0) + 1
    latest.current.set(key, ticket)
    settle(key, 'generating')
    const isLatest = () => latest.current.get(key) === ticket
    mutateAsync({ data: { difficulty } }).then(
      response => {
        if (!isLatest()) return
        try {
          onProblem(key, problemFromPreview(response))
          settle(key, null)
        } catch {
          settle(key, 'failed')
        }
      },
      () => { if (isLatest()) settle(key, 'failed') },
    )
  }, [mutateAsync, onProblem, settle])

  const forget = useCallback((key: string) => {
    latest.current.delete(key)
    settle(key, null)
  }, [settle])

  return {
    generationOf: (key: string): Generation | undefined => generations[key],
    anyGenerating: Object.values(generations).includes('generating'),
    generate,
    forget,
  }
}
