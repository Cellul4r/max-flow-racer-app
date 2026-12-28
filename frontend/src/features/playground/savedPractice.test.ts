import { afterEach, describe, expect, it, vi } from 'vitest'
import { startAttempt, submitFinalAnswer, submitMove, undo } from '@/features/gameplay/rules/attempt'
import type { Attempt, AttemptResult } from '@/features/gameplay/rules/attempt'
import { ruleExamples } from '@/features/gameplay/rules/ruleExamples'
import { savedPractice, savePractice } from './savedPractice'
import type { Practice } from './savedPractice'
import { unused } from './stopwatch'

const { graph, moves, finalAnswers } = ruleExamples
const KEY = 'mfr-practice'

function accepted(result: AttemptResult): Attempt {
  if ('problem' in result) throw new Error(result.problem.message)
  return result.attempt
}
const after = (mode: 'GUIDED' | 'CHALLENGE', ...names: string[]) =>
  names.reduce((attempt, name) => accepted(submitMove(attempt, moves[name])), startAttempt(graph, mode))
const practice = (attempt: Attempt, more: Partial<Practice> = {}): Practice => ({ attempt, answer: null, stopwatch: unused, ...more })

/** Saves a practice, and changes what is stored, as a damaged one would be. */
function damaged(change: (saved: { attempt: Record<string, unknown> } & Record<string, unknown>) => void) {
  savePractice(practice(after('GUIDED', 'S-2-T', 'S-3-T')))
  const saved = JSON.parse(sessionStorage.getItem(KEY)!)
  change(saved)
  sessionStorage.setItem(KEY, JSON.stringify(saved))
}

afterEach(() => {
  vi.restoreAllMocks()
  sessionStorage.clear()
})

describe('what comes back', () => {
  it('is nothing before anything is saved', () => {
    expect(savedPractice()).toBeNull()
  })

  it('is the network, the mode, the moves and the undone ones, and the time', () => {
    const saved = practice(accepted(undo(after('GUIDED', 'S-2-T', 'S-3-T'))), { stopwatch: { before: 4_000, since: 1_766_664_000_000 } })
    savePractice(saved)
    expect(savedPractice()).toEqual(saved)
  })

  it('is every number as the player typed it, also a wrong one in Challenge Mode (FR-072)', () => {
    const right = moves['S-2-T']
    const wrong = { ...right, edits: right.edits.map((edit, index) => index === 0 ? { ...edit, capacity: edit.capacity + 1 } : edit) }
    const saved = practice(accepted(submitMove(startAttempt(graph, 'CHALLENGE'), wrong)))
    savePractice(saved)
    expect(savedPractice()).toEqual(saved)
  })

  it('is the answer too, once the network is solved', () => {
    const { moves: names, answer } = finalAnswers.find(({ failure }) => failure === null)!
    const saved = practice(accepted(submitFinalAnswer(after('GUIDED', ...names), answer)), { answer })
    savePractice(saved)
    expect(savedPractice()).toEqual(saved)
  })
})

describe('a damaged one is left out', () => {
  it.each([
    ['is cut off', () => sessionStorage.setItem(KEY, '{"attempt":{"graph"')],
    ['is something else', () => sessionStorage.setItem(KEY, '[1,2]')],
    ['has no network', () => damaged(saved => { delete saved.attempt.graph })],
    ['has an edge to a node that is not there', () => damaged(saved => { saved.attempt.graph = { ...graph, nodes: graph.nodes.slice(1) } })],
    ['is at a move that is not there', () => damaged(saved => { saved.attempt.head = 3 })],
    ['lists a move that follows itself', () => damaged(saved => { (saved.attempt.steps as { parent: number }[])[1].parent = 2 })],
    ['misses a number', () => damaged(saved => { delete (saved.attempt.steps as { snapshot: Record<string, number> }[])[0].snapshot['1:FORWARD'] })],
    ['has a move over an edge that is not there', () => damaged(saved => { (saved.attempt.steps as { move: { path: { edge: number }[] } }[])[0].move.path[0].edge = 99 })],
    ['is solved without an answer', () => damaged(saved => { saved.attempt.status = 'VERIFIED_FINISHED' })],
    ['has a time that is no number', () => damaged(saved => { saved.stopwatch = { before: 'long', since: null } })],
  ])('when it %s', (_, damage) => {
    damage()
    expect(sessionStorage.getItem(KEY)).not.toBeNull()
    expect(savedPractice()).toBeNull()
  })
})

it('is left out when the browser refuses to keep anything', () => {
  vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => { throw new DOMException('full', 'QuotaExceededError') })
  vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => { throw new DOMException('no', 'SecurityError') })
  expect(() => savePractice(practice(startAttempt(graph, 'GUIDED')))).not.toThrow()
  expect(savedPractice()).toBeNull()
})
