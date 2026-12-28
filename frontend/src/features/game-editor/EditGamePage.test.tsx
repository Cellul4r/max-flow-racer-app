import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { delay, http, HttpResponse } from 'msw'
import { beforeAll, describe, expect, it } from 'vitest'
import type { GameConfigurationResponse, ProblemResponse, UpdateGameConfigurationRequest } from '@/api/generated/models'
import { server } from '@/test/server'
import { renderWithProviders, testOrigin, useTestApiOrigin } from '@/test/render'
import { getGetGameConfigurationQueryKey } from '@/api/generated/game-configurations/game-configurations'
import App from '@/App'
import { gamesUrl, markedGraph, markerOf, round, serveLoggedInHost, servePreviews } from './editorTestHelpers'
import { loadEditGamePage } from './load'

const gameUrl = `${gamesUrl}/42`

const graphBasics: GameConfigurationResponse = {
  id: 42, revision: 3, title: 'Graph basics', description: 'Warm-up for week 3',
  difficulty: 'MEDIUM', mode: 'CHALLENGE', penaltiesEnabled: true, spectatingEnabled: false,
  createdAt: '2026-11-20T12:00:00Z', updatedAt: '2026-12-02T12:00:00Z',
  rounds: [
    { roundNumber: 1, timeLimitMinutes: 8, problemId: 5 },
    { roundNumber: 2, timeLimitMinutes: 12, problemId: 9 },
  ],
}

/** A saved Medium problem whose graph is marked 200 + id (see markerOf). */
function savedProblem(id: number): ProblemResponse {
  return { id, difficulty: 'MEDIUM', generatorVersion: 'dag-v1', requestedSeed: String(id), graph: markedGraph('MEDIUM', 200 + id), createdAt: '2026-11-20T12:00:00Z' }
}

/** Serves the game and its problems; `game` is read on every request, so a test can change it. */
function serveGame(state: { game: GameConfigurationResponse } = { game: graphBasics }) {
  server.use(
    http.get(gameUrl, () => HttpResponse.json(state.game)),
    http.get(`${testOrigin}/api/problems/:id`, ({ params }) => HttpResponse.json(savedProblem(Number(params.id)))),
  )
  return state
}

function openEditGame(id = 42) {
  serveLoggedInHost()
  return renderWithProviders(<App />, { route: `/host/games/${id}/edit` })
}

describe('Edit game', () => {
  useTestApiOrigin()
  beforeAll(() => loadEditGamePage())

  it('shows a placeholder shaped like the editor while the game loads', async () => {
    server.use(http.get(gameUrl, () => delay('infinite')))

    openEditGame()

    expect(await screen.findByText('Loading the game editor…')).toBeInTheDocument()
  })

  it("opens with the game's saved settings and every round's saved network", async () => {
    serveGame()
    const previews = servePreviews()

    openEditGame()

    expect(await screen.findByRole('heading', { level: 1, name: 'Edit game' })).toBeInTheDocument()
    expect(document.title).toBe('Edit game · MaxFlow Racer')
    expect(screen.getByRole('textbox', { name: 'Title' })).toHaveValue('Graph basics')
    expect(screen.getByRole('textbox', { name: /Description/ })).toHaveValue('Warm-up for week 3')
    expect(screen.getByRole('radio', { name: /Medium/ })).toBeChecked()
    expect(screen.getByRole('radio', { name: /Challenge/ })).toBeChecked()
    expect(screen.getByRole('switch', { name: /Penalty for incorrect final answers/ })).toBeChecked()
    expect(screen.getByRole('switch', { name: /Players who finish can watch others/ })).not.toBeChecked()
    expect(within(round(1)).getByRole('textbox', { name: 'Time limit for round 1' })).toHaveValue('8')
    expect(within(round(2)).getByRole('textbox', { name: 'Time limit for round 2' })).toHaveValue('12')
    expect(await markerOf(1)).toBe(205)
    expect(await markerOf(2)).toBe(209)
    expect(within(round(1)).getByRole('img', { name: 'Network with 7 nodes and 10 edges' })).toBeInTheDocument()
    expect(previews).toEqual([])
  })

  it('saves kept rounds by their saved problem and a regenerated one as a preview, then returns to My games', async () => {
    serveGame()
    servePreviews()
    let sent: UpdateGameConfigurationRequest | undefined
    server.use(
      http.put(gameUrl, async ({ request }) => {
        sent = await request.json() as UpdateGameConfigurationRequest
        return HttpResponse.json({ ...graphBasics, revision: 4 })
      }),
      http.get(gamesUrl, () => HttpResponse.json([{ ...graphBasics, revision: 4 }])),
    )
    const user = userEvent.setup()
    openEditGame()
    await markerOf(2)

    await user.click(within(round(1)).getByRole('button', { name: 'Take 5 minutes off round 1' }))
    await user.click(within(round(2)).getByRole('button', { name: 'Regenerate' }))
    await waitFor(async () => expect(await markerOf(2)).toBe(101))
    await user.click(screen.getByRole('button', { name: 'Save game' }))

    expect(await screen.findByRole('heading', { level: 1, name: 'My games' })).toBeInTheDocument()
    expect(screen.getByText('Game saved')).toHaveAttribute('role', 'status')
    expect(sent).toEqual({
      expectedRevision: 3,
      configuration: {
        title: 'Graph basics', description: 'Warm-up for week 3', difficulty: 'MEDIUM', mode: 'CHALLENGE',
        penaltiesEnabled: true, spectatingEnabled: false,
        rounds: [
          { roundNumber: 1, timeLimitMinutes: 3, problem: { type: 'EXISTING', problemId: 5 } },
          { roundNumber: 2, timeLimitMinutes: 12, problem: { type: 'PREVIEW', generatorVersion: 'dag-v1', requestedSeed: '1' } },
        ],
      },
    })
  })

  it('asks before a new difficulty replaces every saved problem', async () => {
    serveGame()
    const previews = servePreviews()
    const user = userEvent.setup()
    openEditGame()
    await markerOf(2)

    await user.click(screen.getByRole('radio', { name: /Hard/ }))
    const ask = screen.getByRole('alertdialog', { name: 'Change difficulty to Hard?' })
    expect(ask).toHaveTextContent('Every round gets a new problem.')
    await user.click(within(ask).getByRole('button', { name: 'Cancel' }))

    expect(screen.getByRole('radio', { name: /Medium/ })).toBeChecked()
    expect(await markerOf(1)).toBe(205)
    expect(previews).toEqual([])

    await user.click(screen.getByRole('radio', { name: /Hard/ }))
    await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Change and regenerate' }))

    expect(screen.getByRole('radio', { name: /Hard/ })).toBeChecked()
    expect(await within(round(1)).findByRole('img', { name: 'Network with 9 nodes and 15 edges' })).toBeInTheDocument()
    expect(await within(round(2)).findByRole('img', { name: 'Network with 9 nodes and 15 edges' })).toBeInTheDocument()
    expect(previews).toEqual(['HARD', 'HARD'])
  })

  it('offers to reload when someone else saved the game meanwhile, and shows their version', async () => {
    const state = serveGame()
    server.use(http.put(gameUrl, () => HttpResponse.json({ message: 'The game configuration was changed by another request.' }, { status: 409 })))
    const user = userEvent.setup()
    openEditGame()
    await markerOf(2)

    await user.click(screen.getByRole('button', { name: 'Save game' }))
    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('This game was changed somewhere else. Reload to see the latest version.')
    state.game = { ...graphBasics, revision: 4, title: 'Graph basics, week 4' }
    await user.click(within(alert).getByRole('button', { name: 'Reload' }))

    expect(await screen.findByDisplayValue('Graph basics, week 4')).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('says so when the game no longer exists', async () => {
    server.use(http.get(`${gamesUrl}/77`, () => HttpResponse.json({ message: 'Game configuration not found' }, { status: 404 })))

    openEditGame(77)

    expect(await screen.findByRole('heading', { level: 1, name: 'This game no longer exists.' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Back to my games' })).toHaveAttribute('href', '/host/games')
  })

  it("offers to try again when the game couldn't be loaded", async () => {
    let calls = 0
    server.use(http.get(gameUrl, () => {
      calls += 1
      return calls === 1 ? HttpResponse.json({ message: 'Unexpected server error' }, { status: 500 }) : HttpResponse.json(graphBasics)
    }))
    server.use(http.get(`${testOrigin}/api/problems/:id`, ({ params }) => HttpResponse.json(savedProblem(Number(params.id)))))
    const user = userEvent.setup()
    openEditGame()

    expect(await screen.findByRole('alert')).toHaveTextContent("This game couldn't be loaded.")
    await user.click(screen.getByRole('button', { name: 'Try again' }))

    expect(await screen.findByRole('heading', { level: 1, name: 'Edit game' })).toBeInTheDocument()
  })

  it('asks before Cancel throws away changes', async () => {
    serveGame()
    server.use(http.get(gamesUrl, () => HttpResponse.json([graphBasics])))
    const user = userEvent.setup()
    openEditGame()
    await markerOf(2)

    await user.type(screen.getByRole('textbox', { name: 'Title' }), '!')
    await user.click(screen.getByRole('button', { name: 'Cancel' }))
    await user.click(within(screen.getByRole('alertdialog', { name: 'Discard your changes?' })).getByRole('button', { name: 'Discard' }))

    expect(await screen.findByRole('heading', { level: 1, name: 'My games' })).toBeInTheDocument()
  })

  it('asks inside the round card before removing a saved round', async () => {
    serveGame()
    const user = userEvent.setup()
    openEditGame()
    await markerOf(2)

    await user.click(within(round(2)).getByRole('button', { name: 'Remove round' }))
    const confirm = within(round(2)).getByRole('group', { name: 'Confirm removing round 2' })
    expect(confirm).toHaveTextContent('Remove round 2?')

    await user.click(within(confirm).getByRole('button', { name: 'Cancel' }))
    expect(screen.getAllByRole('group', { name: /^Round \d$/ })).toHaveLength(2)

    await user.click(within(round(2)).getByRole('button', { name: 'Remove round' }))
    await user.click(within(within(round(2)).getByRole('group', { name: 'Confirm removing round 2' })).getByRole('button', { name: 'Remove round' }))
    expect(screen.getAllByRole('group', { name: /^Round \d$/ })).toHaveLength(1)
    expect(screen.getByRole('heading', { name: 'Rounds (1 of 3)' })).toBeInTheDocument()
  })

  it('deletes the game from the editor after asking, and says so on My games', async () => {
    serveGame()
    const deleted: string[] = []
    server.use(
      http.delete(gameUrl, () => {
        deleted.push('42')
        return new HttpResponse(null, { status: 204 })
      }),
      http.get(gamesUrl, () => HttpResponse.json([])),
    )
    const user = userEvent.setup()
    const { queryClient } = openEditGame()
    await markerOf(2)

    await user.click(screen.getByRole('button', { name: 'Delete game' }))
    const dialog = screen.getByRole('alertdialog', { name: 'Delete "Graph basics"?' })
    await user.click(within(dialog).getByRole('button', { name: 'Delete game' }))

    expect(await screen.findByRole('heading', { level: 1, name: 'My games' })).toBeInTheDocument()
    expect(screen.getByText('Game deleted')).toHaveAttribute('role', 'status')
    expect(deleted).toEqual(['42'])
    expect(queryClient.getQueryData(getGetGameConfigurationQueryKey(42))).toBeUndefined()
  })
})

