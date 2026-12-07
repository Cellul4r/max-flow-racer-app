import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { delay, http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'
import type { GameConfigurationResponse } from '@/api/generated/models'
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

function card(title: string) {
  return screen.getByRole('article', { name: title })
}

describe('My games', () => {
  useTestApiOrigin()

  it("shows each of the host's saved games, most recently edited first", async () => {
    let owner: string | null = null
    server.use(http.get(gamesUrl, ({ request }) => {
      owner = request.headers.get('X-Owner-Id')
      return HttpResponse.json([sprint, graphBasics])
    }))

    renderWithProviders(<MyGamesPage />)

    const cards = await screen.findAllByRole('article')
    expect(cards.map(each => within(each).getByRole('heading').textContent))
      .toEqual(['Graph basics', 'Max-flow sprint'])
    expect(owner).toBe('1')
    expect(document.title).toBe('My games · MaxFlow Racer')

    const basics = within(card('Graph basics'))
    expect(basics.getByText('Warm-up for week 3')).toBeInTheDocument()
    expect(basics.getByText('3 rounds · 8, 10, 12 min')).toBeInTheDocument()
    expect(basics.getByText('Guided Mode')).toBeInTheDocument()
    expect(basics.getByText('Easy')).toBeInTheDocument()
    expect(basics.getByText('Edited 2 Dec 2026')).toBeInTheDocument()
    expect(basics.queryByText('Penalties on')).not.toBeInTheDocument()

    const race = within(card('Max-flow sprint'))
    expect(race.getByText('2 rounds · 12, 15 min')).toBeInTheDocument()
    expect(race.getByText('Challenge Mode')).toBeInTheDocument()
    expect(race.getByText('Hard')).toBeInTheDocument()
    expect(race.getByText('Penalties on')).toBeInTheDocument()
  })

  it('shows card-shaped placeholders and tells screen readers it is loading', async () => {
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
      await user.click(await screen.findByRole('button', { name: `More actions for ${title}` }))
      await user.click(await screen.findByRole('menuitem', { name: 'Delete' }))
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
    })

    it('sends nothing when the host cancels', async () => {
      const deleted = serveGames([graphBasics])
      const { user, dialog } = await openDeleteDialog('Graph basics')

      await user.click(within(dialog).getByRole('button', { name: 'Cancel' }))

      expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
      expect(card('Graph basics')).toBeInTheDocument()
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
