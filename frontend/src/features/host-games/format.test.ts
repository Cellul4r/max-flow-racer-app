import { describe, expect, it } from 'vitest'
import type { GameConfigurationResponse } from '@/api/generated/models'
import { editedLabel, newestFirst, roundsSummary } from './format'

function game(id: number, updatedAt: string): GameConfigurationResponse {
  return {
    id, revision: 0, title: `Game ${id}`, difficulty: 'EASY', mode: 'GUIDED',
    penaltiesEnabled: false, spectatingEnabled: false,
    createdAt: updatedAt, updatedAt, rounds: [{ roundNumber: 1, timeLimitMinutes: 10, problemId: id }],
  }
}

describe('My games display text', () => {
  it('summarises the rounds and their time limits in order', () => {
    expect(roundsSummary([
      { roundNumber: 1, timeLimitMinutes: 8, problemId: 1 },
      { roundNumber: 2, timeLimitMinutes: 10, problemId: 2 },
      { roundNumber: 3, timeLimitMinutes: 12, problemId: 3 },
    ])).toBe('3 rounds · 8, 10, 12 min')
  })

  it('says "round" for a single round', () => {
    expect(roundsSummary([{ roundNumber: 1, timeLimitMinutes: 10, problemId: 1 }])).toBe('1 round · 10 min')
  })

  it('shows when the game was last edited as day, short month and year', () => {
    // Midday UTC is the same calendar day in every common time zone.
    expect(editedLabel('2026-12-02T12:00:00Z')).toBe('Edited 2 Dec 2026')
  })

  it('lists the most recently edited game first without changing the list it was given', () => {
    const games = [game(1, '2026-11-28T12:00:00Z'), game(2, '2026-12-02T12:00:00Z'), game(3, '2026-12-01T12:00:00Z')]

    expect(newestFirst(games).map(each => each.id)).toEqual([2, 3, 1])
    expect(games.map(each => each.id)).toEqual([1, 2, 3])
  })
})
