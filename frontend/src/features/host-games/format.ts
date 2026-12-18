import type {
  GameConfigurationResponse,
  GameConfigurationResponseDifficulty,
  GameConfigurationResponseMode,
  Round,
} from '@/api/generated/models'

export const difficultyLabel: Record<GameConfigurationResponseDifficulty, string> = {
  EASY: 'Easy',
  MEDIUM: 'Medium',
  HARD: 'Hard',
}

export const modeLabel: Record<GameConfigurationResponseMode, string> = {
  GUIDED: 'Guided Mode',
  CHALLENGE: 'Challenge Mode',
}

/** "3 rounds · 8, 10, 12 min": the round count, then each round's time limit in order. */
export function roundsSummary(rounds: Round[]): string {
  const count = `${rounds.length} ${rounds.length === 1 ? 'round' : 'rounds'}`
  const minutes = rounds.map(round => round.timeLimitMinutes).join(', ')
  return `${count} · ${minutes} min`
}

const editedDate = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', year: 'numeric' })

/** "Edited 2 Dec 2026", in the host's own time zone. */
export function editedLabel(updatedAt: string): string {
  return `Edited ${editedDate.format(new Date(updatedAt))}`
}

/** The API lists games by ID; hosts look for the game they worked on last, so it comes first. */
export function newestFirst(games: GameConfigurationResponse[]): GameConfigurationResponse[] {
  return games.toSorted((a, b) => Date.parse(b.updatedAt) - Date.parse(a.updatedAt))
}
