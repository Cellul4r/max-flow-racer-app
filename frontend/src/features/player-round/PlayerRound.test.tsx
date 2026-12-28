import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it, vi } from 'vitest'
import type { Graph, PlayerLobbyResponse, RoundProgressResponse } from '@/api/generated/models'
import { ruleExamples } from '@/features/gameplay/rules/ruleExamples'
import { renderWithProviders, testOrigin, useTestApiOrigin } from '@/test/render'
import { roundServer } from '@/test/roundServer'
import { server } from '@/test/server'
import PlayerRound from './PlayerRound'
import { RoundTimer } from './RoundTimer'
import { useScreenOn } from './useScreenOn'

// The network needs a real browser; e2e/round.spec.ts plays on it. Here it is a button per node and edge.
vi.mock('@/features/gameplay/board/FlowCanvas', () => ({
  FlowCanvas: ({ graph, mode, onNode, onEdge }: { graph: Graph; mode: string; onNode: (id: number) => void; onEdge: (id: string) => void }) => (
    <div role="group" aria-label="Network">
      {graph.nodes.map(({ id, label }) => <button key={id} onClick={() => onNode(id)}>node {label}</button>)}
      {mode === 'cut' ? graph.edges.map(({ id }) => <button key={id} onClick={() => onEdge(String(id))}>edge {id}</button>) : null}
    </div>
  ),
}))
vi.mock('./useScreenOn', () => ({ useScreenOn: vi.fn() }))

const { graph, moves } = ruleExamples
const [first, second, third] = [moves['S-2-T'], moves['S-3-T'], moves['S-2-3-T last']]
const url = `${testOrigin}/api/seats/me/rounds/2/attempt`

/** Round 2 of 3, which started `elapsed` ms ago and takes 8 minutes. */
const roundAfter = (elapsed: number): RoundProgressResponse => ({
  roundNumber: 2,
  timeLimitMinutes: 8,
  state: 'ACTIVE',
  startedAt: new Date(Date.now() - elapsed).toISOString(),
  deadlineAt: new Date(Date.now() - elapsed + 480_000).toISOString(),
})

function open({ mode = 'GUIDED' as 'GUIDED' | 'CHALLENGE', penalties = false, before = [] as (typeof first)[], elapsed = 222_000 } = {}) {
  const round = roundServer({ graph, mode, penalties })
  for (const move of before) round.elsewhere('moves', { move })
  server.use(
    http.get(url, () => HttpResponse.json(round.view())),
    http.post(`${url}/:action`, async ({ request, params }) => {
      const { status, body } = round.post(String(params.action), await request.json() as never)
      return HttpResponse.json(body, { status })
    }),
  )
  const progress = roundAfter(elapsed)
  const lobby: PlayerLobbyResponse = {
    sessionId: 10, title: 'Graph basics', state: 'IN_ROUND', serverTime: new Date().toISOString(),
    me: { playerId: 1, sessionId: 10, nickname: 'Mai', avatar: 'STAR' }, players: [],
    rounds: [{ ...progress, roundNumber: 1, state: 'ENDED' }, progress, { roundNumber: 3, timeLimitMinutes: 5, state: 'PENDING' }],
  }
  const page = <PlayerRound lobby={lobby} round={progress} connected notices={<p>Connection lost</p>} clockOffsetMs={0} />
  return { round, user: userEvent.setup(), show: () => renderWithProviders(page) }
}

const board = () => screen.findByRole('group', { name: 'Network' })
// Phones and computers have a "Submit solution" each, and CSS shows one of them.
const press = (name: string) => userEvent.click(screen.getAllByRole('button', { name })[0])
const history = () => screen.getByRole('list', { name: 'Move history' })
const finished = () => screen.findByRole('heading', { name: 'You finished!' })

async function submit(flow: string) {
  await press('Submit solution')
  await userEvent.keyboard(`${flow}{Enter}`)
  await press('Next')
  for (const edge of ['edge 1', 'edge 2']) await press(edge)
  await press('Submit final answer')
}

describe('PlayerRound', () => {
  useTestApiOrigin()

  it('shows the round, the time left, the mode and the saved moves around the network', async () => {
    const { show } = open({ mode: 'CHALLENGE', before: [first, second] })
    show()
    await board()

    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Round 2 of 3')
    expect(screen.getByRole('timer')).toHaveTextContent('4:18')
    expect(screen.getByText('Challenge')).toBeInTheDocument()
    expect(within(history()).getAllByRole('listitem')).toHaveLength(3)
    expect(screen.getByText('Connection lost')).toBeInTheDocument()
    // Nothing here leads out of the round.
    expect(screen.queryByRole('link')).not.toBeInTheDocument()
    expect(useScreenOn).toHaveBeenLastCalledWith(true)
  })

  it('lets the server check a move, and leads to what is wrong', async () => {
    const { user, show, round } = open()
    show()
    await board()
    for (const node of ['S', '2', 'T']) await press(`node ${node}`)
    await press('Next')
    await user.keyboard('2{Enter}')
    // S to 2 has 1 left, not 2.
    await user.keyboard('2{Enter}2{Enter}0{Enter}2{Enter}')
    expect(await screen.findByRole('alert')).toBeInTheDocument()
    expect(round.view().revision).toBe(0)

    const wrong = screen.getByRole('textbox', { name: /^New capacity S to 2,/ })
    expect(wrong).toHaveFocus()
    await user.clear(wrong)
    await user.type(wrong, '1')
    await press('Check move')
    await waitFor(() => expect(within(history()).getAllByRole('listitem')).toHaveLength(2))
    expect(round.view().revision).toBe(1)
  })

  it('takes the network away after the right answer, also when the page is opened again', async () => {
    const { show } = open({ before: [first, second, third] })
    const { unmount } = show()
    await board()
    await submit('5')
    await press('Submit')

    expect(await finished()).toHaveFocus()
    expect(await screen.findByText(/^3:4\d$/)).toBeInTheDocument()
    expect(screen.getByText('Your time')).toBeInTheDocument()
    expect(screen.getByText(/^Round ends in 4:1\d$/)).toBeInTheDocument()
    expect(screen.queryByRole('group', { name: 'Network' })).not.toBeInTheDocument()
    expect(useScreenOn).toHaveBeenLastCalledWith(false)

    unmount()
    show()
    await finished()
    expect(screen.getByText(/^3:4\d$/)).toBeInTheDocument()
    expect(screen.queryByRole('group', { name: 'Network' })).not.toBeInTheDocument()
  })

  it('closes the board at 0:00, also in the middle of a move', async () => {
    const { show } = open({ elapsed: 478_000 })
    show()
    await board()
    await press('node S')

    expect(await screen.findByRole('heading', { name: "Time's up!" }, { timeout: 3_000 })).toBeInTheDocument()
    expect(screen.queryByRole('group', { name: 'Network' })).not.toBeInTheDocument()
    expect(useScreenOn).toHaveBeenLastCalledWith(false)
  })

  it('counts wrong answers in Challenge Mode, with what they cost', async () => {
    const { show } = open({ mode: 'CHALLENGE', penalties: true, before: [first, second, third] })
    show()
    await board()
    await submit('4')
    expect(screen.getByText('Your moves are checked too. A wrong answer costs 50 points.')).toBeInTheDocument()
    await press('Submit')

    expect(await screen.findByRole('alert')).toHaveTextContent('Incorrect final submissions: 1 (−50 pts)')
  })

  it('says nothing about points or counts in Guided Mode', async () => {
    const { show } = open({ before: [first, second, third] })
    show()
    await board()
    await submit('4')
    expect(screen.getByText('Your moves are checked too.')).toBeInTheDocument()
    await press('Submit')

    expect(await screen.findByRole('alert')).not.toHaveTextContent('Incorrect final submissions')
  })

  it('restarts in Challenge Mode after a question', async () => {
    const { show, round } = open({ mode: 'CHALLENGE', before: [first] })
    show()
    await board()
    await press('Restart')
    await userEvent.click(within(await screen.findByRole('alertdialog', { name: 'Restart?' })).getByRole('button', { name: 'Restart' }))

    expect(await screen.findByText("You're now at the start.")).toBeInTheDocument()
    expect(within(history()).getAllByRole('listitem')).toHaveLength(1)
    expect(round.view().history).toEqual([])
  })

  it('has no Restart in Guided Mode', async () => {
    const { show } = open({ before: [first] })
    show()
    await board()
    expect(screen.queryByRole('button', { name: 'Restart' })).not.toBeInTheDocument()
  })

  it('shows the newest position when the player went on in another tab', async () => {
    const { show, round } = open({ before: [first] })
    show()
    await board()
    await press('node S')
    round.elsewhere('moves', { move: second })
    document.dispatchEvent(new Event('visibilitychange', { bubbles: true }))

    expect(await screen.findByText('You played on in another tab. This is your latest position.')).toBeInTheDocument()
    expect(within(history()).getAllByRole('listitem')).toHaveLength(3)
  })

  it('offers another try when the network cannot be loaded', async () => {
    const { show } = open()
    server.use(http.get(url, () => HttpResponse.json({ message: 'no' }, { status: 403 }), { once: true }))
    show()
    expect(await screen.findByRole('alert')).toHaveTextContent("Your network couldn't be loaded.")
    await press('Try again')
    expect(await board()).toBeInTheDocument()
  })
})

it.each([[61, 'calm'], [60, 'amber'], [11, 'amber'], [10, 'red'], [1, 'red']])('with %i seconds left the time is %s', (seconds, color) => {
  renderWithProviders(<RoundTimer round={roundAfter(480_000 - seconds * 1_000 + 500)} clockOffsetMs={0} />)
  const timer = screen.getByRole('timer')
  expect(timer.className.includes('--warning')).toBe(color === 'amber')
  expect(timer.className.includes('destructive')).toBe(color === 'red')
})
