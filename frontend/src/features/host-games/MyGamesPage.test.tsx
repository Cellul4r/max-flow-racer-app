import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { delay, http, HttpResponse } from 'msw'
import { Route, Routes } from 'react-router'
import { describe, expect, it } from 'vitest'
import type { GameConfigurationResponse } from '@/api/generated/models'
import { easyGraph, mediumGraph } from '@/test/networks'
import { server } from '@/test/server'
import { renderWithProviders, testOrigin, useTestApiOrigin } from '@/test/render'
import { MyGamesPage } from './MyGamesPage'

const gamesUrl = `${testOrigin}/api/game-configurations`

const graphBasics: GameConfigurationResponse = {
  id: 42, revision: 3, title: 'Graph basics', description: 'Warm-up for week 3',
  difficulty: 'EASY', mode: 'GUIDED', penaltiesEnabled: false, spectatingEnabled: true,
  createdAt: '2026-11-20T12:00:00Z', updatedAt: '2026-12-02T12:00:00Z',
  rounds: [
    { roundNumber: 1, timeLimitMinutes: 8, problemId: 1 },
    { roundNumber: 2, timeLimitMinutes: 10, problemId: 2 },
    { roundNumber: 3, timeLimitMinutes: 12, problemId: 3 },
  ],
}

const sprint: GameConfigurationResponse = {
  id: 43, revision: 0, title: 'Max-flow sprint',
  difficulty: 'HARD', mode: 'CHALLENGE', penaltiesEnabled: true, spectatingEnabled: false,
  createdAt: '2026-11-28T12:00:00Z', updatedAt: '2026-11-28T12:00:00Z',
  rounds: [
    { roundNumber: 1, timeLimitMinutes: 12, problemId: 4 },
    { roundNumber: 2, timeLimitMinutes: 15, problemId: 5 },
  ],
}

function makeGames(count: number): GameConfigurationResponse[] {
  return Array.from({ length: count }, (_, index) => {
    const id = index + 1
    const day = String(count - index).padStart(2, '0')
    return {
      ...graphBasics,
      id,
      title: `Game ${id}`,
      description: undefined,
      updatedAt: `2026-12-${day}T12:00:00Z`,
    }
  })
}

function row(title: string) {
  return screen.getByRole('article', { name: title })
}

describe('My games', () => {
  useTestApiOrigin()

  it("shows each of the host's saved games, most recently edited first", async () => {
    server.use(http.get(gamesUrl, () => HttpResponse.json([sprint, graphBasics])))

    renderWithProviders(<MyGamesPage />)

    const rows = await screen.findAllByRole('article')
    expect(rows.map(each => within(each).getByRole('heading').textContent))
      .toEqual(['Graph basics', 'Max-flow sprint'])
    expect(document.title).toBe('My games · MaxFlow Racer')

    const basics = within(row('Graph basics'))
    expect(basics.getByText('Warm-up for week 3')).toBeInTheDocument()
    expect(basics.getByText('3 rounds (8, 10, 12 min)')).toBeInTheDocument()
    expect(basics.getByText('Guided Mode')).toBeInTheDocument()
    expect(basics.getByText('Easy')).toBeInTheDocument()
    expect(basics.getByText('Edited 2 Dec 2026')).toBeInTheDocument()
    expect(basics.queryByText('Penalties on')).not.toBeInTheDocument()

    const race = within(row('Max-flow sprint'))
    expect(race.getByText('2 rounds (12, 15 min)')).toBeInTheDocument()
    expect(race.getByText('Challenge Mode')).toBeInTheDocument()
    expect(race.getByText('Hard')).toBeInTheDocument()
    expect(race.getByText('Penalties on')).toBeInTheDocument()
  })

  it('shows row-shaped placeholders and tells screen readers it is loading', async () => {
    server.use(http.get(gamesUrl, () => delay('infinite')))

    renderWithProviders(<MyGamesPage />)

    expect(screen.getByRole('status')).toHaveTextContent('Loading your games…')
    expect(screen.getAllByTestId('game-card-skeleton')).toHaveLength(3)
    expect(screen.queryByRole('article')).not.toBeInTheDocument()
  })

  it('explains what to do when the host has no games yet', async () => {
    server.use(http.get(gamesUrl, () => HttpResponse.json([])))

    renderWithProviders(<MyGamesPage />)

    expect(await screen.findByRole('heading', { name: 'No games yet' })).toBeInTheDocument()
    expect(screen.getByText('Create a game, then launch it to get a game PIN for your class.')).toBeInTheDocument()
    expect(screen.getAllByRole('link', { name: 'Create game' })).toHaveLength(1)
    const header = screen.getByRole('heading', { level: 1, name: 'My games' }).closest('header')!
    expect(within(header).queryByRole('link', { name: 'Create game' })).not.toBeInTheDocument()
    const empty = screen.getByRole('heading', { name: 'No games yet' }).closest('section')!
    expect(within(empty).getByRole('link', { name: 'Create game' })).toHaveAttribute('href', '/host/games/new')
  })

  it('offers to create a game from the header once the host has saved games', async () => {
    server.use(http.get(gamesUrl, () => HttpResponse.json([graphBasics])))

    renderWithProviders(<MyGamesPage />)

    const header = screen.getByRole('heading', { level: 1, name: 'My games' }).closest('header')!
    expect(within(header).getByRole('link', { name: 'Create game' })).toHaveAttribute('href', '/host/games/new')
  })

  it("opens a game's editor from its title or Edit, preloading on hover", async () => {
    const asked: string[] = []
    server.use(
      http.get(gamesUrl, () => HttpResponse.json([graphBasics])),
      http.get(`${gamesUrl}/:id`, ({ params }) => {
        asked.push(`game ${params.id}`)
        return HttpResponse.json(graphBasics)
      }),
      http.get(`${testOrigin}/api/problems/:id`, ({ params }) => {
        asked.push(`problem ${params.id}`)
        return HttpResponse.json({ id: Number(params.id), difficulty: 'EASY', generatorVersion: 'dag-v1', requestedSeed: '1', graph: easyGraph, createdAt: '2026-11-20T12:00:00Z' })
      }),
    )
    const user = userEvent.setup()
    renderWithProviders(<MyGamesPage />)

    const basics = within(await screen.findByRole('article', { name: 'Graph basics' }))
    const titleLink = basics.getByRole('link', { name: 'Graph basics' })
    expect(titleLink).toHaveAttribute('href', '/host/games/42/edit')
    const edit = basics.getByRole('link', { name: 'Edit Graph basics' })
    expect(edit).toHaveAttribute('href', '/host/games/42/edit')

    await user.hover(titleLink)
    await waitFor(() => expect(asked.toSorted()).toEqual(['game 42', 'problem 1', 'problem 2', 'problem 3']))
  })

  it('shows a note left by the page that sent the host here', async () => {
    server.use(http.get(gamesUrl, () => HttpResponse.json([graphBasics])))

    renderWithProviders(<MyGamesPage />, { route: [{ pathname: '/host/games', state: { notice: 'Game saved' } }] })

    expect(screen.getByText('Game saved')).toHaveAttribute('role', 'status')
  })

  it('offers to try again when the games cannot be loaded', async () => {
    const user = userEvent.setup()
    let calls = 0
    server.use(http.get(gamesUrl, () => {
      calls += 1
      return calls === 1
        ? HttpResponse.json({ message: 'Unexpected server error' }, { status: 500 })
        : HttpResponse.json([graphBasics])
    }))

    renderWithProviders(<MyGamesPage />)

    expect(await screen.findByRole('alert')).toHaveTextContent("Your games couldn't be loaded.")
    await user.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByRole('article', { name: 'Graph basics' })).toBeInTheDocument()
  })

  describe('hosting a live game', () => {
    const launchedSession = {
      id: 101,
      joinCode: '042719',
      title: 'Graph basics',
      description: 'Warm-up for week 3',
      difficulty: 'EASY' as const,
      mode: 'GUIDED' as const,
      penaltiesEnabled: false,
      spectatingEnabled: true,
      state: 'LOBBY' as const,
      launchedAt: '2026-12-22T09:00:00Z',
      serverTime: '2026-12-22T09:00:00Z',
      sourceConfigurationId: 42,
      rounds: [
        { roundNumber: 1, timeLimitMinutes: 8, problemId: 1, state: 'PENDING' as const },
      ],
    }

    it('opens a confirmation modal with optional round preview before launching a session', async () => {
      let sentBody: unknown = null
      server.use(
        http.get(gamesUrl, () => HttpResponse.json([graphBasics])),
        http.get(`${testOrigin}/api/problems/:id`, ({ params }) => HttpResponse.json({
          id: Number(params.id), difficulty: 'EASY', generatorVersion: 'dag-v1', requestedSeed: '1', graph: easyGraph, createdAt: '2026-11-20T12:00:00Z',
        })),
        http.post(`${testOrigin}/api/sessions`, async ({ request }) => {
          sentBody = await request.json()
          return HttpResponse.json(launchedSession, { status: 201 })
        }),
      )
      const user = userEvent.setup()
      renderWithProviders(
        <Routes>
          <Route path="/host/games" element={<MyGamesPage />} />
          <Route path="/host/sessions/:sessionId" element={<h1>Lobby ready</h1>} />
        </Routes>,
        { route: '/host/games' },
      )

      const basics = within(await screen.findByRole('article', { name: 'Graph basics' }))
      await user.click(basics.getByRole('button', { name: 'Host live: Graph basics' }))

      const dialog = await screen.findByRole('dialog', { name: 'Host “Graph basics” live?' })
      expect(dialog).toHaveTextContent('Opens a live lobby with a 6-digit game PIN for up to 30 players.')
      expect(sentBody).toBeNull()

      await user.click(within(dialog).getByRole('button', { name: 'Preview rounds' }))
      expect(await within(dialog).findByRole('img', { name: 'Network with 5 nodes and 6 edges' })).toBeInTheDocument()

      await user.click(within(dialog).getByRole('button', { name: 'Start lobby' }))
      expect(await screen.findByRole('heading', { level: 1, name: 'Lobby ready' })).toBeInTheDocument()
      expect(sentBody).toEqual({ configurationId: 42 })
    })

    it('launches a session from inside the preview dialog', async () => {
      server.use(
        http.get(gamesUrl, () => HttpResponse.json([graphBasics])),
        http.get(`${testOrigin}/api/problems/:id`, ({ params }) => HttpResponse.json({
          id: Number(params.id), difficulty: 'EASY', generatorVersion: 'dag-v1', requestedSeed: '1', graph: easyGraph, createdAt: '2026-11-20T12:00:00Z',
        })),
        http.post(`${testOrigin}/api/sessions`, () => HttpResponse.json(launchedSession, { status: 201 })),
      )
      const user = userEvent.setup()
      renderWithProviders(
        <Routes>
          <Route path="/host/games" element={<MyGamesPage />} />
          <Route path="/host/sessions/:sessionId" element={<h1>Lobby ready</h1>} />
        </Routes>,
        { route: '/host/games' },
      )

      await user.click(await screen.findByRole('button', { name: 'Preview Graph basics' }))
      const dialog = await screen.findByRole('dialog', { name: 'Graph basics' })
      await user.click(within(dialog).getByRole('button', { name: 'Host live' }))

      expect(await screen.findByRole('heading', { level: 1, name: 'Lobby ready' })).toBeInTheDocument()
    })

    it('shows an error alert inside the dialog when launching fails', async () => {
      server.use(
        http.get(gamesUrl, () => HttpResponse.json([graphBasics])),
        http.post(`${testOrigin}/api/sessions`, () => HttpResponse.json({ message: 'Server error' }, { status: 500 })),
      )
      const user = userEvent.setup()
      renderWithProviders(<MyGamesPage />)

      await user.click(await screen.findByRole('button', { name: 'Host live: Graph basics' }))
      const dialog = await screen.findByRole('dialog', { name: 'Host “Graph basics” live?' })
      await user.click(within(dialog).getByRole('button', { name: 'Start lobby' }))
      expect(await within(dialog).findByRole('alert')).toHaveTextContent("This game couldn't be launched. Try again.")
    })

    it('says how long to wait after launching too often', async () => {
      const sentence = 'You did this very often. Please try again in 2 minutes.'
      server.use(
        http.get(gamesUrl, () => HttpResponse.json([graphBasics])),
        http.post(`${testOrigin}/api/sessions`, () => HttpResponse.json({ message: sentence }, { status: 429 })),
      )
      const user = userEvent.setup()
      renderWithProviders(<MyGamesPage />)

      await user.click(await screen.findByRole('button', { name: 'Host live: Graph basics' }))
      const dialog = await screen.findByRole('dialog', { name: 'Host “Graph basics” live?' })
      await user.click(within(dialog).getByRole('button', { name: 'Start lobby' }))
      expect(await within(dialog).findByRole('alert')).toHaveTextContent(sentence)
    })

    it('says the game no longer exists on 404 when launching', async () => {
      server.use(
        http.get(gamesUrl, () => HttpResponse.json([graphBasics])),
        http.post(`${testOrigin}/api/sessions`, () => HttpResponse.json({ message: 'Not found' }, { status: 404 })),
      )
      const user = userEvent.setup()
      renderWithProviders(<MyGamesPage />)

      await user.click(await screen.findByRole('button', { name: 'Host live: Graph basics' }))
      const dialog = await screen.findByRole('dialog', { name: 'Host “Graph basics” live?' })
      await user.click(within(dialog).getByRole('button', { name: 'Start lobby' }))
      expect(await within(dialog).findByRole('alert')).toHaveTextContent('This game no longer exists.')
    })
  })

  describe('previewing a game', () => {
    function serveProblems() {
      server.use(
        http.get(gamesUrl, () => HttpResponse.json([graphBasics])),
        http.get(`${testOrigin}/api/problems/:id`, ({ params }) => {
          const id = Number(params.id)
          return HttpResponse.json({
            id,
            difficulty: id === 2 ? 'MEDIUM' : 'EASY',
            generatorVersion: 'dag-v1',
            requestedSeed: String(id),
            graph: id === 2 ? mediumGraph : easyGraph,
            createdAt: '2026-11-20T12:00:00Z',
          })
        }),
      )
    }

    it('opens a read-only modal with settings and switchable round networks, with no flow value', async () => {
      serveProblems()
      const user = userEvent.setup()
      renderWithProviders(<MyGamesPage />)

      const previewButton = await screen.findByRole('button', { name: 'Preview Graph basics' })
      await user.click(previewButton)

      const dialog = await screen.findByRole('dialog', { name: 'Graph basics' })
      expect(dialog).toHaveTextContent('Warm-up for week 3')
      expect(dialog).toHaveTextContent('Guided Mode')
      expect(dialog).toHaveTextContent('Easy')
      expect(within(dialog).queryByText('Penalties')).not.toBeInTheDocument()
      expect(dialog).toHaveTextContent('Allowed')
      expect(await within(dialog).findByRole('img', { name: 'Network with 5 nodes and 6 edges' })).toBeInTheDocument()
      expect(within(dialog).queryByText(/flow value|maximum flow/i)).not.toBeInTheDocument()
      expect(within(dialog).getByRole('link', { name: 'Edit game' })).toHaveAttribute('href', '/host/games/42/edit')

      const round1Tab = within(dialog).getByRole('tab', { name: 'Round 1 (8 min)' })
      const round2Tab = within(dialog).getByRole('tab', { name: 'Round 2 (10 min)' })
      expect(round1Tab).toHaveAttribute('aria-selected', 'true')

      round1Tab.focus()
      await user.keyboard('{ArrowRight}')
      expect(round2Tab).toHaveFocus()
      expect(round2Tab).toHaveAttribute('aria-selected', 'true')
      expect(await within(dialog).findByRole('img', { name: 'Network with 7 nodes and 10 edges' })).toBeInTheDocument()

      await user.click(within(dialog).getByRole('tab', { name: 'Round 3 (12 min)' }))
      expect(await within(dialog).findByRole('img', { name: 'Network with 5 nodes and 6 edges' })).toBeInTheDocument()

      await user.click(within(dialog).getByRole('button', { name: 'Close' }))
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
      expect(previewButton).toHaveFocus()
    })

    it('shows penalties on or off only for Challenge Mode games', async () => {
      server.use(
        http.get(gamesUrl, () => HttpResponse.json([
          sprint,
          { ...sprint, id: 44, title: 'No-penalty sprint', penaltiesEnabled: false },
        ])),
        http.get(`${testOrigin}/api/problems/:id`, ({ params }) => HttpResponse.json({
          id: Number(params.id),
          difficulty: 'HARD',
          generatorVersion: 'dag-v1',
          requestedSeed: String(params.id),
          graph: easyGraph,
          createdAt: '2026-11-28T12:00:00Z',
        })),
      )
      const user = userEvent.setup()
      renderWithProviders(<MyGamesPage />)

      await user.click(await screen.findByRole('button', { name: 'Preview Max-flow sprint' }))
      const onDialog = await screen.findByRole('dialog', { name: 'Max-flow sprint' })
      expect(within(onDialog).getByText('Penalties')).toBeInTheDocument()
      expect(onDialog).toHaveTextContent('On (−50 pts)')
      await user.click(within(onDialog).getByRole('button', { name: 'Close' }))

      await user.click(screen.getByRole('button', { name: 'Preview No-penalty sprint' }))
      const offDialog = await screen.findByRole('dialog', { name: 'No-penalty sprint' })
      expect(within(offDialog).getByText('Penalties')).toBeInTheDocument()
      expect(offDialog).toHaveTextContent('Off')
      await user.click(within(offDialog).getByRole('button', { name: 'Close' }))
    })

    it("offers to try again when a round's network cannot be loaded", async () => {
      let failRound1 = true
      server.use(
        http.get(gamesUrl, () => HttpResponse.json([graphBasics])),
        http.get(`${testOrigin}/api/problems/:id`, ({ params }) => {
          const id = Number(params.id)
          if (id === 1 && failRound1) {
            return HttpResponse.json({ message: 'Unexpected server error' }, { status: 500 })
          }
          return HttpResponse.json({
            id, difficulty: 'EASY', generatorVersion: 'dag-v1', requestedSeed: String(id), graph: easyGraph, createdAt: '2026-11-20T12:00:00Z',
          })
        }),
      )
      const user = userEvent.setup()
      renderWithProviders(<MyGamesPage />)

      await user.click(await screen.findByRole('button', { name: 'Preview Graph basics' }))
      const dialog = await screen.findByRole('dialog', { name: 'Graph basics' })
      expect(await within(dialog).findByRole('alert')).toHaveTextContent("This round's network couldn't be loaded.")

      failRound1 = false
      await user.click(within(dialog).getByRole('button', { name: 'Try again' }))
      expect(await within(dialog).findByRole('img', { name: 'Network with 5 nodes and 6 edges' })).toBeInTheDocument()
    })
  })

  describe('pagination', () => {
    it('hides pagination controls when there are 6 or fewer games', async () => {
      server.use(http.get(gamesUrl, () => HttpResponse.json(makeGames(6))))

      renderWithProviders(<MyGamesPage />)

      expect(await screen.findAllByRole('article')).toHaveLength(6)
      expect(screen.queryByText(/Showing \d+ of/)).not.toBeInTheDocument()
      expect(screen.queryByRole('button', { name: 'Show more' })).not.toBeInTheDocument()
    })

    it('reveals 6 games at a time and moves focus to the first new row when the last batch loads', async () => {
      server.use(http.get(gamesUrl, () => HttpResponse.json(makeGames(14))))
      const user = userEvent.setup()

      renderWithProviders(<MyGamesPage />)

      expect(await screen.findAllByRole('article')).toHaveLength(6)
      expect(screen.getByText('Showing 6 of 14 games')).toBeInTheDocument()

      await user.click(screen.getByRole('button', { name: 'Show more' }))
      expect(screen.getAllByRole('article')).toHaveLength(12)
      expect(screen.getByText('Showing 12 of 14 games')).toBeInTheDocument()

      await user.click(screen.getByRole('button', { name: 'Show more' }))
      expect(screen.getAllByRole('article')).toHaveLength(14)
      expect(screen.getByText('Showing 14 of 14 games')).toBeInTheDocument()
      expect(screen.queryByRole('button', { name: 'Show more' })).not.toBeInTheDocument()
      expect(row('Game 13')).toHaveFocus()
    })
  })

  describe('deleting a game', () => {
    /** The server's list, which a successful DELETE changes, like the real API. */
    function serveGames(games: GameConfigurationResponse[], deleteStatus = 204) {
      const deleted: string[] = []
      let saved = games
      server.use(
        http.get(gamesUrl, () => HttpResponse.json(saved)),
        http.delete(`${gamesUrl}/:id`, ({ params }) => {
          deleted.push(String(params.id))
          if (deleteStatus === 500) return HttpResponse.json({ message: 'Unexpected server error' }, { status: 500 })
          saved = saved.filter(game => String(game.id) !== params.id)
          return deleteStatus === 204
            ? new HttpResponse(null, { status: 204 })
            : HttpResponse.json({ message: 'Game configuration not found' }, { status: deleteStatus })
        }),
      )
      return deleted
    }

    async function openDeleteDialog(title: string) {
      const user = userEvent.setup()
      renderWithProviders(<MyGamesPage />)
      await user.click(await screen.findByRole('button', { name: `Delete ${title}` }))
      return { user, dialog: await screen.findByRole('alertdialog') }
    }

    it('asks first, then deletes the game and removes it from the list', async () => {
      const deleted = serveGames([graphBasics, sprint])
      const { user, dialog } = await openDeleteDialog('Graph basics')

      expect(dialog).toHaveTextContent('Delete "Graph basics"?')
      expect(dialog).toHaveTextContent('Its rounds are deleted too. Games already running from it keep going.')
      await user.click(within(dialog).getByRole('button', { name: 'Delete game' }))

      await screen.findByRole('article', { name: 'Max-flow sprint' })
      await expect.poll(() => screen.queryByRole('article', { name: 'Graph basics' })).toBeNull()
      expect(deleted).toEqual(['42'])
      expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
      expect(screen.getByText('Game deleted')).toHaveAttribute('role', 'status')
    })

    it('sends nothing when the host cancels', async () => {
      const deleted = serveGames([graphBasics])
      const { user, dialog } = await openDeleteDialog('Graph basics')

      await user.click(within(dialog).getByRole('button', { name: 'Cancel' }))

      expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
      expect(row('Graph basics')).toBeInTheDocument()
      expect(deleted).toEqual([])
    })

    it('treats a game that is already gone as deleted', async () => {
      serveGames([graphBasics, sprint], 404)
      const { user, dialog } = await openDeleteDialog('Graph basics')

      await user.click(within(dialog).getByRole('button', { name: 'Delete game' }))

      await expect.poll(() => screen.queryByRole('alertdialog')).toBeNull()
      await expect.poll(() => screen.queryByRole('article', { name: 'Graph basics' })).toBeNull()
    })

    it('keeps the dialog open with a message when the delete fails', async () => {
      serveGames([graphBasics], 500)
      const { user, dialog } = await openDeleteDialog('Graph basics')

      await user.click(within(dialog).getByRole('button', { name: 'Delete game' }))

      expect(await within(dialog).findByRole('alert')).toHaveTextContent("The game couldn't be deleted. Try again.")
      expect(within(dialog).getByRole('button', { name: 'Delete game' })).toBeEnabled()
      // The open dialog hides the page behind it from assistive technology, hence hidden: true.
      expect(screen.getByRole('article', { name: 'Graph basics', hidden: true })).toBeInTheDocument()
    })
  })
})
