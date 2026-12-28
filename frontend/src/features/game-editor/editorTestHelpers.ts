import { screen, within } from '@testing-library/react'
import { delay, http, HttpResponse } from 'msw'
import type { GenerateProblemPreviewRequest, Graph } from '@/api/generated/models'
import { server } from '@/test/server'
import { testOrigin } from '@/test/render'
import { easyGraph, hardGraph, mediumGraph } from '@/test/networks'

// Shared by the New game and Edit game tests.

export const previewsUrl = `${testOrigin}/api/problem-previews`
export const gamesUrl = `${testOrigin}/api/game-configurations`

/** Registers an authenticated host for routes wrapped in RequireHostAuth. */
export function serveLoggedInHost() {
  server.use(
    http.get(`${testOrigin}/api/accounts/me`, () => HttpResponse.json({
      email: 'ann@school.com',
      emailConfirmed: true,
      hasPassword: true,
      loginEndsAt: '2026-12-27T18:00:00Z',
      canExtend: true,
      serverTime: '2026-12-27T10:00:00Z',
    })),
  )
}

const graphs: Record<string, Graph> = { EASY: easyGraph, MEDIUM: mediumGraph, HARD: hardGraph }

/** A sample graph of the difficulty whose first edge has capacity `marker`, so it can be told apart on screen. */
export function markedGraph(difficulty: string, marker: number): Graph {
  const graph = graphs[difficulty]
  return { ...graph, edges: graph.edges.map((edge, index) => index === 0 ? { ...edge, capacity: marker } : edge) }
}

/**
 * Answers the nth problem preview with the difficulty's sample graph marked 100 + n, and seed
 * String(n). `slow` delays chosen answers by request number. Returns each request's difficulty, in order.
 */
export function servePreviews({ slow = {} }: { slow?: Record<number, number> } = {}) {
  const requested: string[] = []
  server.use(http.post(previewsUrl, async ({ request }) => {
    const { difficulty } = await request.json() as GenerateProblemPreviewRequest
    requested.push(difficulty)
    const n = requested.length
    if (slow[n]) await delay(slow[n])
    return HttpResponse.json({ difficulty, generatorVersion: 'dag-v1', requestedSeed: String(n), graph: markedGraph(difficulty, 100 + n) })
  }))
  return requested
}

/** The capacity that marks which problem a round shows: 100 + n for the nth preview, 200 + id for a saved problem. */
export async function markerOf(roundNumber: number) {
  const card = await screen.findByRole('group', { name: `Round ${roundNumber}` })
  const drawing = await within(card).findByRole('img', { name: /^Network with/ })
  return Number(within(drawing).getAllByText(/^[12]\d\d$/)[0].textContent)
}

/** Which preview a round shows (see servePreviews). */
export async function problemNumber(roundNumber: number) {
  return await markerOf(roundNumber) - 100
}

export function round(number: number) {
  return screen.getByRole('group', { name: `Round ${number}` })
}
