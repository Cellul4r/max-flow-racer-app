import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { Route, Routes, useLocation } from 'react-router'
import { describe, expect, it } from 'vitest'
import { getGetMyAccountQueryKey } from '@/api/generated/accounts/accounts'
import { HostLayout } from '@/components/layout/HostLayout'
import { renderWithProviders, testOrigin, useTestApiOrigin } from '@/test/render'
import { server } from '@/test/server'
import { RequireHostAuth } from './RequireHostAuth'

function LoginLanding() {
  const location = useLocation()
  const state = location.state as { from?: string; notice?: string } | null
  return <p>{`at-login:${state?.from ?? ''}:${state?.notice ?? ''}`}</p>
}

describe('RequireHostAuth and HostLayout logout', () => {
  useTestApiOrigin()

  it('redirects 401 visitors to /login with their requested path and query string', async () => {
    server.use(
      http.get(`${testOrigin}/api/accounts/me`, () =>
        HttpResponse.json({ message: 'Please log in first.' }, { status: 401 }),
      ),
    )

    renderWithProviders(
      <Routes>
        <Route path="/login" element={<LoginLanding />} />
        <Route element={<RequireHostAuth />}>
          <Route path="/host/games/new" element={<h1>New game</h1>} />
        </Route>
      </Routes>,
      { route: '/host/games/new?difficulty=MEDIUM' },
    )

    expect(await screen.findByText('at-login:/host/games/new?difficulty=MEDIUM:')).toBeInTheDocument()
  })

  it('shows retry UI instead of redirecting when /api/accounts/me fails with 500', async () => {
    let calls = 0
    server.use(
      http.get(`${testOrigin}/api/accounts/me`, () => {
        calls += 1
        if (calls === 1) return HttpResponse.json({ message: 'Server error' }, { status: 500 })
        return HttpResponse.json({
          email: 'ann@school.com',
          emailConfirmed: true,
          hasPassword: true,
          loginEndsAt: '2026-12-27T18:00:00Z',
          canExtend: true,
          serverTime: '2026-12-27T10:00:00Z',
        })
      }),
    )
    const user = userEvent.setup()

    renderWithProviders(
      <Routes>
        <Route path="/login" element={<LoginLanding />} />
        <Route element={<RequireHostAuth />}>
          <Route path="/host/games" element={<h1>My games</h1>} />
        </Route>
      </Routes>,
      { route: '/host/games' },
    )

    expect(await screen.findByRole('alert')).toHaveTextContent("We couldn't check your login.")
    await user.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByRole('heading', { name: 'My games' })).toBeInTheDocument()
  })

  it('shows host email and Log out in HostLayout, calls POST /api/logout, and clears cached queries', async () => {
    server.use(
      http.get(`${testOrigin}/api/accounts/me`, () => HttpResponse.json({
        email: 'ann@school.com',
        emailConfirmed: true,
        hasPassword: true,
        loginEndsAt: '2026-12-27T18:00:00Z',
        canExtend: true,
        serverTime: '2026-12-27T10:00:00Z',
      })),
      http.post(`${testOrigin}/api/logout`, () => new HttpResponse(null, { status: 204 })),
    )
    const user = userEvent.setup()

    const { queryClient } = renderWithProviders(
      <Routes>
        <Route path="/login" element={<LoginLanding />} />
        <Route element={<RequireHostAuth />}>
          <Route path="/host" element={<HostLayout />}>
            <Route path="games" element={<h1>My games</h1>} />
          </Route>
        </Route>
      </Routes>,
      { route: '/host/games' },
    )

    expect(await screen.findByRole('heading', { name: 'My games' })).toBeInTheDocument()
    queryClient.setQueryData(['/api/game-configurations'], [{ id: 1 }])
    expect(screen.getByText('ann@school.com')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Log out' }))

    expect(await screen.findByText("at-login::You've been logged out.")).toBeInTheDocument()
    expect(queryClient.getQueryData(['/api/game-configurations'])).toBeUndefined()
    expect(queryClient.getQueryData(getGetMyAccountQueryKey())).toBeNull()
  })
})
