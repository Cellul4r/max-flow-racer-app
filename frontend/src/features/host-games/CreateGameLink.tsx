import { Link } from 'react-router'
import { Plus } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { loadNewGamePage } from '@/features/game-editor/load'

/** Opens New game. Pointing at it or focusing it starts loading the editor, so the click opens it at once. */
export function CreateGameLink() {
  return (
    <Button asChild className="h-11 px-4">
      <Link to="/host/games/new" onMouseEnter={() => void loadNewGamePage()} onFocus={() => void loadNewGamePage()}>
        <Plus aria-hidden />
        Create game
      </Link>
    </Button>
  )
}
