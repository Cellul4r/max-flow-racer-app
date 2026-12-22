import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { Link, Route, Routes, useLocation } from 'react-router'
import { getGetMyLobbyQueryKey } from '@/api/generated/live-sessions/live-sessions'
import { beforeEach, describe, expect, it } from 'vitest'
import type { PlayerLobbyResponse } from '@/api/generated/models'
import { renderWithProviders, testOrigin, useTestApiOrigin } from '@/test/render'
import { server } from '@/test/server'
import JoinPage from './JoinPage'

const refusal = (status: number, field: string, message: string) =>
  HttpResponse.json({ message, errors: [{ field, message }] }, { status })

const seated: PlayerLobbyResponse = {
  sessionId: 10,
  title: 'Graph basics',
  state: 'LOBBY',
  serverTime: '2026-12-22T09:00:00Z',
  me: { playerId: 1, sessionId: 10, nickname: 'Mai', avatar: 'CIRCLE' },
  players: [{ playerId: 1, nickname: 'Mai', avatar: 'CIRCLE' }],
  rounds: [{ roundNumber: 1, timeLimitMinutes: 8, state: 'PENDING' }],
}

function Lobby() {
  return <><h1>Lobby page {useLocation().pathname}</h1><Link to="/join">Go to join</Link></>
}

function renderJoin(route: Parameters<typeof renderWithProviders>[1] = { route: '/join' }) {
  return renderWithProviders(
    <Routes>
      <Route path="/join" element={<JoinPage />} />
      <Route path="/lobby" element={<Lobby />} />
    </Routes>,
    route,
  )
}

describe('JoinPage', () => {
  useTestApiOrigin()

  let checked: string[]
  let joined: unknown[]
  beforeEach(() => {
    checked = []
    joined = []
    server.use(
      http.get(`${testOrigin}/api/seats/me`, () => HttpResponse.json({ message: 'Not in a game' }, { status: 401 })),
      http.get(`${testOrigin}/api/join-codes/:pin`, ({ params }) => {
        checked.push(String(params.pin))
        return new HttpResponse(null, { status: 204 })
      }),
      http.post(`${testOrigin}/api/seats`, async ({ request }) => {
        joined.push(await request.json())
        return HttpResponse.json(seated.me, { status: 201 })
      }),
    )
  })

  const pinField = () => screen.getByRole('textbox', { name: 'Game PIN' })
  const nicknameField = () => screen.findByRole('textbox', { name: 'Your nickname' })

  it('checks the PIN, asks for a nickname, joins, and opens the lobby', async () => {
    const user = userEvent.setup()
    renderJoin()
    expect(pinField()).toHaveAttribute('inputmode', 'numeric')
    expect(pinField()).toHaveFocus()

    await user.type(pinField(), '042719')
    await user.click(screen.getByRole('button', { name: 'Continue' }))

    const nickname = await nicknameField()
    expect(nickname).toHaveFocus()
    expect(checked).toEqual(['042719'])
    expect(screen.getByText('042 719')).toBeInTheDocument()
    expect(screen.getByText('You can change your avatar in the lobby.')).toBeInTheDocument()

    await user.type(nickname, '  Mai  ')
    await user.click(screen.getByRole('button', { name: 'Join game' }))
    expect(await screen.findByRole('heading', { name: 'Lobby page /lobby' })).toBeInTheDocument()
    expect(joined).toEqual([{ joinCode: '042719', nickname: 'Mai' }])
  })

  it('keeps only digits, also from a pasted PIN with a space', async () => {
    const user = userEvent.setup()
    renderJoin()
    await user.click(pinField())
    await user.paste('042 719')
    expect(pinField()).toHaveValue('042719')
    await user.type(pinField(), 'x8')
    expect(pinField()).toHaveValue('042719')
  })

  it('asks for all 6 digits without calling the server', async () => {
    const user = userEvent.setup()
    renderJoin()
    await user.type(pinField(), '0427{Enter}')
    expect(await screen.findByText('Enter the 6-digit game PIN.')).toBeInTheDocument()
    expect(pinField()).toBeInvalid()
    expect(checked).toEqual([])
  })

  it('shows the server\'s sentence under the PIN and clears it on the next change', async () => {
    const message = 'No open game with this PIN. Check the PIN on the screen.'
    server.use(http.get(`${testOrigin}/api/join-codes/:pin`, () => refusal(404, 'joinCode', message)))
    const user = userEvent.setup()
    renderJoin()
    await user.type(pinField(), '111111{Enter}')

    expect(await screen.findByText(message)).toBeInTheDocument()
    expect(pinField()).toHaveAccessibleDescription(expect.stringContaining(message))
    expect(pinField()).toHaveValue('111111')
    expect(pinField()).toHaveFocus()
    await user.type(pinField(), '{Backspace}')
    expect(screen.queryByText(message)).not.toBeInTheDocument()
  })

  it('goes straight to the nickname from a link with the PIN, and Change goes back without checking again', async () => {
    const user = userEvent.setup()
    renderJoin({ route: '/join?pin=042719' })
    await nicknameField()
    expect(checked).toEqual(['042719'])

    await user.click(screen.getByRole('button', { name: 'Change' }))
    expect(pinField()).toHaveValue('042719')
    expect(pinField()).toHaveFocus()
    expect(checked).toEqual(['042719'])
  })

  it('leaves the PIN to the player when the link has an unusable one', () => {
    renderJoin({ route: '/join?pin=12ab' })
    expect(pinField()).toHaveValue('')
    expect(checked).toEqual([])
  })

  it.each([
    ['   ', 'Enter a nickname.'],
    ['Sixteen letters!', 'Your nickname can be at most 15 characters.'],
  ])('refuses the nickname "%s" like the server would', async (typed, message) => {
    const user = userEvent.setup()
    renderJoin({ route: '/join?pin=042719' })
    await user.type(await nicknameField(), `${typed}{Enter}`)
    expect(await screen.findByText(message)).toBeInTheDocument()
    expect(joined).toEqual([])
  })

  it('counts an emoji as one character', async () => {
    const user = userEvent.setup()
    renderJoin({ route: '/join?pin=042719' })
    await user.type(await nicknameField(), `${'🚀'.repeat(15)}{Enter}`)
    expect(await screen.findByRole('heading', { name: /Lobby page/ })).toBeInTheDocument()
  })

  it('keeps a taken nickname in its field with the reason', async () => {
    const message = 'Someone in this game already has that nickname. Try another one.'
    server.use(http.post(`${testOrigin}/api/seats`, () => refusal(409, 'nickname', message)))
    const user = userEvent.setup()
    renderJoin({ route: '/join?pin=042719' })
    await user.type(await nicknameField(), 'Mai{Enter}')
    expect(await screen.findByText(message)).toBeInTheDocument()
    expect(await nicknameField()).toHaveValue('Mai')
  })

  it('returns to the PIN when the game started meanwhile', async () => {
    const message = "This game has already started, so new players can't join."
    server.use(http.post(`${testOrigin}/api/seats`, () => refusal(409, 'joinCode', message)))
    const user = userEvent.setup()
    renderJoin({ route: '/join?pin=042719' })
    await user.type(await nicknameField(), 'Mai{Enter}')
    expect(await screen.findByText(message)).toBeInTheDocument()
    expect(pinField()).toHaveValue('042719')
    expect(pinField()).toBeInvalid()
  })

  it('says when the server cannot be reached, and lets the player try again', async () => {
    server.use(http.get(`${testOrigin}/api/join-codes/:pin`, () => HttpResponse.error(), { once: true }))
    const user = userEvent.setup()
    renderJoin()
    await user.type(pinField(), '042719{Enter}')
    expect(await screen.findByRole('alert')).toHaveTextContent("We couldn't reach the game. Try again.")
    await user.click(screen.getByRole('button', { name: 'Continue' }))
    await nicknameField()
  })

  it('offers a browser with a seat its game back, above the PIN', async () => {
    server.use(http.get(`${testOrigin}/api/seats/me`, () => HttpResponse.json(seated)))
    const user = userEvent.setup()
    renderJoin()
    expect(await screen.findByText(/You're in/)).toHaveTextContent("You're in Graph basics as Mai.")
    expect(pinField()).toBeInTheDocument()
    await user.click(screen.getByRole('link', { name: 'Return to game' }))
    expect(await screen.findByRole('heading', { name: /Lobby page/ })).toBeInTheDocument()
  })

  it('does not offer a game this browser was just removed from', async () => {
    const { queryClient } = renderJoin({ route: '/lobby' })
    queryClient.setQueryData(getGetMyLobbyQueryKey(), seated)
    await userEvent.click(screen.getByRole('link', { name: 'Go to join' }))
    await waitFor(() => expect(queryClient.isFetching()).toBe(0))
    expect(pinField()).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Return to game' })).not.toBeInTheDocument()
  })

  it('offers nothing for a finished game', async () => {
    let asked = false
    server.use(http.get(`${testOrigin}/api/seats/me`, () => {
      asked = true
      return HttpResponse.json({ ...seated, state: 'FINISHED' })
    }))
    renderJoin()
    await waitFor(() => expect(asked).toBe(true))
    expect(screen.queryByRole('link', { name: 'Return to game' })).not.toBeInTheDocument()
  })

  it('shows why the player was sent here', () => {
    renderJoin({ route: { pathname: '/join', state: { notice: "You're not in this game. Enter the game PIN to join." } } })
    expect(screen.getByRole('status')).toHaveTextContent("You're not in this game.")
  })
})
