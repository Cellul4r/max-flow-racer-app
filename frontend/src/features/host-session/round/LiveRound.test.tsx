import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type {
  GameSessionResponse,
  HostLobbyPlayerResponse,
  RoundResultRowResponse,
  ScoreboardResponse,
  StandingResponse,
} from '@/api/generated/models'
import { easyGraph } from '@/test/networks'
import { testOrigin, useTestApiOrigin } from '@/test/render'
import { server } from '@/test/server'
import { baseSession, createMockLive, renderLobby, serveNetworks } from '../hostSessionTestHelpers'

const session = '/api/sessions/10'
const player = (playerId: number, nickname: string) => ({ playerId, nickname, avatar: 'CIRCLE' as const })
const players: HostLobbyPlayerResponse[] = [
  { ...player(1, 'Mai'), connected: true },
  { ...player(2, 'Bo'), connected: true },
  { ...player(3, 'An'), connected: false },
]
const finished = (playerId: number, nickname: string, points: number, timeTakenMillis: number): RoundResultRowResponse =>
  ({ ...player(playerId, nickname), rank: 1, status: 'FINISHED', points, timeTakenMillis, wrongFinalAnswers: 0 })
const racing = (playerId: number, nickname: string): RoundResultRowResponse =>
  ({ ...player(playerId, nickname), rank: 3, status: 'RACING', points: 0, wrongFinalAnswers: 0 })
const standing = (playerId: number, nickname: string, rank: number, first: number, second: number): StandingResponse => ({
  ...player(playerId, nickname),
  rank,
  totalPoints: first + second,
  rounds: [{ roundNumber: 1, points: first }, { roundNumber: 2, points: second }],
})

/** Round 2 of 3: An won round 1, and Bo has finished round 2. */
const boFinished: ScoreboardResponse = {
  sessionId: 10,
  roundNumber: 2,
  rows: [finished(2, 'Bo', 590, 246_000), racing(1, 'Mai'), racing(3, 'An')],
  standings: [standing(2, 'Bo', 1, 810, 590), standing(3, 'An', 2, 900, 0), standing(1, 'Mai', 3, 400, 0)],
}
/** Then Mai finishes too, and passes An. */
const maiFinished: ScoreboardResponse = {
  sessionId: 10,
  roundNumber: 2,
  rows: [finished(1, 'Mai', 680, 192_000), finished(2, 'Bo', 590, 246_000), racing(3, 'An')],
  standings: [standing(2, 'Bo', 1, 810, 590), standing(1, 'Mai', 2, 400, 680), standing(3, 'An', 3, 900, 0)],
}
/** Or An gives a wrong answer instead, and goes on solving. */
const anWrong: ScoreboardResponse = {
  ...boFinished,
  rows: [boFinished.rows[0], boFinished.rows[1], { ...racing(3, 'An'), wrongFinalAnswers: 1 }],
}

function inRoundTwo(): GameSessionResponse {
  const now = Date.now()
  return {
    ...baseSession,
    state: 'IN_ROUND',
    serverTime: new Date(now).toISOString(),
    rounds: [
      { roundNumber: 1, timeLimitMinutes: 8, problemId: 1, state: 'ENDED', endReason: 'TIME_UP' },
      {
        roundNumber: 2, timeLimitMinutes: 10, problemId: 2, state: 'ACTIVE',
        startedAt: new Date(now - 280_000).toISOString(), deadlineAt: new Date(now + 320_000).toISOString(),
      },
      { roundNumber: 3, timeLimitMinutes: 10, problemId: 3, state: 'PENDING' },
    ],
  }
}

const afterRoundTwo = (): GameSessionResponse => {
  const { rounds, ...rest } = inRoundTwo()
  return { ...rest, state: 'BETWEEN_ROUNDS', rounds: [rounds[0], { ...rounds[1], state: 'ENDED', endReason: 'HOST' }, rounds[2]] }
}

/** Serves a running round. `board` answers the scoreboard request, counted in `boardReads`. */
function serveRound({ game = inRoundTwo(), board = () => HttpResponse.json(boFinished), problem = () => HttpResponse.json({ id: 2, graph: easyGraph }) }: {
  game?: GameSessionResponse
  board?: () => Response | Promise<Response>
  problem?: () => Response
} = {}) {
  const served = { game, boardReads: 0 }
  server.use(
    http.get(`${testOrigin}${session}`, () => HttpResponse.json(served.game)),
    http.get(`${testOrigin}${session}/players`, () => HttpResponse.json(players)),
    http.get(`${testOrigin}${session}/rounds/:round/scoreboard`, () => {
      served.boardReads += 1
      return board()
    }),
    http.get(`${testOrigin}/api/problems/:id`, problem),
  )
  return served
}

function openRound() {
  const live = createMockLive()
  renderLobby('/host/sessions/10', live.connectLive)
  return live
}

const scoreboardChanged = (data: ScoreboardResponse) =>
  ({ type: 'SCOREBOARD_CHANGED', gameId: 10, serverTime: new Date().toISOString(), data }) as const

/** The ranking as the class reads it: one list of cell texts per player. */
const ranking = () => within(screen.getByRole('table', { name: 'Ranking' })).getAllByRole('row').slice(1)
  .map(row => [...row.children].map(cell => cell.textContent))
const names = () => within(screen.getByRole('table', { name: 'Ranking' })).getAllByRole('rowheader').map(cell => cell.textContent)

const news = () => screen.getByRole('status', { name: 'News' })

afterEach(() => {
  localStorage.removeItem('mfr-lobby-music')
  localStorage.removeItem('mfr-lobby-volume')
  localStorage.removeItem('mfr-sfx')
  localStorage.removeItem('mfr-sfx-volume')
  vi.restoreAllMocks()
})

describe('the host page while a round runs', () => {
  useTestApiOrigin()
  serveNetworks()

  it('ranks every player by total, with a column for each round', async () => {
    serveRound()
    openRound()

    const table = await screen.findByRole('table', { name: 'Ranking' })
    expect(screen.getByRole('heading', { name: 'Round 2' })).toBeInTheDocument()
    expect(within(table).getAllByRole('columnheader').map(header => header.textContent))
      .toEqual(['Place', 'Player', 'Round 1', 'Round 2', 'Round 3', 'Total'])
    expect(ranking()).toEqual([
      ['1', 'Bo', '810', '4:06 590', 'Not played yet', '1400'],
      ['2', 'An, disconnected', '900', 'Solving', 'Not played yet', '900'],
      ['3', 'Mai', '400', 'Solving', 'Not played yet', '400'],
    ])
  })

  it('leaves out the total in a game with one round', async () => {
    const [first] = inRoundTwo().rounds.slice(1)
    serveRound({
      game: { ...inRoundTwo(), rounds: [{ ...first, roundNumber: 1 }] },
      board: () => HttpResponse.json({
        ...boFinished,
        roundNumber: 1,
        standings: boFinished.standings.map(row => ({ ...row, rounds: [{ roundNumber: 1, points: row.rounds[1].points }] })),
      }),
    })
    openRound()

    const table = await screen.findByRole('table', { name: 'Ranking' })
    expect(within(table).getAllByRole('columnheader').map(header => header.textContent)).toEqual(['Place', 'Player', 'Round 1'])
  })

  it('hides previous rounds and cumulative totals on the final round of a multi-round game', async () => {
    const now = Date.now()
    const finalGame: GameSessionResponse = {
      ...baseSession,
      state: 'IN_ROUND',
      serverTime: new Date(now).toISOString(),
      rounds: [
        { roundNumber: 1, timeLimitMinutes: 8, problemId: 1, state: 'ENDED', endReason: 'TIME_UP' },
        { roundNumber: 2, timeLimitMinutes: 10, problemId: 2, state: 'ENDED', endReason: 'TIME_UP' },
        {
          roundNumber: 3, timeLimitMinutes: 10, problemId: 3, state: 'ACTIVE',
          startedAt: new Date(now - 120_000).toISOString(), deadlineAt: new Date(now + 480_000).toISOString(),
        },
      ],
    }
    serveRound({
      game: finalGame,
      board: () => HttpResponse.json({
        sessionId: 10,
        roundNumber: 3,
        rows: [finished(1, 'Mai', 790, 120_000), racing(2, 'Bo'), racing(3, 'An')],
        // Even if standings put Bo ahead overall, the live board freezes to Round 3 only.
        standings: [standing(2, 'Bo', 1, 900, 900), standing(1, 'Mai', 2, 100, 100), standing(3, 'An', 3, 500, 0)],
      }),
    })
    openRound()

    const table = await screen.findByRole('table', { name: 'Ranking' })
    expect(screen.getByText('Final round · Totals hidden')).toBeInTheDocument()
    expect(within(table).getAllByRole('columnheader').map(header => header.textContent)).toEqual(['Place', 'Player', 'Round 3'])
    expect(ranking()).toEqual([
      ['1', 'Mai', '2:00 790'],
      ['2', 'Bo', 'Solving'],
      ['2', 'An, disconnected', 'Solving'],
    ])
  })

  it('moves players as they finish, without asking the server again', async () => {
    const served = serveRound()
    const live = openRound()
    await screen.findByRole('table', { name: 'Ranking' })
    expect(names()).toEqual(['Bo', 'An, disconnected', 'Mai'])

    act(() => live.emitEvent(scoreboardChanged(maiFinished)))

    await waitFor(() => expect(names()).toEqual(['Bo', 'Mai', 'An, disconnected']))
    expect(ranking()[1].slice(1)).toEqual(['Mai', '400', '3:12 680', 'Not played yet', '1080'])
    expect(served.boardReads).toBe(1)
  })

  it('tells the class who solved it and who changed place, for a few seconds', async () => {
    serveRound()
    const live = openRound()
    await screen.findByRole('table', { name: 'Ranking' })
    expect(news()).toBeEmptyDOMElement()

    act(() => live.emitEvent(scoreboardChanged(maiFinished)))

    await waitFor(() => expect(ranking().map(cells => cells[0])).toEqual(['1', '2, up 1 place', '3, down 1 place']))
    expect(within(news()).getAllByRole('paragraph').map(line => line.textContent)).toEqual(['Mai solved it in 3:12'])

    const later = Date.now() + 5_000
    vi.spyOn(Date, 'now').mockImplementation(() => later)
    await waitFor(() => expect(news()).toBeEmptyDOMElement())
    expect(ranking().map(cells => cells[0])).toEqual(['1', '2', '3'])
  })

  it('tells the class about a wrong answer, and keeps counting it', async () => {
    serveRound()
    const live = openRound()
    await screen.findByRole('table', { name: 'Ranking' })

    act(() => live.emitEvent(scoreboardChanged(anWrong)))

    await waitFor(() => expect(news()).toHaveTextContent('An gave a wrong answer'))
    expect(names()).toEqual(['Bo', 'An, disconnected', 'Mai'])
    expect(ranking()[1][3]).toBe('Solving 1 wrong')

    const later = Date.now() + 5_000
    vi.spyOn(Date, 'now').mockImplementation(() => later)
    await waitFor(() => expect(news()).toBeEmptyDOMElement())
    expect(ranking()[1][3]).toBe('Solving 1 wrong')
  })

  it('has no news about answers from before the page was opened', async () => {
    serveRound({ board: () => HttpResponse.json(anWrong) })
    openRound()
    await screen.findByRole('table', { name: 'Ranking' })
    expect(news()).toBeEmptyDOMElement()
  })

  it('keeps the newer board when an older answer is still on its way', async () => {
    let answerLate = () => {}
    const served = serveRound({ board: () => new Promise(resolve => { answerLate = () => resolve(HttpResponse.json(boFinished)) }) })
    const live = openRound()
    await waitFor(() => expect(served.boardReads).toBe(1))

    act(() => live.emitEvent(scoreboardChanged(maiFinished)))
    await waitFor(() => expect(names()).toEqual(['Bo', 'Mai', 'An, disconnected']))
    await act(async () => {
      answerLate()
      await new Promise(resolve => setTimeout(resolve, 50))
    })

    expect(names()).toEqual(['Bo', 'Mai', 'An, disconnected'])
  })

  it('reads the board again once the connection is back', async () => {
    let board = boFinished
    serveRound({ board: () => HttpResponse.json(board) })
    const live = openRound()
    await screen.findByRole('table', { name: 'Ranking' })

    board = maiFinished
    act(() => live.emitConnect())

    await waitFor(() => expect(names()).toEqual(['Bo', 'Mai', 'An, disconnected']))
  })

  it('counts who is solving, finished and disconnected', async () => {
    serveRound()
    const live = openRound()
    const counts = await screen.findByRole('list', { name: 'Players' })
    const texts = () => within(counts).getAllByRole('listitem').map(item => item.textContent)
    await waitFor(() => expect(texts()).toEqual(['2 solving', '1 finished', '1 disconnected']))

    act(() => {
      live.emitEvent(scoreboardChanged(maiFinished))
      live.emitEvent({ type: 'PLAYER_CONNECTION', gameId: 10, serverTime: new Date().toISOString(), data: { playerId: 3, connected: true } })
    })

    await waitFor(() => expect(texts()).toEqual(['1 solving', '2 finished']))
  })

  it('shows the network only while the host wants it', async () => {
    serveRound()
    openRound()
    await screen.findByRole('table', { name: 'Ranking' })
    expect(screen.queryByRole('img')).not.toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Show network' }))
    expect(await screen.findByRole('img', { name: 'Network with 5 nodes and 6 edges' })).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Hide network' }))
    expect(screen.queryByRole('img')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Show network' })).toHaveFocus()
  })

  it("keeps the ranking and offers another try when the network can't be loaded", async () => {
    let works = false
    serveRound({ problem: () => works ? HttpResponse.json({ id: 2, graph: easyGraph }) : HttpResponse.json({ message: 'Unexpected server error' }, { status: 500 }) })
    openRound()
    await userEvent.click(await screen.findByRole('button', { name: 'Show network' }))

    expect(await screen.findByRole('alert')).toHaveTextContent("The network couldn't be loaded.")
    expect(screen.getByRole('table', { name: 'Ranking' })).toBeInTheDocument()

    works = true
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByRole('img', { name: 'Network with 5 nodes and 6 edges' })).toBeInTheDocument()
  })

  it('runs the time along the edge from S to T', async () => {
    serveRound()
    openRound()
    // 280 of the round's 600 seconds are over.
    const flow = await screen.findByTestId('time-flow')
    expect(Number(flow.dataset.share)).toBeCloseTo(0.467, 2)
    expect(flow.style.transform).toMatch(/^scaleX\(/)
  })

  it("keeps the timer and offers another try when the ranking can't be loaded", async () => {
    let works = false
    serveRound({ board: () => works ? HttpResponse.json(boFinished) : HttpResponse.json({ message: 'Unexpected server error' }, { status: 500 }) })
    openRound()

    expect(await screen.findByRole('alert')).toHaveTextContent("The ranking couldn't be loaded.")
    expect(screen.getByTestId('round-timer')).toHaveTextContent(/^5:(20|19)$/)

    works = true
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByRole('table', { name: 'Ranking' })).toBeInTheDocument()
  })

  describe('ending the round', () => {
    /** Presses 'End round 2'; the server answers with `end`. */
    async function askToEnd(end: () => Response = () => HttpResponse.json(afterRoundTwo()), board = boFinished) {
      const served = serveRound({ board: () => HttpResponse.json(board) })
      const calls = { count: 0 }
      server.use(http.post(`${testOrigin}${session}/rounds/2/end`, () => {
        calls.count += 1
        return end()
      }))
      const live = openRound()
      const user = userEvent.setup()
      await screen.findByRole('table', { name: 'Ranking' })
      await user.click(screen.getByRole('button', { name: 'End round 2' }))
      return { served, calls, live, user, dialog: await screen.findByRole('alertdialog', { name: 'End round 2 now?' }) }
    }
    const closed = () => waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())

    it('asks first, and Cancel lets the round go on', async () => {
      const { calls, user, dialog } = await askToEnd()
      expect(dialog).toHaveTextContent('2 players are still solving. They get 0 points for this round.')

      await user.click(within(dialog).getByRole('button', { name: 'Cancel' }))

      await closed()
      expect(calls.count).toBe(0)
      expect(screen.getByRole('button', { name: 'End round 2' })).toHaveFocus()
    })

    it('counts one player as one', async () => {
      const { dialog } = await askToEnd(undefined, maiFinished)
      expect(dialog).toHaveTextContent('1 player is still solving. They get 0 points for this round.')
    })

    it('ends the round and moves the focus to the news', async () => {
      const { calls, user, dialog } = await askToEnd()

      await user.click(within(dialog).getByRole('button', { name: 'End round' }))

      const heading = await screen.findByRole('heading', { name: 'Round 2 finished' })
      await closed()
      expect(heading).toHaveFocus()
      expect(calls.count).toBe(1)
    })

    it('keeps the question open when the round could not be ended', async () => {
      const { user, dialog } = await askToEnd(() => HttpResponse.json({ message: 'Unexpected server error' }, { status: 500 }))

      await user.click(within(dialog).getByRole('button', { name: 'End round' }))

      expect(await within(dialog).findByRole('alert')).toHaveTextContent("The round couldn't be ended. Try again.")
      expect(within(dialog).getByRole('button', { name: 'End round' })).toBeEnabled()
    })

    it('closes by itself when the round ends meanwhile', async () => {
      const { served, calls, live } = await askToEnd()
      served.game = afterRoundTwo()

      act(() => live.emitEvent({
        type: 'ROUND_ENDED', gameId: 10, serverTime: new Date().toISOString(),
        data: { sessionId: 10, roundNumber: 2, timeLimitMinutes: 10, endReason: 'TIME_UP', endedAt: new Date().toISOString(), rows: [] },
      }))

      await closed()
      expect(screen.getByRole('heading', { name: 'Round 2 finished' })).toHaveFocus()
      expect(calls.count).toBe(0)
    })

    it('also asks during the countdown, before anyone is solving', async () => {
      const game = inRoundTwo()
      const soon = new Date(Date.now() + 5_000).toISOString()
      game.rounds[1] = { ...game.rounds[1], state: 'COUNTDOWN', startedAt: soon }
      serveRound({ game })
      openRound()

      await userEvent.click(await screen.findByRole('button', { name: 'End round 2' }))

      expect(await screen.findByRole('alertdialog', { name: 'End round 2 now?' }))
        .toHaveTextContent('Everyone gets 0 points for this round.')
    })
  })

  describe('live round audio', () => {
    it('plays answer_right and answer_wrong SFX only for newly arrived answers when Sound effects is on, even with Music off', async () => {
      localStorage.setItem('mfr-lobby-music', 'off')
      localStorage.setItem('mfr-sfx', 'on')
      const playedSrcs: string[] = []
      vi.spyOn(HTMLMediaElement.prototype, 'play').mockImplementation(function (this: HTMLAudioElement) {
        playedSrcs.push(this.src)
        return Promise.resolve()
      })
      vi.spyOn(HTMLMediaElement.prototype, 'pause').mockReturnValue()

      serveRound()
      const live = openRound()
      await screen.findByRole('table', { name: 'Ranking' })

      // With Music off, opening mid-round plays neither round_loop nor pre-existing answer SFX.
      await act(() => new Promise(resolve => setTimeout(resolve, 20)))
      expect(playedSrcs).toEqual([])

      act(() => live.emitEvent(scoreboardChanged(maiFinished)))
      await waitFor(() => expect(playedSrcs.some(src => src.endsWith('/sound/sfx/answer_right.mp3'))).toBe(true))

      act(() => live.emitEvent(scoreboardChanged(anWrong)))
      await waitFor(() => expect(playedSrcs.some(src => src.endsWith('/sound/sfx/answer_wrong.mp3'))).toBe(true))
    })
  })
})
