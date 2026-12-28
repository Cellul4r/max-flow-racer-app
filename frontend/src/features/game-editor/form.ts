import type { FieldPath } from 'react-hook-form'
import { z } from 'zod'
import { ApiError } from '@/api/http'
import { tooOften } from '@/api/tooOften'
import type {
  ApiErrorResponse,
  GameConfigurationRequest,
  GameConfigurationResponse,
  GenerateProblemPreviewResponse,
  Graph,
  ProblemResponse,
  ProblemSelectionRequest,
  UpdateGameConfigurationRequest,
} from '@/api/generated/models'
import {
  ExistingProblemRequestType,
  GameConfigurationRequestDifficulty,
  GameConfigurationRequestMode,
  PreviewProblemRequestType,
} from '@/api/generated/models'

export type Difficulty = GameConfigurationRequestDifficulty
export type GameMode = GameConfigurationRequestMode

/**
 * A round's problem: a fresh PREVIEW the host has not saved yet, or the EXISTING problem a saved
 * game already uses. Each keeps the difficulty it was made at: the backend rebuilds a preview from
 * its seed at the game's difficulty, and keeps a saved problem only while the difficulty is the same.
 */
export type RoundProblem =
  | { kind: 'PREVIEW'; difficulty: Difficulty; generatorVersion: string; requestedSeed: string; graph: Graph }
  | { kind: 'EXISTING'; difficulty: Difficulty; problemId: number; graph: Graph }

/** One round as the form holds it: minutes as typed, and its problem once one has arrived. */
/** `key` names the round while the host edits, so a problem that arrives late still finds it after rounds are added or removed. */
export type RoundValues = { key: string; timeLimitMinutes: string; problem: RoundProblem | null }

/** What the game editor's form holds, kept apart from the request it is turned into. */
export type GameFormValues = {
  title: string
  description: string
  difficulty: Difficulty
  mode: GameMode
  penaltiesEnabled: boolean
  spectatingEnabled: boolean
  rounds: RoundValues[]
}

/** A new game: Easy, Guided, penalties off, watching on, and one 10-minute round waiting for its problem. */
export function newGameValues(): GameFormValues {
  return {
    title: '',
    description: '',
    difficulty: GameConfigurationRequestDifficulty.EASY,
    mode: GameConfigurationRequestMode.GUIDED,
    penaltiesEnabled: false,
    spectatingEnabled: true,
    rounds: [newRound()],
  }
}

let lastRoundKey = 0

/** A 10-minute round waiting for its problem, with a key no other round on the page has. */
export function newRound(changes: Partial<Omit<RoundValues, 'key'>> = {}): RoundValues {
  lastRoundKey += 1
  return { key: `round-${lastRoundKey}`, timeLimitMinutes: '10', problem: null, ...changes }
}

/**
 * The sentences the form shows under a field. The backend answers its own checks of the same rules
 * with the same sentences (errors[].field), so a host reads one wording whichever side catches it.
 */
export const messages = {
  title: 'Enter a title.',
  titleTooLong: 'Keep the title to 100 characters or fewer.',
  descriptionTooLong: 'Keep the description to 500 characters or fewer.',
  timeLimit: 'Enter a whole number of minutes from 1 to 120.',
  penalties: 'Penalties are only available in Challenge Mode.',
  roundCount: 'A game has 1 to 3 rounds.',
  waitForProblem: 'Wait until every round has a problem.',
  needsNewProblem: 'This round needs a new problem. Regenerate it.',
} as const

export const MAX_TITLE_LENGTH = 100
export const MAX_DESCRIPTION_LENGTH = 500
export const MAX_TIME_LIMIT_MINUTES = 120
export const MAX_ROUNDS = 3

const roundSchema = z.object({
  key: z.string(),
  timeLimitMinutes: z.string().refine(
    value => /^\d+$/.test(value) && Number(value) >= 1 && Number(value) <= MAX_TIME_LIMIT_MINUTES,
    messages.timeLimit,
  ),
  problem: z.custom<RoundProblem | null>(value => value !== null && typeof value === 'object', messages.waitForProblem),
})

/**
 * Mirrors the backend's rules so mistakes show before anything is sent (FR-008 to FR-013, FR-017).
 * The title is kept as typed, because the backend keeps it untrimmed too.
 */
export const gameFormSchema = z
  .object({
    title: z.string().superRefine((title, context) => {
      if (title.trim() === '') {
        context.addIssue({ code: 'custom', message: messages.title })
      } else if (title.length > MAX_TITLE_LENGTH) {
        context.addIssue({ code: 'custom', message: messages.titleTooLong })
      }
    }),
    description: z.string().max(MAX_DESCRIPTION_LENGTH, messages.descriptionTooLong),
    difficulty: z.enum(GameConfigurationRequestDifficulty),
    mode: z.enum(GameConfigurationRequestMode),
    penaltiesEnabled: z.boolean(),
    spectatingEnabled: z.boolean(),
    rounds: z.array(roundSchema).min(1, messages.roundCount).max(MAX_ROUNDS, messages.roundCount),
  })
  .refine(values => values.mode === GameConfigurationRequestMode.CHALLENGE || !values.penaltiesEnabled, {
    message: messages.penalties,
    path: ['penaltiesEnabled'],
  })
  .superRefine((values, context) => {
    values.rounds.forEach((round, index) => {
      if (round.problem && round.problem.difficulty !== values.difficulty) {
        context.addIssue({ code: 'custom', message: messages.needsNewProblem, path: ['rounds', index, 'problem'] })
      }
    })
  })

/**
 * A round's problem from POST /api/problem-previews. The generated type marks every field optional,
 * so a preview missing one is refused here rather than saved half-empty.
 */
export function problemFromPreview(response: GenerateProblemPreviewResponse): RoundProblem {
  const { difficulty, generatorVersion, requestedSeed, graph } = response
  if (difficulty === undefined) throw new Error('The problem preview has no difficulty.')
  if (generatorVersion === undefined) throw new Error('The problem preview has no generatorVersion.')
  if (requestedSeed === undefined) throw new Error('The problem preview has no requestedSeed.')
  if (graph === undefined) throw new Error('The problem preview has no graph.')
  return { kind: 'PREVIEW', difficulty, generatorVersion, requestedSeed, graph }
}

/**
 * The request body for POST /api/game-configurations. Call it with values the schema accepted.
 * Rounds are numbered by their position, and an empty description is left out.
 */
export function toRequest(values: GameFormValues): GameConfigurationRequest {
  const { title, description, difficulty, mode, penaltiesEnabled, spectatingEnabled } = values
  return {
    title,
    ...(description.trim() === '' ? {} : { description }),
    difficulty,
    mode,
    penaltiesEnabled,
    spectatingEnabled,
    rounds: values.rounds.map((round, index) => ({
      roundNumber: index + 1,
      timeLimitMinutes: Number(round.timeLimitMinutes),
      problem: problemSelection(round.problem),
    })),
  }
}

function problemSelection(problem: RoundProblem | null): ProblemSelectionRequest {
  if (problem === null) throw new Error('Every round needs a problem before the game is saved.')
  if (problem.kind === 'EXISTING') return { type: ExistingProblemRequestType.EXISTING, problemId: problem.problemId }
  return { type: PreviewProblemRequestType.PREVIEW, generatorVersion: problem.generatorVersion, requestedSeed: problem.requestedSeed }
}

/** The body for PUT /api/game-configurations/{id}: the game, and the revision the host started from. */
export function toUpdateRequest(values: GameFormValues, revision: number): UpdateGameConfigurationRequest {
  return { configuration: toRequest(values), expectedRevision: revision }
}

/**
 * The form for a saved game, from GET /api/game-configurations/{id} and GET /api/problems/{id} for
 * each round. Rounds follow their roundNumber, and each keeps its saved problem.
 */
export function fromResponse(game: GameConfigurationResponse, problems: ProblemResponse[]): GameFormValues {
  const byId = new Map(problems.map(problem => [problem.id, problem]))
  const rounds = game.rounds.toSorted((a, b) => a.roundNumber - b.roundNumber).map(round => {
    const saved = byId.get(round.problemId)
    if (!saved) throw new Error(`Problem ${round.problemId} has not loaded.`)
    return newRound({
      timeLimitMinutes: String(round.timeLimitMinutes),
      problem: { kind: 'EXISTING', difficulty: saved.difficulty, problemId: saved.id, graph: saved.graph },
    })
  })
  return {
    title: game.title,
    description: game.description ?? '',
    difficulty: game.difficulty,
    mode: game.mode,
    penaltiesEnabled: game.penaltiesEnabled,
    spectatingEnabled: game.spectatingEnabled,
    rounds,
  }
}

export const saveFailures = {
  checkForm: "The game couldn't be saved. Check the form and try again.",
  tryAgain: "The game couldn't be saved. Try again.",
  stale: 'This game was changed somewhere else. Reload to see the latest version.',
  gone: 'This game no longer exists.',
} as const

export type SaveErrors = {
  /** Errors for React Hook Form's setError, by form path such as rounds.1.timeLimitMinutes. */
  fieldErrors: { name: FieldPath<GameFormValues>; message: string }[]
  /** One message for the whole form, or null when every error has its field. */
  formError: string | null
  /** Set when someone else saved the game since it was opened (409): the form offers Reload. */
  stale?: true
}

const SETTINGS = new Set(['title', 'description', 'difficulty', 'mode', 'penaltiesEnabled', 'spectatingEnabled', 'rounds'])
const ROUND_FIELD = /^rounds\[(\d+)\]\.(timeLimitMinutes|problem)$/

/**
 * Turns a failed save into errors the form can show. A 400 names its fields the way the request
 * does (rounds[1].timeLimitMinutes, under configuration. on an update); each becomes the matching
 * form path. A field the form has no input for, or a 400 naming none, becomes one form message,
 * as does any other failure.
 */
export function saveErrorToForm(error: unknown): SaveErrors {
  if (error instanceof ApiError && error.status === 409) return { fieldErrors: [], formError: saveFailures.stale, stale: true }
  if (error instanceof ApiError && error.status === 404) return { fieldErrors: [], formError: saveFailures.gone }
  if (!(error instanceof ApiError) || error.status !== 400) {
    return { fieldErrors: [], formError: tooOften(error) ?? saveFailures.tryAgain }
  }

  const violations = (error.body as Partial<ApiErrorResponse> | undefined)?.errors ?? []
  const fieldErrors: SaveErrors['fieldErrors'] = []
  let unplaced = violations.length === 0
  for (const violation of violations) {
    const name = formPath(violation.field.replace(/^configuration\./, ''))
    if (name) fieldErrors.push({ name, message: violation.message })
    else unplaced = true
  }
  return { fieldErrors, formError: unplaced ? saveFailures.checkForm : null }
}

function formPath(field: string): FieldPath<GameFormValues> | null {
  if (SETTINGS.has(field)) return field as FieldPath<GameFormValues>
  const round = ROUND_FIELD.exec(field)
  return round ? (`rounds.${Number(round[1])}.${round[2]}` as FieldPath<GameFormValues>) : null
}

/**
 * Whether leaving would lose something the host did, so Cancel should ask first. A freshly
 * generated problem counts the same as no problem yet: the host can get another at any time.
 */
export function hasChanges(current: GameFormValues, initial: GameFormValues): boolean {
  return JSON.stringify(whatTheHostChose(current)) !== JSON.stringify(whatTheHostChose(initial))
}

function whatTheHostChose(values: GameFormValues) {
  const { title, description, difficulty, mode, penaltiesEnabled, spectatingEnabled, rounds } = values
  return [title, description, difficulty, mode, penaltiesEnabled, spectatingEnabled, rounds.map(round => round.timeLimitMinutes)]
}
