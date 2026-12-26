import { Link } from 'react-router'
import type { GameConfigurationResponse } from '@/api/generated/models'
import { Button } from '@/components/ui/button'
import { usePreloadGameEditor } from './usePreloadGameEditor'

/**
 * Opens a game's editor. Pointing at it or focusing it loads the editor's code, the game and every
 * round's problem, so the editor usually opens already filled in.
 */
export function EditGameLink({ game }: { game: GameConfigurationResponse }) {
  const { preloadEditor } = usePreloadGameEditor(game)
  return (
    <Button asChild variant="outline" className="h-11 px-3.5">
      <Link to={`/host/games/${game.id}/edit`} aria-label={`Edit ${game.title}`} onMouseEnter={preloadEditor} onFocus={preloadEditor}>
        Edit
      </Link>
    </Button>
  )
}
