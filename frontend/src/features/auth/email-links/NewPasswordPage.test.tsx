import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { Route, Routes, useLocation } from 'react-router'
import { afterEach, describe, expect, it } from 'vitest'
import { renderWithProviders, testOrigin, useTestApiOrigin } from '@/test/render'
import { server } from '@/test/server'
import NewPasswordPage from './NewPasswordPage'

describe('NewPasswordPage (WEB-12e)', () => {
  useTestApiOrigin()

  afterEach(() => {
    window.history.replaceState(null, '', '/')
    localStorage.clear()
    sessionStorage.clear()
  })

  it('removes the token from the address bar without web storage, saves new password, and navigates to /login', async () => {
    let submitted: { token: string; newPassword: string } | null = null
    server.use(
      http.post(`${testOrigin}/api/new-password`, async ({ request }) => {
        submitted = (await request.json()) as { token: string; newPassword: string }
        return new HttpResponse(null, { status: 204 })
      }),
    )
    const user = userEvent.setup()

    window.history.replaceState(null, '', '/new-password#secret-reset-123')

    function LoginLanding() {
      const location = useLocation()
      const state = (location.state as { notice?: string } | null) ?? null
      return <p>{state?.notice ?? ''}</p>
    }

    renderWithProviders(
      <Routes>
        <Route path="/new-password" element={<NewPasswordPage />} />
        <Route path="/login" element={<LoginLanding />} />
      </Routes>,
      { route: { pathname: '/new-password', hash: '#secret-reset-123' } },
    )

    await waitFor(() => expect(window.location.hash).toBe(''))
    expect(localStorage.length).toBe(0)
    expect(sessionStorage.length).toBe(0)

    expect(screen.getByText('All devices will be logged out once you save.')).toBeInTheDocument()

    await user.type(screen.getByLabelText('New password'), 'weak')
    await user.click(screen.getByRole('button', { name: 'Save new password' }))
    expect(screen.getByText(/At least 8 characters/)).toBeInTheDocument()
    expect(screen.queryByText(/Password is missing:/)).not.toBeInTheDocument()

    await user.clear(screen.getByLabelText('New password'))
    await user.type(screen.getByLabelText('New password'), 'Fresh-pass-9!')
    await user.click(screen.getByRole('button', { name: 'Save new password' }))

    expect(
      await screen.findByText('Password updated. All devices were logged out. Log in with your new password.'),
    ).toBeInTheDocument()
    expect(submitted).toEqual({ token: 'secret-reset-123', newPassword: 'Fresh-pass-9!' })
  })

  it('keeps the link usable on 400 validation errors and offers Request a new link on 410 or missing token', async () => {
    let attempts = 0
    server.use(
      http.post(`${testOrigin}/api/new-password`, () => {
        attempts += 1
        if (attempts === 1) {
          return HttpResponse.json(
            {
              message: 'Pick a stronger password.',
              errors: [{ field: 'newPassword', message: 'Pick a stronger password.' }],
            },
            { status: 400 },
          )
        }
        return HttpResponse.json({ message: 'This link expired.' }, { status: 410 })
      }),
    )
    const user = userEvent.setup()

    const { unmount } = renderWithProviders(
      <Routes>
        <Route path="/new-password" element={<NewPasswordPage />} />
        <Route path="/forgot-password" element={<h1>Forgot route</h1>} />
      </Routes>,
      { route: { pathname: '/new-password', hash: '#token-one' } },
    )

    await user.type(screen.getByLabelText('New password'), 'Valid-pass-1!')
    await user.click(screen.getByRole('button', { name: 'Save new password' }))
    expect(await screen.findByText('Pick a stronger password.')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Save new password' }))
    expect(await screen.findByRole('heading', { name: "This link doesn't work anymore" })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Request a new link' })).toHaveAttribute('href', '/forgot-password')
    unmount()

    renderWithProviders(
      <Routes>
        <Route path="/new-password" element={<NewPasswordPage />} />
      </Routes>,
      { route: '/new-password' },
    )
    expect(screen.getByRole('heading', { name: "This link doesn't work anymore" })).toBeInTheDocument()
  })
})
