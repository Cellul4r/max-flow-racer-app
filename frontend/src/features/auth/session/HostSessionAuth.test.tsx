import { useState } from 'react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { MemoryRouter, Route, Routes } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { apiFetch } from '@/api/http'
import type { LoginResponse } from '@/api/generated/models'
import { server } from '@/test/server'
import HostSessionPage from '../../host-session/HostSessionPage'
import type { LiveClientFactory } from '../../host-session/useHostSessionLive'
import { RequireHostAuth } from './RequireHostAuth'
import { ACTIVITY_PING_INTERVAL_MS } from './useActivityPing'

function accountFixture(overrides: Partial<LoginResponse> = {}): LoginResponse {
  return {
    email: 'ann@school.com',
    emailConfirmed: true,
    hasPassword: true,
    loginEndsAt: '2026-12-27T18:00:00Z',
    canExtend: true,
    serverTime: '2026-12-27T10:00:00Z',
    ...overrides,
  }
}

function renderHostApp(initialPath = '/host/editor') {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[initialPath]}>
        <Routes>
          <Route element={<RequireHostAuth />}>
            <Route path="/host/editor" element={<EditorHarness />} />
          </Route>
          <Route path="/login" element={<h1>Log in page</h1>} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

function EditorHarness() {
  const [title, setTitle] = useState('')
  const [savedId, setSavedId] = useState<number | null>(null)
  const [saveFailed, setSaveFailed] = useState(false)

  async function save() {
    setSaveFailed(false)
    try {
      const result = await apiFetch<{ id: number }>('/api/game-configurations', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ title }),
      })
      setSavedId(result.id)
    } catch {
      setSaveFailed(true)
    }
  }

  return (
    <div>
      <h1>Editor harness</h1>
      <label htmlFor="draft-title">Draft title</label>
      <input
        id="draft-title"
        value={title}
        onChange={event => setTitle(event.target.value)}
      />
      <button type="button" onClick={() => void save()}>Save draft</button>
      <button
        type="button"
        onClick={() => {
          void Promise.all([
            apiFetch('/api/game-configurations', { method: 'POST' }),
            apiFetch('/api/sessions', { method: 'POST' }),
          ])
        }}
      >
        Save both
      </button>
      {savedId !== null ? <p>Saved game {savedId}</p> : null}
      {saveFailed ? <p>Save aborted</p> : null}
    </div>
  )
}

afterEach(() => {
  vi.useRealTimers()
})

describe('HostSessionAuthProvider & ReauthDialog (WEB-12b, WEB-12c)', () => {
  it('keeps unsaved edits when a save hits 401, re-authenticates inline, and retries once', async () => {
    const user = userEvent.setup()
    let saveAttempts = 0
    server.use(
      http.get('/api/accounts/me', () => HttpResponse.json(accountFixture())),
      http.post('/api/game-configurations', async () => {
        saveAttempts += 1
        if (saveAttempts === 1) {
          return HttpResponse.json({ message: 'Please log in first.' }, { status: 401 })
        }
        return HttpResponse.json({ id: 77 }, { status: 201 })
      }),
      http.post('/api/login', async ({ request }) => {
        const body = (await request.json()) as { email: string; password: string }
        if (body.password !== 'Correct-pass-1!') {
          return HttpResponse.json({ message: 'Wrong email or password.' }, { status: 401 })
        }
        return HttpResponse.json(accountFixture())
      }),
    )

    renderHostApp()
    const input = await screen.findByLabelText('Draft title')
    await user.type(input, 'Period 3 Flow Quiz')
    await user.click(screen.getByRole('button', { name: 'Save draft' }))

    expect(await screen.findByRole('heading', { name: 'Log in again to continue' })).toBeInTheDocument()
    await user.type(screen.getByLabelText('Password'), 'wrong')
    await user.click(screen.getByRole('button', { name: 'Log in and continue' }))
    expect(await screen.findByText('Wrong email or password.')).toBeInTheDocument()

    await user.clear(screen.getByLabelText('Password'))
    await user.type(screen.getByLabelText('Password'), 'Correct-pass-1!')
    await user.click(screen.getByRole('button', { name: 'Log in and continue' }))

    expect(await screen.findByText('Saved game 77')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Log in again to continue' })).not.toBeInTheDocument()
    expect(screen.getByLabelText('Draft title')).toHaveValue('Period 3 Flow Quiz')
    expect(saveAttempts).toBe(2)
  })

  it('deduplicates concurrent 401 calls into one dialog and retries both after login', async () => {
    const user = userEvent.setup()
    let configCalls = 0
    let sessionCalls = 0
    server.use(
      http.get('/api/accounts/me', () => HttpResponse.json(accountFixture())),
      http.post('/api/game-configurations', () => {
        configCalls += 1
        return configCalls === 1
          ? HttpResponse.json({ message: 'Please log in first.' }, { status: 401 })
          : HttpResponse.json({ id: 1 })
      }),
      http.post('/api/sessions', () => {
        sessionCalls += 1
        return sessionCalls === 1
          ? HttpResponse.json({ message: 'Please log in first.' }, { status: 401 })
          : HttpResponse.json({ id: 2 })
      }),
      http.post('/api/login', () => HttpResponse.json(accountFixture())),
    )

    renderHostApp()
    await user.click(await screen.findByRole('button', { name: 'Save both' }))

    const dialogs = await screen.findAllByRole('dialog')
    expect(dialogs).toHaveLength(1)

    await user.type(screen.getByLabelText('Password'), 'Correct-pass-1!')
    await user.click(screen.getByRole('button', { name: 'Log in and continue' }))

    await waitFor(() => {
      expect(configCalls).toBe(2)
      expect(sessionCalls).toBe(2)
    })
  })

  it('supports Google-only re-auth in a new tab and rejects a different email', async () => {
    const user = userEvent.setup()
    let meCalls = 0
    let saveCalls = 0
    server.use(
      http.get('/api/accounts/me', () => {
        meCalls += 1
        if (meCalls === 1) return HttpResponse.json(accountFixture({ hasPassword: false }))
        if (meCalls === 2) return HttpResponse.json(accountFixture({ email: 'other@school.com', hasPassword: false }))
        return HttpResponse.json(accountFixture({ hasPassword: false }))
      }),
      http.post('/api/game-configurations', () => {
        saveCalls += 1
        if (saveCalls === 1) return HttpResponse.json({ message: 'Please log in first.' }, { status: 401 })
        return HttpResponse.json({ id: 55 })
      }),
    )

    renderHostApp()
    await user.click(await screen.findByRole('button', { name: 'Save draft' }))

    const googleLink = await screen.findByRole('link', { name: /Log in with Google/i })
    expect(googleLink).toHaveAttribute('href', '/api/login/google')
    expect(googleLink).toHaveAttribute('target', '_blank')

    await user.click(screen.getByRole('button', { name: "I'm logged in" }))
    expect(
      await screen.findByText(/You logged in as other@school\.com, not ann@school\.com/i),
    ).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: "I'm logged in" }))
    expect(await screen.findByText('Saved game 55')).toBeInTheDocument()
  })

  it('opens ReauthDialog when STOMP closes with Please log in first and reconnects after login', async () => {
    const user = userEvent.setup()
    const connectCalls: Parameters<LiveClientFactory>[0][] = []
    const connectLive: LiveClientFactory = options => {
      connectCalls.push(options)
      return { deactivate: vi.fn().mockResolvedValue(undefined) }
    }

    server.use(
      http.get('/api/accounts/me', () => HttpResponse.json(accountFixture())),
      http.get('/api/sessions/10', () =>
        HttpResponse.json({
          sessionId: 10,
          joinCode: '039465',
          title: 'Live Flow',
          status: 'LOBBY',
          currentRoundNumber: null,
          totalRounds: 2,
          rounds: [],
          scoringMode: 'STANDARD',
          difficulty: 'EASY',
          roundDurationSeconds: 180,
          serverTime: '2026-12-27T10:00:00Z',
          openUntil: '2026-12-27T18:00:00Z',
          hostAwaySince: null,
          closesAt: null,
          endReason: null,
        }),
      ),
      http.get('/api/sessions/10/players', () => HttpResponse.json([])),
      http.post('/api/login', () => HttpResponse.json(accountFixture())),
    )

    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={['/host/sessions/10']}>
          <Routes>
            <Route element={<RequireHostAuth />}>
              <Route path="/host/sessions/:sessionId" element={<HostSessionPage connectLive={connectLive} />} />
            </Route>
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>,
    )

    await waitFor(() => expect(connectCalls).toHaveLength(1))
    connectCalls[0].onAuthLost?.()

    expect(await screen.findByRole('heading', { name: 'Log in again to continue' })).toBeInTheDocument()
    await user.type(screen.getByLabelText('Password'), 'Correct-pass-1!')
    await user.click(screen.getByRole('button', { name: 'Log in and continue' }))

    await waitFor(() => expect(connectCalls).toHaveLength(2))
  })

  it('pings GET /api/accounts/me at most once every 5 minutes on activity and never while idle', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    let meCalls = 0
    server.use(
      http.get('/api/accounts/me', () => {
        meCalls += 1
        return HttpResponse.json(accountFixture())
      }),
    )

    renderHostApp()
    await waitFor(() => expect(meCalls).toBe(1))

    vi.advanceTimersByTime(ACTIVITY_PING_INTERVAL_MS + 30_000)
    expect(meCalls).toBe(1)

    fireEvent.pointerDown(window)
    await waitFor(() => expect(meCalls).toBe(2))

    vi.advanceTimersByTime(10_000)
    fireEvent.keyDown(window, { key: 'a' })
    expect(meCalls).toBe(2)
  })

  it('lets the host cancel without losing edits or leave to /login when they do not want to re-login', async () => {
    const user = userEvent.setup()
    server.use(
      http.get('/api/accounts/me', () => HttpResponse.json(accountFixture())),
      http.post('/api/game-configurations', () =>
        HttpResponse.json({ message: 'Please log in first.' }, { status: 401 }),
      ),
    )

    renderHostApp()
    const input = await screen.findByLabelText('Draft title')
    await user.type(input, 'Keep visible text')
    await user.click(screen.getByRole('button', { name: 'Save draft' }))

    expect(await screen.findByRole('heading', { name: 'Log in again to continue' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Cancel' }))

    expect(await screen.findByText('Save aborted')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Log in again to continue' })).not.toBeInTheDocument()
    expect(screen.getByLabelText('Draft title')).toHaveValue('Keep visible text')

    await user.click(screen.getByRole('button', { name: 'Save draft' }))
    expect(await screen.findByRole('heading', { name: 'Log in again to continue' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Go to log in' }))

    expect(await screen.findByRole('heading', { name: 'Log in page' })).toBeInTheDocument()
  })
})
