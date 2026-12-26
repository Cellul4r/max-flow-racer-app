import { http, HttpResponse } from 'msw'
import { Route, Routes } from 'react-router'
import { beforeEach, vi } from 'vitest'
import type { GameSessionResponse, HostLobbyPlayerResponse } from '@/api/generated/models'
import type { CreateHostLiveClientOptions, HostLiveEvent, LiveConnection } from '@/api/live'
import { easyGraph } from '@/test/networks'
import { renderWithProviders, testOrigin } from '@/test/render'
import { server } from '@/test/server'
import HostSessionPage from './HostSessionPage'

export const baseSession: GameSessionResponse = {
  id: 10,
  joinCode: '042719',
  title: 'Graph basics',
  description: 'Warm-up for week 3',
  difficulty: 'MEDIUM',
  mode: 'CHALLENGE',
  penaltiesEnabled: true,
  spectatingEnabled: false,
  state: 'LOBBY',
  launchedAt: '2026-12-22T09:00:00Z',
  serverTime: '2026-12-22T09:00:00Z',
  sourceConfigurationId: 42,
  rounds: [
    { roundNumber: 1, timeLimitMinutes: 8, problemId: 1, state: 'PENDING' },
    { roundNumber: 2, timeLimitMinutes: 10, problemId: 2, state: 'PENDING' },
  ],
}

export const samplePlayers: HostLobbyPlayerResponse[] = [
  { playerId: 1, nickname: 'Mai', avatar: 'CIRCLE', connected: true },
  { playerId: 2, nickname: 'Alex', avatar: 'STAR', connected: false },
]

/** Serves every round's network, which the page loads before the round starts. A test's own handler wins. */
export function serveNetworks() {
  beforeEach(() => server.use(
    http.get(`${testOrigin}/api/problems/:id`, ({ params }) => HttpResponse.json({ id: Number(params.id), graph: easyGraph })),
  ))
}

export function createMockLive() {
  let latestOptions: CreateHostLiveClientOptions | null = null
  const deactivate = vi.fn().mockResolvedValue(undefined)
  const connectLive = (options: CreateHostLiveClientOptions) => {
    latestOptions = options
    return { deactivate }
  }
  return {
    connectLive,
    deactivate,
    emitConnect: () => latestOptions?.onConnected(),
    emitEvent: (event: HostLiveEvent) => latestOptions?.onEvent(event),
    emitConnection: (connection: LiveConnection) => latestOptions?.onConnectionStateChange?.(connection),
  }
}

export function renderLobby(route = '/host/sessions/10', connectLive = createMockLive().connectLive) {
  return renderWithProviders(
    <Routes>
      <Route path="/host/sessions/:sessionId" element={<HostSessionPage connectLive={connectLive} />} />
      <Route path="/host/games" element={<h1>My games</h1>} />
    </Routes>,
    { route },
  )
}
