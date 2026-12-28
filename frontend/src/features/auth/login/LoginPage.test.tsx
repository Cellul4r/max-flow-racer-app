import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { Route, Routes, useLocation } from 'react-router'
import { describe, expect, it } from 'vitest'
import { renderWithProviders, testOrigin, useTestApiOrigin } from '@/test/render'
import { server } from '@/test/server'
import LoginPage from './LoginPage'

const unauthenticated = () => http.get(`${testOrigin}/api/accounts/me`, () =>
  HttpResponse.json({ message: 'Please log in first.' }, { status: 401 }),
)

const loginResponse = {
  email: 'ann@school.com',
  emailConfirmed: true,
  hasPassword: true,
  loginEndsAt: '2026-12-27T18:00:00Z',
  canExtend: true,
  serverTime: '2026-12-27T10:00:00Z',
}

function Destination({ label }: { label: string }) {
  const location = useLocation()
  return <h1>{`${label}:${location.pathname}${location.search}`}</h1>
}

describe('LoginPage', () => {
  useTestApiOrigin()

  it('logs in and returns to the intended host destination', async () => {
    server.use(
      unauthenticated(),
      http.get(`${testOrigin}/api/login/methods`, () => HttpResponse.json({ google: false })),
      http.post(`${testOrigin}/api/login`, async ({ request }) => {
        expect(await request.json()).toEqual({ email: 'ann@school.com', password: 'blue-river7' })
        return HttpResponse.json(loginResponse)
      }),
    )
    const user = userEvent.setup()

    renderWithProviders(
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/host/games/new" element={<Destination label="dest" />} />
      </Routes>,
      { route: { pathname: '/login', state: { from: '/host/games/new?step=2', registeredEmail: 'ann@school.com' } } },
    )

    expect(await screen.findByText(/Account created for/)).toBeInTheDocument()
    const emailInput = screen.getByLabelText('Email')
    expect(emailInput).toHaveValue('ann@school.com')
    await user.type(screen.getByLabelText('Password'), 'blue-river7')
    await user.click(screen.getByRole('button', { name: 'Log in' }))

    expect(await screen.findByRole('heading', { name: 'dest:/host/games/new?step=2' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Log in with Google' })).not.toBeInTheDocument()
  })

  it('shows 401 wrong-credentials message without blaming a single field and allows retrying', async () => {
    server.use(
      unauthenticated(),
      http.get(`${testOrigin}/api/login/methods`, () => HttpResponse.json({ google: false })),
      http.post(`${testOrigin}/api/login`, () =>
        HttpResponse.json({ message: 'Wrong email or password. Please try again.' }, { status: 401 }),
      ),
    )
    const user = userEvent.setup()

    renderWithProviders(
      <Routes>
        <Route path="/login" element={<LoginPage />} />
      </Routes>,
      { route: '/login' },
    )

    await user.type(screen.getByLabelText('Email'), 'ann@school.com')
    await user.type(screen.getByLabelText('Password'), 'wrong')
    await user.click(screen.getByRole('button', { name: 'Log in' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Wrong email or password. Please try again.')
    expect(screen.getByLabelText('Email')).not.toHaveAttribute('aria-invalid', 'true')
    expect(screen.getByLabelText('Password')).not.toHaveAttribute('aria-invalid', 'true')
  })

  it('shows Google login link when enabled and exact messages for every ?google= reason', async () => {
    server.use(
      unauthenticated(),
      http.get(`${testOrigin}/api/login/methods`, () => HttpResponse.json({ google: true })),
    )

    const { unmount } = renderWithProviders(
      <Routes>
        <Route path="/login" element={<LoginPage />} />
      </Routes>,
      { route: '/login?google=use-password' },
    )

    const googleLink = await screen.findByRole('link', { name: 'Log in with Google' })
    expect(googleLink).toHaveAttribute('href', '/api/login/google')
    expect(screen.getByRole('alert')).toHaveTextContent('This email already has an account. Please log in with your password.')
    unmount()

    renderWithProviders(
      <Routes>
        <Route path="/login" element={<LoginPage />} />
      </Routes>,
      { route: '/login?google=email-not-confirmed' },
    )
    expect(await screen.findByRole('alert')).toHaveTextContent("Google hasn't confirmed your email yet. Please register with a password.")
    expect(screen.getByRole('alert').querySelector('a')).toHaveAttribute('href', '/register')
  })

  it('renders no banner for ?google=cancelled and redirects an already logged-in host', async () => {
    server.use(
      http.get(`${testOrigin}/api/accounts/me`, () => HttpResponse.json(loginResponse)),
      http.get(`${testOrigin}/api/login/methods`, () => HttpResponse.json({ google: false })),
    )

    renderWithProviders(
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/host/games" element={<h1>My games</h1>} />
      </Routes>,
      { route: '/login?google=cancelled' },
    )

    await waitFor(() => expect(screen.getByRole('heading', { name: 'My games' })).toBeInTheDocument())
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('links Forgot password? to /forgot-password with the typed email', async () => {
    server.use(
      unauthenticated(),
      http.get(`${testOrigin}/api/login/methods`, () => HttpResponse.json({ google: false })),
    )
    const user = userEvent.setup()

    function ForgotTarget() {
      const location = useLocation()
      const state = (location.state as { email?: string } | null) ?? null
      return <h1>{`forgot:${state?.email ?? ''}`}</h1>
    }

    renderWithProviders(
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/forgot-password" element={<ForgotTarget />} />
      </Routes>,
      { route: '/login' },
    )

    await user.type(screen.getByLabelText('Email'), 'host@school.com')
    const link = screen.getByRole('link', { name: 'Forgot password?' })
    expect(link).toHaveAttribute('href', '/forgot-password')
    await user.click(link)

    expect(await screen.findByRole('heading', { name: 'forgot:host@school.com' })).toBeInTheDocument()
  })
})
