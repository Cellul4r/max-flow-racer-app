import { useId } from 'react'
import { Clock, Ellipsis, SignalHigh, SignalLow, SignalMedium, Trash2 } from 'lucide-react'
import type { GameConfigurationResponse, GameConfigurationResponseDifficulty } from '@/api/generated/models'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from '@/components/ui/card'
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu'
import { difficultyLabel, editedLabel, modeLabel, roundsSummary } from './format'

// The bars show the level at a glance; the word next to them carries the meaning.
const difficultyIcon: Record<GameConfigurationResponseDifficulty, typeof SignalLow> = {
  EASY: SignalLow,
  MEDIUM: SignalMedium,
  HARD: SignalHigh,
}

/** One saved game. Edit and Launch join the footer once their pages exist (WEB-3, WEB-4). */
export function GameCard({ game, onDelete }: { game: GameConfigurationResponse; onDelete: () => void }) {
  const titleId = useId()
  const DifficultyIcon = difficultyIcon[game.difficulty]

  return (
    <article aria-labelledby={titleId}>
      <Card className="h-full">
        <CardHeader>
          <CardTitle>
            <h2 id={titleId} className="text-lg font-semibold">{game.title}</h2>
          </CardTitle>
          {game.description && <CardDescription>{game.description}</CardDescription>}
        </CardHeader>
        <CardContent className="flex flex-1 flex-col gap-3 border-t pt-4">
          <p className="flex items-center gap-2 tabular-nums">
            <Clock aria-hidden className="size-4 text-muted-foreground" />
            {roundsSummary(game.rounds)}
          </p>
          <ul className="flex flex-wrap gap-2" aria-label="Settings">
            <li>
              <Badge variant="outline" className={game.mode === 'GUIDED' ? 'bg-accent text-accent-foreground' : undefined}>
                {modeLabel[game.mode]}
              </Badge>
            </li>
            <li>
              <Badge variant="outline">
                <DifficultyIcon aria-hidden className="text-primary" />
                {difficultyLabel[game.difficulty]}
              </Badge>
            </li>
            {game.penaltiesEnabled && (
              <li>
                <Badge variant="outline" className="border-(--warning) bg-(--warning-surface) text-(--warning)">
                  Penalties on
                </Badge>
              </li>
            )}
          </ul>
          <p className="text-xs text-muted-foreground">{editedLabel(game.updatedAt)}</p>
        </CardContent>
        <CardFooter className="justify-end gap-2 bg-transparent">
          <DropdownMenu>
            <DropdownMenuTrigger asChild>
              <Button variant="outline" size="icon" aria-label={`More actions for ${game.title}`}>
                <Ellipsis aria-hidden />
              </Button>
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end">
              <DropdownMenuItem variant="destructive" onSelect={onDelete}>
                <Trash2 aria-hidden />
                Delete
              </DropdownMenuItem>
            </DropdownMenuContent>
          </DropdownMenu>
        </CardFooter>
      </Card>
    </article>
  )
}
