import { getGetGameConfigurationQueryOptions } from '@/api/generated/game-configurations/game-configurations'
import { getGetProblemQueryOptions } from '@/api/generated/problems/problems'

/**
 * The game being edited. It is read when the page opens, but not again when the window regains
 * focus: the editor is built from it, and a refetch must not replace what the host is typing.
 * Reload (after a 409) fetches it on purpose.
 */
export function gameQueryOptions(id: number) {
  return getGetGameConfigurationQueryOptions(id, { query: { refetchOnWindowFocus: false, refetchOnReconnect: false } })
}

/** A saved problem never changes, so it is fetched once. */
export function problemQueryOptions(id: number) {
  return getGetProblemQueryOptions(id, { query: { staleTime: Infinity } })
}
