import { useQueryClient } from '@tanstack/react-query'
import type { GameConfigurationResponse } from '@/api/generated/models'
import { loadEditGamePage } from '@/features/game-editor/load'
import { gameQueryOptions, problemQueryOptions } from '@/features/game-editor/queries'

/** Preload helpers shared by a game row's title link, Edit button, and Preview button. */
export function usePreloadGameEditor(game: GameConfigurationResponse) {
  const queryClient = useQueryClient()
  const preloadProblems = () => {
    for (const round of game.rounds) void queryClient.prefetchQuery(problemQueryOptions(round.problemId))
  }
  const preloadEditor = () => {
    void loadEditGamePage()
    void queryClient.prefetchQuery(gameQueryOptions(game.id))
    preloadProblems()
  }
  return { preloadProblems, preloadEditor }
}
