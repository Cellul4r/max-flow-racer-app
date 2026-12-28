import { describe, expect, it } from 'vitest'
import { ApiError } from '@/api/http'
import type { GameConfigurationResponse, ProblemResponse } from '@/api/generated/models'
import { easyGraph, mediumGraph } from '@/test/networks'
import { fromResponse, gameFormSchema, hasChanges, newGameValues, newRound, problemFromPreview, saveErrorToForm, toRequest, toUpdateRequest, type GameFormValues, type RoundProblem } from './form'

const problem: RoundProblem = { kind: 'PREVIEW', difficulty: 'EASY', generatorVersion: 'dag-v1', requestedSeed: '42', graph: easyGraph }

/** A form the schema accepts: a title and one round with a problem. */
function validValues(changes: Partial<GameFormValues> = {}): GameFormValues {
  return { ...newGameValues(), title: 'Flow race', rounds: [newRound({ timeLimitMinutes: '10', problem })], ...changes }
}

/** The schema's messages by path, such as { 'rounds.0.timeLimitMinutes': ['Enter a whole number…'] }. */
function errorsOf(values: GameFormValues) {
  const result = gameFormSchema.safeParse(values)
  if (result.success) return {}
  const errors: Record<string, string[]> = {}
  for (const issue of result.error.issues) (errors[issue.path.join('.')] ??= []).push(issue.message)
  return errors
}

describe('newGameValues', () => {
  it('starts as an Easy Guided game with penalties off, watching on, and one 10-minute round still waiting for its problem', () => {
    expect(newGameValues()).toEqual({
      title: '',
      description: '',
      difficulty: 'EASY',
      mode: 'GUIDED',
      penaltiesEnabled: false,
      spectatingEnabled: true,
      rounds: [{ key: expect.any(String), timeLimitMinutes: '10', problem: null }],
    })
  })

  it('gives every round its own key, so a problem that arrives late finds its round', () => {
    expect(newRound().key).not.toBe(newRound().key)
  })
})

describe('gameFormSchema', () => {
  it('accepts a game with a title and a round that has its problem', () => {
    expect(errorsOf(validValues())).toEqual({})
  })

  it.each(['', '   '])('asks for a title when it is %j', title => {
    expect(errorsOf(validValues({ title }))).toEqual({ title: ['Enter a title.'] })
  })

  it('keeps a title exactly as typed, spaces included', () => {
    const result = gameFormSchema.parse(validValues({ title: '  Flow race  ' }))

    expect(result.title).toBe('  Flow race  ')
  })

  it('accepts a title up to 100 characters and rejects longer ones', () => {
    expect(errorsOf(validValues({ title: 'a'.repeat(100) }))).toEqual({})
    expect(errorsOf(validValues({ title: 'a'.repeat(101) }))).toEqual({
      title: ['Keep the title to 100 characters or fewer.'],
    })
    expect(errorsOf(validValues({ title: ' '.repeat(101) }))).toEqual({
      title: ['Enter a title.'],
    })
  })

  it('accepts a description up to 500 characters and rejects longer ones', () => {
    expect(errorsOf(validValues({ description: 'd'.repeat(500) }))).toEqual({})
    expect(errorsOf(validValues({ description: 'd'.repeat(501) }))).toEqual({
      description: ['Keep the description to 500 characters or fewer.'],
    })
  })

  it.each(['0', '121', '99999', '1.5', '', 'abc', '-3'])('rejects %j minutes', timeLimitMinutes => {
    expect(errorsOf(validValues({ rounds: [newRound({ timeLimitMinutes, problem })] }))).toEqual({
      'rounds.0.timeLimitMinutes': ['Enter a whole number of minutes from 1 to 120.'],
    })
  })

  it.each(['1', '45', '120'])('accepts %j minutes', timeLimitMinutes => {
    expect(errorsOf(validValues({ rounds: [newRound({ timeLimitMinutes, problem })] }))).toEqual({})
  })

  it.each([0, 4])('rejects a game of %i rounds', count => {
    const rounds = Array.from({ length: count }, () => (newRound({ timeLimitMinutes: '10', problem })))

    expect(errorsOf(validValues({ rounds }))).toEqual({ rounds: ['A game has 1 to 3 rounds.'] })
  })

  it('accepts three rounds', () => {
    const rounds = Array.from({ length: 3 }, () => (newRound({ timeLimitMinutes: '10', problem })))

    expect(errorsOf(validValues({ rounds }))).toEqual({})
  })

  it('allows penalties only in Challenge Mode', () => {
    expect(errorsOf(validValues({ mode: 'GUIDED', penaltiesEnabled: true }))).toEqual({
      penaltiesEnabled: ['Penalties are only available in Challenge Mode.'],
    })
    expect(errorsOf(validValues({ mode: 'CHALLENGE', penaltiesEnabled: true }))).toEqual({})
  })

  it('asks for a new problem in a round whose problem is of another difficulty', () => {
    const rounds = [newRound({ problem }), newRound({ problem: { ...problem, difficulty: 'MEDIUM' } })]

    expect(errorsOf(validValues({ rounds }))).toEqual({ 'rounds.1.problem': ['This round needs a new problem. Regenerate it.'] })
  })

  it('waits for every round to have its problem', () => {
    const rounds = [newRound({ timeLimitMinutes: '10', problem }), newRound({ timeLimitMinutes: '10', problem: null })]

    expect(errorsOf(validValues({ rounds }))).toEqual({ 'rounds.1.problem': ['Wait until every round has a problem.'] })
  })
})

describe('problemFromPreview', () => {
  it('keeps what a save needs, and the graph to draw', () => {
    const response = { difficulty: 'EASY' as const, generatorVersion: 'dag-v1', requestedSeed: '42', graph: easyGraph }

    expect(problemFromPreview(response)).toEqual(problem)
  })

  it.each(['difficulty', 'generatorVersion', 'requestedSeed', 'graph'])('refuses a preview without its %s', missing => {
    const response = { difficulty: 'EASY' as const, generatorVersion: 'dag-v1', requestedSeed: '42', graph: easyGraph, [missing]: undefined }

    expect(() => problemFromPreview(response)).toThrow(`The problem preview has no ${missing}.`)
  })
})

describe('toRequest', () => {
  it('sends the settings as entered and numbers the rounds by position', () => {
    const other: RoundProblem = { ...problem, requestedSeed: '-7' }
    const values = validValues({
      title: '  Flow race  ',
      description: 'Week 3 practice',
      difficulty: 'HARD',
      mode: 'CHALLENGE',
      penaltiesEnabled: true,
      spectatingEnabled: false,
      rounds: [newRound({ timeLimitMinutes: '8', problem }), newRound({ timeLimitMinutes: '12', problem: other })],
    })

    expect(toRequest(values)).toEqual({
      title: '  Flow race  ',
      description: 'Week 3 practice',
      difficulty: 'HARD',
      mode: 'CHALLENGE',
      penaltiesEnabled: true,
      spectatingEnabled: false,
      rounds: [
        { roundNumber: 1, timeLimitMinutes: 8, problem: { type: 'PREVIEW', generatorVersion: 'dag-v1', requestedSeed: '42' } },
        { roundNumber: 2, timeLimitMinutes: 12, problem: { type: 'PREVIEW', generatorVersion: 'dag-v1', requestedSeed: '-7' } },
      ],
    })
  })

  it.each(['', '   '])('leaves out a description of %j', description => {
    expect(toRequest(validValues({ description }))).not.toHaveProperty('description')
  })
})

describe('saveErrorToForm', () => {
  const badRequest = (errors?: { field: string; message: string }[]) =>
    new ApiError(400, { message: 'One or more request fields are invalid.', ...(errors ? { errors } : {}) })

  it('puts each field error the server names onto that field of the form', () => {
    const error = badRequest([
      { field: 'title', message: 'Enter a title.' },
      { field: 'description', message: 'Keep the description to 500 characters or fewer.' },
      { field: 'rounds[1].timeLimitMinutes', message: 'Enter a whole number of minutes from 1 to 120.' },
      { field: 'rounds[0].problem', message: 'This round needs a new problem. Regenerate it.' },
    ])

    expect(saveErrorToForm(error)).toEqual({
      fieldErrors: [
        { name: 'title', message: 'Enter a title.' },
        { name: 'description', message: 'Keep the description to 500 characters or fewer.' },
        { name: 'rounds.1.timeLimitMinutes', message: 'Enter a whole number of minutes from 1 to 120.' },
        { name: 'rounds.0.problem', message: 'This round needs a new problem. Regenerate it.' },
      ],
      formError: null,
    })
  })

  it('reads the field paths of an update, which sit under configuration.', () => {
    const error = badRequest([{ field: 'configuration.penaltiesEnabled', message: 'Penalties are only available in Challenge Mode.' }])

    expect(saveErrorToForm(error).fieldErrors).toEqual([
      { name: 'penaltiesEnabled', message: 'Penalties are only available in Challenge Mode.' },
    ])
  })

  it.each(['$', 'rounds[0].roundNumber', 'rounds[0].problem.type', 'configuration'])(
    'turns an error about %j, which the form has no field for, into one message for the form',
    field => {
      expect(saveErrorToForm(badRequest([{ field, message: 'must not be null' }]))).toEqual({
        fieldErrors: [],
        formError: "The game couldn't be saved. Check the form and try again.",
      })
    },
  )

  it('says how long to wait after saving too often', () => {
    const message = 'You did this very often. Please try again in 1 minute.'

    expect(saveErrorToForm(new ApiError(429, { message }))).toEqual({ fieldErrors: [], formError: message })
  })

  it('has its own words when something in front of the server refuses without a sentence', () => {
    expect(saveErrorToForm(new ApiError(429, '<html>Too Many Requests</html>')).formError)
      .toBe("The game couldn't be saved. Try again.")
  })

  it('turns a refusal that names no field into one message for the form', () => {
    expect(saveErrorToForm(badRequest())).toEqual({
      fieldErrors: [],
      formError: "The game couldn't be saved. Check the form and try again.",
    })
  })

  it.each([
    ['a server failure', new ApiError(500, { message: 'An unexpected server error occurred.' })],
    ['no connection', new TypeError('Failed to fetch')],
  ])('asks to try again after %s', (_, error) => {
    expect(saveErrorToForm(error)).toEqual({ fieldErrors: [], formError: "The game couldn't be saved. Try again." })
  })
})

describe('hasChanges', () => {
  it('ignores a problem arriving on its own: the host has typed nothing to lose', () => {
    expect(hasChanges(validValues({ title: '' }), newGameValues())).toBe(false)
  })

  it.each<[string, Partial<GameFormValues>]>([
    ['a title', { title: 'Flow race' }],
    ['a description', { description: 'Week 3' }],
    ['the difficulty', { difficulty: 'HARD' }],
    ['the mode', { mode: 'CHALLENGE' }],
    ['penalties', { penaltiesEnabled: true }],
    ['watching', { spectatingEnabled: false }],
    ['a time limit', { rounds: [newRound({ timeLimitMinutes: '12', problem: null })] }],
    ['another round', { rounds: [newRound({ timeLimitMinutes: '10', problem: null }), newRound({ timeLimitMinutes: '10', problem: null })] }],
  ])('counts a change to %s', (_, changes) => {
    expect(hasChanges({ ...newGameValues(), ...changes }, newGameValues())).toBe(true)
  })
})

describe('editing a saved game', () => {
  const saved: GameConfigurationResponse = {
    id: 42, revision: 3, title: 'Graph basics', description: 'Warm-up for week 3',
    difficulty: 'MEDIUM', mode: 'CHALLENGE', penaltiesEnabled: true, spectatingEnabled: false,
    createdAt: '2026-11-20T12:00:00Z', updatedAt: '2026-12-02T12:00:00Z',
    // Listed out of order on purpose: the form follows roundNumber.
    rounds: [
      { roundNumber: 2, timeLimitMinutes: 12, problemId: 9 },
      { roundNumber: 1, timeLimitMinutes: 8, problemId: 5 },
    ],
  }
  const savedProblem = (id: number): ProblemResponse => ({
    id, difficulty: 'MEDIUM', generatorVersion: 'dag-v1', requestedSeed: String(id), graph: mediumGraph, createdAt: '2026-11-20T12:00:00Z',
  })

  it("fills the form from the saved game, each round holding its saved problem", () => {
    expect(fromResponse(saved, [savedProblem(9), savedProblem(5)])).toEqual({
      title: 'Graph basics',
      description: 'Warm-up for week 3',
      difficulty: 'MEDIUM',
      mode: 'CHALLENGE',
      penaltiesEnabled: true,
      spectatingEnabled: false,
      rounds: [
        { key: expect.any(String), timeLimitMinutes: '8', problem: { kind: 'EXISTING', difficulty: 'MEDIUM', problemId: 5, graph: mediumGraph } },
        { key: expect.any(String), timeLimitMinutes: '12', problem: { kind: 'EXISTING', difficulty: 'MEDIUM', problemId: 9, graph: mediumGraph } },
      ],
    })
  })

  it('shows a game saved without a description with an empty one', () => {
    expect(fromResponse({ ...saved, description: undefined }, [savedProblem(9), savedProblem(5)]).description).toBe('')
  })

  it("refuses to fill the form before every round's problem has loaded", () => {
    expect(() => fromResponse(saved, [savedProblem(9)])).toThrow('Problem 5 has not loaded.')
  })

  it('keeps a saved problem by its id and sends a regenerated one as a preview', () => {
    const kept = fromResponse(saved, [savedProblem(9), savedProblem(5)])
    const values = { ...kept, rounds: [kept.rounds[0], newRound({ timeLimitMinutes: '12', problem: { ...problem, difficulty: 'MEDIUM' } })] }

    expect(toRequest(values).rounds).toEqual([
      { roundNumber: 1, timeLimitMinutes: 8, problem: { type: 'EXISTING', problemId: 5 } },
      { roundNumber: 2, timeLimitMinutes: 12, problem: { type: 'PREVIEW', generatorVersion: 'dag-v1', requestedSeed: '42' } },
    ])
  })

  it('sends an update with the revision the host started from', () => {
    const values = fromResponse(saved, [savedProblem(9), savedProblem(5)])

    expect(toUpdateRequest(values, 3)).toEqual({ configuration: toRequest(values), expectedRevision: 3 })
  })

  it('asks the host to reload when the game was changed somewhere else since they opened it', () => {
    expect(saveErrorToForm(new ApiError(409, { message: 'stale revision' }))).toEqual({
      fieldErrors: [],
      formError: 'This game was changed somewhere else. Reload to see the latest version.',
      stale: true,
    })
  })

  it('says so when the game was deleted while the host was editing it', () => {
    expect(saveErrorToForm(new ApiError(404, { message: 'not found' }))).toEqual({
      fieldErrors: [],
      formError: 'This game no longer exists.',
    })
  })
})

