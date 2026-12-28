import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { delay, http, HttpResponse } from 'msw'
import { beforeAll, describe, expect, it } from 'vitest'
import type { GameConfigurationRequest, GameConfigurationResponse } from '@/api/generated/models'
import { server } from '@/test/server'
import { renderWithProviders, useTestApiOrigin } from '@/test/render'
import App from '@/App'
import { gamesUrl, previewsUrl, problemNumber, round, serveLoggedInHost, servePreviews } from './editorTestHelpers'
import { loadNewGamePage } from './load'

function openNewGame() {
  serveLoggedInHost()
  return renderWithProviders(<App />, { route: '/host/games/new' })
}

describe('New game', () => {
  useTestApiOrigin()
  // Loaded once up front, as hovering "Create game" does, so no test spends its waiting time on the first load.
  beforeAll(() => loadNewGamePage())

  it('opens with the agreed defaults and a first round whose problem is generating', async () => {
    server.use(http.post(previewsUrl, () => delay('infinite')))

    openNewGame()

    expect(await screen.findByRole('heading', { level: 1, name: 'New game' })).toBeInTheDocument()
    expect(document.title).toBe('New game · MaxFlow Racer')
    expect(screen.getByRole('link', { name: 'Back to my games' })).toHaveAttribute('href', '/host/games')
    expect(screen.getByRole('textbox', { name: 'Title' })).toHaveValue('')
    expect(screen.getByRole('textbox', { name: /Description/ })).toHaveValue('')
    expect(screen.getByRole('radio', { name: /Easy/ })).toBeChecked()
    expect(screen.getByRole('radio', { name: /Guided/ })).toBeChecked()
    expect(screen.queryByRole('switch', { name: /Penalty for incorrect final answers/ })).not.toBeInTheDocument()
    expect(screen.getByRole('switch', { name: /Players who finish can watch others/ })).toBeChecked()
    expect(screen.getAllByRole('group', { name: /^Round \d$/ })).toHaveLength(1)
    expect(within(round(1)).getByRole('textbox', { name: 'Time limit for round 1' })).toHaveValue('10')
    expect(within(round(1)).getByText('Generating a problem…')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Delete game' })).not.toBeInTheDocument()
  })

  it("draws round 1's problem once it arrives", async () => {
    servePreviews()

    openNewGame()

    expect(await screen.findByRole('img', { name: 'Network with 5 nodes and 6 edges' })).toBeInTheDocument()
    expect(within(round(1)).queryByText('Generating a problem…')).not.toBeInTheDocument()
  })

  it("offers to try again when a round's problem couldn't be generated", async () => {
    // The newest handler answers first: one failure, then working previews.
    servePreviews()
    server.use(http.post(previewsUrl, () => HttpResponse.json({ message: 'An unexpected server error occurred.' }, { status: 500 }), { once: true }))
    const user = userEvent.setup()

    openNewGame()

    expect(await within(await screen.findByRole('group', { name: 'Round 1' })).findByText("This problem couldn't be generated.")).toBeInTheDocument()
    await user.click(within(round(1)).getByRole('button', { name: 'Try again' }))

    expect(await within(round(1)).findByRole('img', { name: /^Network with/ })).toBeInTheDocument()
  })

  it("regenerates only the round whose 'Regenerate' was pressed (FR-024)", async () => {
    servePreviews()
    const user = userEvent.setup()
    openNewGame()
    expect(await problemNumber(1)).toBe(1)

    await user.click(screen.getByRole('button', { name: 'Add round' }))
    expect(await problemNumber(2)).toBe(2)
    await user.click(within(round(2)).getByRole('button', { name: 'Regenerate' }))

    await waitFor(async () => expect(await problemNumber(2)).toBe(3))
    expect(await problemNumber(1)).toBe(1)
  })

  it("can't regenerate a round again until its new problem has arrived", async () => {
    servePreviews({ slow: { 2: 300 } })
    const user = userEvent.setup()
    openNewGame()
    expect(await problemNumber(1)).toBe(1)

    await user.click(within(round(1)).getByRole('button', { name: 'Regenerate' }))
    expect(within(round(1)).getByText('Generating a problem…')).toBeInTheDocument()
    expect(within(round(1)).getByRole('button', { name: 'Regenerate' })).toBeDisabled()
    await waitFor(async () => expect(await problemNumber(1)).toBe(2))
    expect(within(round(1)).getByRole('button', { name: 'Regenerate' })).toBeEnabled()
  })

  it("keeps a round's problem when a new one couldn't be generated", async () => {
    servePreviews()
    const user = userEvent.setup()
    openNewGame()
    expect(await problemNumber(1)).toBe(1)
    server.use(http.post(previewsUrl, () => HttpResponse.error(), { once: true }))

    await user.click(within(round(1)).getByRole('button', { name: 'Regenerate' }))

    expect(await within(round(1)).findByText("A new problem couldn't be generated.")).toBeInTheDocument()
    expect(await problemNumber(1)).toBe(1)
    await user.click(within(round(1)).getByRole('button', { name: 'Try again' }))
    await waitFor(async () => expect(await problemNumber(1)).toBe(2))
    expect(within(round(1)).queryByText("A new problem couldn't be generated.")).not.toBeInTheDocument()
  })

  it('adds rounds up to three, each with its own problem', async () => {
    servePreviews()
    const user = userEvent.setup()
    openNewGame()
    await problemNumber(1)

    await user.click(screen.getByRole('button', { name: 'Add round' }))
    await user.click(screen.getByRole('button', { name: 'Add round' }))

    expect(screen.getByRole('heading', { name: 'Rounds (3 of 3)' })).toBeInTheDocument()
    const shown = [await problemNumber(1), await problemNumber(2), await problemNumber(3)]
    expect(new Set(shown).size).toBe(3)
    expect(within(round(3)).getByRole('textbox', { name: 'Time limit for round 3' })).toHaveValue('10')
    expect(screen.getByRole('button', { name: 'Add round' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Add round' })).toHaveAccessibleDescription('Up to 3 rounds')
  })

  it('removes a round and renumbers the rest, keeping what they hold', async () => {
    servePreviews()
    const user = userEvent.setup()
    openNewGame()
    await problemNumber(1)
    expect(within(round(1)).queryByRole('button', { name: 'Remove round' })).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Add round' }))
    expect(await problemNumber(2)).toBe(2)
    const minutes = within(round(2)).getByRole('textbox', { name: 'Time limit for round 2' })
    await user.clear(minutes)
    await user.type(minutes, '15')
    await user.click(within(round(1)).getByRole('button', { name: 'Remove round' }))

    expect(screen.getAllByRole('group', { name: /^Round \d$/ })).toHaveLength(2)
    const confirm = within(round(1)).getByRole('group', { name: 'Confirm removing round 1' })
    expect(confirm).toHaveTextContent('Remove round 1?')
    expect(within(confirm).getByRole('button', { name: 'Cancel' })).toHaveFocus()

    await user.click(within(confirm).getByRole('button', { name: 'Cancel' }))
    expect(within(round(1)).queryByRole('group', { name: 'Confirm removing round 1' })).not.toBeInTheDocument()
    expect(screen.getAllByRole('group', { name: /^Round \d$/ })).toHaveLength(2)
    expect(within(round(1)).getByRole('button', { name: 'Remove round' })).toHaveFocus()

    await user.click(within(round(1)).getByRole('button', { name: 'Remove round' }))
    await user.keyboard('{Escape}')
    expect(within(round(1)).queryByRole('group', { name: 'Confirm removing round 1' })).not.toBeInTheDocument()
    expect(within(round(1)).getByRole('button', { name: 'Remove round' })).toHaveFocus()

    await user.click(within(round(1)).getByRole('button', { name: 'Remove round' }))
    await user.click(within(within(round(1)).getByRole('group', { name: 'Confirm removing round 1' })).getByRole('button', { name: 'Remove round' }))

    expect(screen.getAllByRole('group', { name: /^Round \d$/ })).toHaveLength(1)
    expect(within(round(1)).getByRole('textbox', { name: 'Time limit for round 1' })).toHaveValue('15')
    expect(await problemNumber(1)).toBe(2)
    expect(screen.getByRole('heading', { name: 'Rounds (1 of 3)' })).toBeInTheDocument()
    await waitFor(() => expect(round(1)).toHaveFocus())
  })

  it("gives every round a new problem of the chosen difficulty, and says so", async () => {
    const requested = servePreviews({ slow: { 4: 200 } })
    const user = userEvent.setup()
    openNewGame()
    await problemNumber(1)
    await user.click(screen.getByRole('button', { name: 'Add round' }))
    await problemNumber(2)

    await user.click(screen.getByRole('radio', { name: /Medium/ }))

    expect(screen.getByRole('status')).toHaveTextContent('Generating a new Medium problem for each round…')
    // The two requests can reach the server in either order, so either round may be the slow one.
    expect(await within(round(1)).findByRole('img', { name: 'Network with 7 nodes and 10 edges' })).toBeInTheDocument()
    expect(await within(round(2)).findByRole('img', { name: 'Network with 7 nodes and 10 edges' })).toBeInTheDocument()
    expect(requested).toEqual(['EASY', 'EASY', 'MEDIUM', 'MEDIUM'])
    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('Each round has a new Medium problem.'))
  })

  it('keeps the problem of the difficulty chosen last, even when an earlier choice answers later', async () => {
    const requested = servePreviews({ slow: { 2: 300 } })
    const user = userEvent.setup()
    openNewGame()
    await problemNumber(1)

    await user.click(screen.getByRole('radio', { name: /Medium/ }))
    await user.click(screen.getByRole('radio', { name: /Hard/ }))

    expect(await within(round(1)).findByRole('img', { name: 'Network with 9 nodes and 15 edges' })).toBeInTheDocument()
    await new Promise(resolve => setTimeout(resolve, 400))
    expect(requested).toEqual(['EASY', 'MEDIUM', 'HARD'])
    expect(within(round(1)).getByRole('img', { name: 'Network with 9 nodes and 15 edges' })).toBeInTheDocument()
    expect(await problemNumber(1)).toBe(3)
  })

  it('says what each mode is for, so a first-time host can choose (FR-012)', async () => {
    servePreviews()
    openNewGame()

    expect(await screen.findByRole('radio', { name: /Guided/ })).toHaveAccessibleDescription(
      'Checks each move right away and explains mistakes.',
    )
    expect(screen.getByRole('radio', { name: /Challenge/ })).toHaveAccessibleDescription(
      'Checks only the final answer, with optional penalties.',
    )
  })

  it('explains penalties on request in Challenge Mode (FR-013, FR-069, FR-078)', async () => {
    servePreviews()
    const user = userEvent.setup()
    openNewGame()

    await user.click(await screen.findByRole('radio', { name: /Challenge/ }))
    const about = await screen.findByRole('button', { name: 'About penalties' })
    expect(about).toHaveAttribute('aria-expanded', 'false')
    await user.click(about)

    expect(about).toHaveAttribute('aria-expanded', 'true')
    expect(await screen.findByRole('dialog', { name: 'About penalties' })).toHaveTextContent(
      'Each wrong final answer takes 50 points off the player\'s score for that round, up to 250. They can still fix their answer and submit again.',
    )
    await user.keyboard('{Escape}')
    expect(screen.queryByRole('dialog', { name: 'About penalties' })).not.toBeInTheDocument()
    expect(about).toHaveFocus()
  })

  it('explains watching others on request (FR-086, FR-089, FR-090)', async () => {
    servePreviews()
    const user = userEvent.setup()
    openNewGame()

    await user.click(await screen.findByRole('button', { name: 'About watching others' }))

    expect(await screen.findByRole('dialog', { name: 'About watching others' })).toHaveTextContent(
      'A player who finishes a round can watch another player\'s moves live until the round ends. Watchers can\'t change anything, and the player being watched sees how many are watching.',
    )
  })

  it('offers penalties only in Challenge Mode, and turns them off on the way back to Guided (FR-013)', async () => {
    servePreviews()
    const user = userEvent.setup()
    openNewGame()
    expect(await screen.findByRole('radio', { name: /Guided/ })).toBeChecked()
    expect(screen.queryByRole('switch', { name: /Penalty for incorrect final answers/ })).not.toBeInTheDocument()

    await user.click(screen.getByRole('radio', { name: /Challenge/ }))
    const penalties = await screen.findByRole('switch', { name: /Penalty for incorrect final answers/ })
    expect(penalties).toBeEnabled()
    expect(penalties).not.toBeChecked()
    expect(penalties).toHaveAccessibleDescription('−50 pts each, at most −250 per round')
    await user.click(penalties)
    expect(penalties).toBeChecked()

    await user.click(screen.getByRole('radio', { name: /Guided/ }))
    expect(screen.queryByRole('switch', { name: /Penalty for incorrect final answers/ })).not.toBeInTheDocument()

    await user.click(screen.getByRole('radio', { name: /Challenge/ }))
    expect(await screen.findByRole('switch', { name: /Penalty for incorrect final answers/ })).not.toBeChecked()
  })

  it('moves between the difficulty cards with the arrow keys', async () => {
    servePreviews()
    const user = userEvent.setup()
    openNewGame()
    await problemNumber(1)

    await user.click(screen.getByRole('radio', { name: /Easy/ }))
    // Held down, as a person presses it: the radio group moves focus a moment after the key goes down.
    await user.keyboard('{ArrowRight>}')
    await waitFor(() => expect(screen.getByRole('radio', { name: /Medium/ })).toHaveFocus())
    await user.keyboard('{/ArrowRight}')

    expect(screen.getByRole('radio', { name: /Medium/ })).toBeChecked()
    expect(await within(round(1)).findByRole('img', { name: 'Network with 7 nodes and 10 edges' })).toBeInTheDocument()
  })

  it('lists what to fix when Save finds mistakes, and takes the host to each one', async () => {
    servePreviews()
    const user = userEvent.setup()
    openNewGame()
    await problemNumber(1)
    const minutes = within(round(1)).getByRole('textbox', { name: 'Time limit for round 1' })
    await user.clear(minutes)
    await user.type(minutes, '0')

    await user.click(screen.getByRole('button', { name: 'Save game' }))

    const summary = screen.getByRole('region', { name: 'There are 2 problems with this form' })
    expect(summary).toHaveFocus()
    const title = screen.getByRole('textbox', { name: 'Title' })
    expect(title).toHaveAttribute('aria-invalid', 'true')
    expect(title).toHaveAccessibleDescription('Error: Enter a title.')
    expect(minutes).toHaveAttribute('aria-invalid', 'true')
    expect(minutes).toHaveAccessibleDescription('Error: Enter a whole number of minutes from 1 to 120.')

    await user.click(within(summary).getByRole('link', { name: 'Enter a whole number of minutes from 1 to 120.' }))
    expect(minutes).toHaveFocus()
    await user.click(within(summary).getByRole('link', { name: 'Enter a title.' }))
    expect(title).toHaveFocus()
  })

  it('shows character counts for title and description, keeps pasted text past the limit, and explains what to shorten', async () => {
    servePreviews()
    const user = userEvent.setup()
    openNewGame()
    await problemNumber(1)

    expect(screen.getByText('0 / 100')).toBeInTheDocument()
    expect(screen.getByText('0 / 500')).toBeInTheDocument()

    const title = screen.getByRole('textbox', { name: 'Title' })
    const description = screen.getByRole('textbox', { name: /Description/ })
    await user.click(title)
    await user.paste('a'.repeat(101))
    await user.click(description)
    await user.paste('d'.repeat(501))

    expect(title).toHaveValue('a'.repeat(101))
    expect(description).toHaveValue('d'.repeat(501))
    expect(screen.getByText('101 / 100')).toBeInTheDocument()
    expect(screen.getByText('501 / 500')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Save game' }))

    const summary = screen.getByRole('region', { name: 'There are 2 problems with this form' })
    expect(summary).toHaveFocus()
    expect(title).toHaveAttribute('aria-invalid', 'true')
    expect(title).toHaveAccessibleDescription('Error: Keep the title to 100 characters or fewer.')
    expect(description).toHaveAttribute('aria-invalid', 'true')
    expect(description).toHaveAccessibleDescription('Error: Keep the description to 500 characters or fewer.')

    await user.click(within(summary).getByRole('link', { name: 'Keep the description to 500 characters or fewer.' }))
    expect(description).toHaveFocus()
  })

  it('clears a mistake as soon as it is fixed', async () => {
    servePreviews()
    const user = userEvent.setup()
    openNewGame()
    await problemNumber(1)
    await user.click(screen.getByRole('button', { name: 'Save game' }))
    expect(screen.getByRole('region', { name: 'There is 1 problem with this form' })).toBeInTheDocument()

    await user.type(screen.getByRole('textbox', { name: 'Title' }), 'F')

    expect(screen.getByRole('textbox', { name: 'Title' })).toHaveAttribute('aria-invalid', 'false')
    expect(screen.queryByRole('region', { name: /with this form/ })).not.toBeInTheDocument()
  })

  it('checks a field when the host leaves it, not while they are still typing', async () => {
    servePreviews()
    const user = userEvent.setup()
    openNewGame()
    await problemNumber(1)
    const title = screen.getByRole('textbox', { name: 'Title' })

    await user.click(title)
    expect(title).toHaveAttribute('aria-invalid', 'false')
    await user.tab()

    expect(title).toHaveAttribute('aria-invalid', 'true')
    expect(screen.queryByRole('region', { name: /with this form/ })).not.toBeInTheDocument()
  })

  it('waits to save until every round has its problem', async () => {
    server.use(http.post(previewsUrl, () => delay('infinite')))
    const user = userEvent.setup()
    openNewGame()

    const save = await screen.findByRole('button', { name: 'Save game' })
    await user.type(screen.getByRole('textbox', { name: 'Title' }), 'Flow race')

    expect(save).toBeDisabled()
    expect(save).toHaveAccessibleDescription('Wait until every round has a problem.')
  })

  it('saves the game as entered, then shows it first on My games (FR-017)', async () => {
    servePreviews()
    let sent: GameConfigurationRequest | undefined
    const saved: GameConfigurationResponse = {
      id: 7, revision: 0, title: 'Flow race', difficulty: 'EASY', mode: 'GUIDED', penaltiesEnabled: false,
      spectatingEnabled: true, createdAt: '2026-12-19T10:00:00Z', updatedAt: '2026-12-19T10:00:00Z',
      rounds: [{ roundNumber: 1, timeLimitMinutes: 12, problemId: 70 }],
    }
    server.use(
      http.post(gamesUrl, async ({ request }) => {
        sent = await request.json() as GameConfigurationRequest
        return HttpResponse.json(saved, { status: 201 })
      }),
      http.get(gamesUrl, () => HttpResponse.json(sent ? [saved] : [])),
    )
    const user = userEvent.setup()
    openNewGame()
    await problemNumber(1)

    await user.type(screen.getByRole('textbox', { name: 'Title' }), 'Flow race')
    const minutes = within(round(1)).getByRole('textbox', { name: 'Time limit for round 1' })
    await user.clear(minutes)
    await user.type(minutes, '12')
    await user.click(screen.getByRole('button', { name: 'Save game' }))

    expect(await screen.findByRole('heading', { level: 1, name: 'My games' })).toBeInTheDocument()
    expect(screen.getByText('Game saved')).toHaveAttribute('role', 'status')
    expect(await screen.findByRole('article', { name: 'Flow race' })).toBeInTheDocument()
    expect(sent).toEqual({
      title: 'Flow race', difficulty: 'EASY', mode: 'GUIDED', penaltiesEnabled: false, spectatingEnabled: true,
      rounds: [{ roundNumber: 1, timeLimitMinutes: 12, problem: { type: 'PREVIEW', generatorVersion: 'dag-v1', requestedSeed: '1' } }],
    })
  })

  it("puts the server's own rule errors on their fields", async () => {
    servePreviews()
    server.use(http.post(gamesUrl, () => HttpResponse.json({
      message: 'This round needs a new problem. Regenerate it.',
      errors: [{ field: 'rounds[0].problem', message: 'This round needs a new problem. Regenerate it.' }],
    }, { status: 400 })))
    const user = userEvent.setup()
    openNewGame()
    await problemNumber(1)

    await user.type(screen.getByRole('textbox', { name: 'Title' }), 'Flow race')
    await user.click(screen.getByRole('button', { name: 'Save game' }))

    const summary = await screen.findByRole('region', { name: 'There is 1 problem with this form' })
    expect(summary).toHaveFocus()
    expect(within(round(1)).getByText('This round needs a new problem. Regenerate it.')).toBeInTheDocument()

    await user.click(within(summary).getByRole('link', { name: 'This round needs a new problem. Regenerate it.' }))
    expect(round(1)).toHaveFocus()
    await user.click(within(round(1)).getByRole('button', { name: 'Regenerate' }))
    await waitFor(() => expect(within(round(1)).queryByText('This round needs a new problem. Regenerate it.')).not.toBeInTheDocument())
  })

  it("says the game couldn't be saved when the server can't be reached, and keeps what was entered", async () => {
    servePreviews()
    server.use(http.post(gamesUrl, () => HttpResponse.error()))
    const user = userEvent.setup()
    openNewGame()
    await problemNumber(1)

    await user.type(screen.getByRole('textbox', { name: 'Title' }), 'Flow race')
    await user.click(screen.getByRole('button', { name: 'Save game' }))

    expect(await screen.findByRole('alert')).toHaveTextContent("The game couldn't be saved. Try again.")
    expect(screen.getByRole('textbox', { name: 'Title' })).toHaveValue('Flow race')
    expect(screen.getByRole('button', { name: 'Save game' })).toBeEnabled()
  })

  it('leaves at once on Cancel when nothing was entered', async () => {
    servePreviews()
    server.use(http.get(gamesUrl, () => HttpResponse.json([])))
    const user = userEvent.setup()
    openNewGame()
    await problemNumber(1)

    await user.click(screen.getByRole('button', { name: 'Cancel' }))

    expect(await screen.findByRole('heading', { level: 1, name: 'My games' })).toBeInTheDocument()
  })

  it.each(['Cancel', 'Back to my games'])('asks before %s throws away what was entered', async control => {
    servePreviews()
    server.use(http.get(gamesUrl, () => HttpResponse.json([])))
    const user = userEvent.setup()
    openNewGame()
    await problemNumber(1)
    await user.type(screen.getByRole('textbox', { name: 'Title' }), 'Flow race')

    await user.click(screen.getByRole(control === 'Cancel' ? 'button' : 'link', { name: control }))
    const ask = screen.getByRole('alertdialog', { name: 'Discard this game?' })
    await user.click(within(ask).getByRole('button', { name: 'Keep editing' }))
    expect(screen.getByRole('textbox', { name: 'Title' })).toHaveValue('Flow race')

    await user.click(screen.getByRole(control === 'Cancel' ? 'button' : 'link', { name: control }))
    await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Discard' }))
    expect(await screen.findByRole('heading', { level: 1, name: 'My games' })).toBeInTheDocument()
  })

  it('steps the time limit between 1 and 120 minutes, and flags a typed number above 120', async () => {
    servePreviews()
    const user = userEvent.setup()
    openNewGame()
    await problemNumber(1)
    const minutes = within(round(1)).getByRole('textbox', { name: 'Time limit for round 1' })
    const more = within(round(1)).getByRole('button', { name: 'Add 5 minutes to round 1' })
    const fewer = within(round(1)).getByRole('button', { name: 'Take 5 minutes off round 1' })

    await user.click(more)
    expect(minutes).toHaveValue('15')
    await user.click(fewer)
    expect(minutes).toHaveValue('10')
    await user.click(fewer)
    expect(minutes).toHaveValue('5')
    await user.click(fewer)
    expect(minutes).toHaveValue('1')
    expect(fewer).toBeDisabled()

    await user.clear(minutes)
    await user.type(minutes, '118')
    await user.click(more)
    expect(minutes).toHaveValue('120')
    expect(more).toBeDisabled()

    await user.clear(minutes)
    await user.type(minutes, '121')
    await user.tab()
    expect(minutes).toHaveAttribute('aria-invalid', 'true')
    expect(minutes).toHaveAccessibleDescription('Error: Enter a whole number of minutes from 1 to 120.')
  })

  describe('Preview', () => {
    it("shows the round's network large, with its edges listed and no flow value", async () => {
      servePreviews()
      const user = userEvent.setup()
      openNewGame()
      await problemNumber(1)

      await user.click(within(round(1)).getByRole('button', { name: 'Preview' }))

      const preview = screen.getByRole('dialog', { name: 'Round 1 network' })
      expect(within(preview).getByRole('img', { name: 'Network with 5 nodes and 6 edges' })).toBeInTheDocument()
      expect(within(within(preview).getByRole('list', { name: 'Edges' })).getAllByRole('listitem')).toHaveLength(6)
      expect(within(preview).getByText('S to 2, capacity 101')).toBeInTheDocument()
      expect(within(preview).queryByText(/flow value|maximum flow/i)).not.toBeInTheDocument()

      await user.click(within(preview).getByRole('button', { name: 'Close' }))
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
      expect(within(round(1)).getByRole('button', { name: 'Preview' })).toHaveFocus()
    })

    it('regenerates from the preview, and the round shows the new problem too', async () => {
      servePreviews()
      const user = userEvent.setup()
      openNewGame()
      await problemNumber(1)
      await user.click(within(round(1)).getByRole('button', { name: 'Preview' }))
      const preview = screen.getByRole('dialog', { name: 'Round 1 network' })

      await user.click(within(preview).getByRole('button', { name: 'Regenerate' }))

      expect(await within(preview).findByText('S to 2, capacity 102')).toBeInTheDocument()
      await user.click(within(preview).getByRole('button', { name: 'Close' }))
      expect(await problemNumber(1)).toBe(2)
    })

    it('waits for a problem before it can be previewed', async () => {
      server.use(http.post(previewsUrl, () => delay('infinite')))
      openNewGame()

      expect(within(await screen.findByRole('group', { name: 'Round 1' })).getByRole('button', { name: 'Preview' })).toBeDisabled()
    })
  })
})
