import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { LoginResponse } from '@/api/generated/models'
import { server } from '@/test/server'
import { HostSessionAuthProvider } from './HostSessionAuthContext'
import { LoginExpiryNotice } from './LoginExpiryNotice'

function renderNotice(account: LoginResponse) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  client.setQueryData(['/api/accounts/me'], account)
  server.use(http.get('/api/accounts/me', () => HttpResponse.json(account)))

  return render(
    <QueryClientProvider client={client}>
      <HostSessionAuthProvider account={account} dataUpdatedAt={Date.now()}>
        <LoginExpiryNotice />
      </HostSessionAuthProvider>
    </QueryClientProvider>,
  )
}

afterEach(() => {
  vi.useRealTimers()
})

describe('LoginExpiryNotice (WEB-12c)', () => {
  it('stays hidden when more than 10 minutes remain', () => {
    const now = Date.now()
    renderNotice({
      email: 'ann@school.com',
      emailConfirmed: true,
      hasPassword: true,
      serverTime: new Date(now).toISOString(),
      loginEndsAt: new Date(now + 20 * 60_000).toISOString(),
      canExtend: true,
    })

    expect(screen.queryByTestId('login-expiry-notice')).not.toBeInTheDocument()
  })

  it('shows a Stay logged in action within 10 minutes and extends the login on click', async () => {
    const user = userEvent.setup()
    const now = Date.now()
    server.use(
      http.post('/api/login/extend', () =>
        HttpResponse.json({
          email: 'ann@school.com',
          emailConfirmed: true,
          hasPassword: true,
          serverTime: new Date(now).toISOString(),
          loginEndsAt: new Date(now + 120 * 60_000).toISOString(),
          canExtend: false,
        }),
      ),
    )

    renderNotice({
      email: 'ann@school.com',
      emailConfirmed: true,
      hasPassword: true,
      serverTime: new Date(now).toISOString(),
      loginEndsAt: new Date(now + 8 * 60_000).toISOString(),
      canExtend: true,
    })

    const notice = await screen.findByTestId('login-expiry-notice')
    expect(notice).toHaveTextContent(/Your login ends in/i)

    await user.click(screen.getByRole('button', { name: 'Stay logged in' }))
    await waitFor(() => {
      expect(screen.queryByTestId('login-expiry-notice')).not.toBeInTheDocument()
    })
  })

  it('offers Log in again when the session cannot be extended further', async () => {
    const user = userEvent.setup()
    const now = Date.now()
    renderNotice({
      email: 'ann@school.com',
      emailConfirmed: true,
      hasPassword: true,
      serverTime: new Date(now).toISOString(),
      loginEndsAt: new Date(now + 4 * 60_000).toISOString(),
      canExtend: false,
    })

    expect(screen.queryByRole('button', { name: 'Stay logged in' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Log in again' }))
    expect(await screen.findByRole('heading', { name: 'Log in again to continue' })).toBeInTheDocument()
  })

  it('accounts for server clock skew when deciding whether to warn', () => {
    const localNow = Date.now()
    const serverAheadNow = localNow + 60 * 60_000
    // Only 5 minutes remain according to the server even though local clock is 1 hour behind.
    renderNotice({
      email: 'ann@school.com',
      emailConfirmed: true,
      hasPassword: false,
      serverTime: new Date(serverAheadNow).toISOString(),
      loginEndsAt: new Date(serverAheadNow + 5 * 60_000).toISOString(),
      canExtend: false,
    })

    expect(screen.getByTestId('login-expiry-notice')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Log in with Google' })).toBeInTheDocument()
    vi.restoreAllMocks()
  })

  it('ticks down every second using the received server-clock offset', () => {
    vi.useFakeTimers({ now: Date.parse('2026-12-27T10:00:00Z') })
    const now = Date.now()
    renderNotice({
      email: 'ann@school.com',
      emailConfirmed: true,
      hasPassword: true,
      serverTime: new Date(now).toISOString(),
      loginEndsAt: new Date(now + 8 * 60_000).toISOString(),
      canExtend: true,
    })

    const notice = screen.getByTestId('login-expiry-notice')
    expect(notice).toHaveTextContent('Your login ends in 8:00.')

    act(() => {
      vi.advanceTimersByTime(2_000)
    })
    expect(notice).toHaveTextContent('Your login ends in 7:58.')
  })
})
