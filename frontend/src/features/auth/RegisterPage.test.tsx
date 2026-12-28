import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { Route, Routes, useLocation } from 'react-router'
import { describe, expect, it } from 'vitest'
import { renderWithProviders, testOrigin, useTestApiOrigin } from '@/test/render'
import { server } from '@/test/server'
import { GoogleLoginButton } from './GoogleLoginButton'
import RegisterPage from './RegisterPage'

const unauthenticated = () => http.get(`${testOrigin}/api/accounts/me`, () =>
  HttpResponse.json({ message: 'Please log in first.' }, { status: 401 }),
)

function LoginStub() {
  const state = useLocation().state as { registeredEmail?: string; from?: string } | null
  return <p>{`login:${state?.registeredEmail ?? ''}:${state?.from ?? ''}`}</p>
}

describe('RegisterPage', () => {
  useTestApiOrigin()

  it('shows split password rules once without a duplicate error line on submit', async () => {
    server.use(
      unauthenticated(),
      http.get(`${testOrigin}/api/login/methods`, () => HttpResponse.json({ google: false })),
    )
    const user = userEvent.setup()

    renderWithProviders(
      <Routes>
        <Route path="/register" element={<RegisterPage />} />
      </Routes>,
      { route: '/register' },
    )

    const list = screen.getByRole('list', { name: 'Password requirements' })
    await user.click(screen.getByRole('button', { name: 'Create account' }))

    expect(screen.getByText('Enter a password.')).toBeInTheDocument()
    expect(list.querySelector('[data-rule="minLength"]')).toHaveAttribute('data-state', 'pending')

    await user.type(screen.getByLabelText('Email'), 'not-an-email')
    await user.type(screen.getByLabelText('Password', { exact: true }), 'abcdefgh')

    expect(screen.queryByText('Enter a password.')).not.toBeInTheDocument()
    expect(list.querySelector('[data-rule="minLength"]')).toHaveAttribute('data-state', 'passed')
    expect(list.querySelector('[data-rule="hasNumber"]')).toHaveAttribute('data-state', 'failed')
    expect(list.querySelector('[data-rule="hasSpecial"]')).toHaveAttribute('data-state', 'failed')

    await user.click(screen.getByRole('button', { name: 'Create account' }))

    expect(screen.getByText('Enter a valid email, like ann@school.com.')).toBeInTheDocument()
    expect(document.getElementById('register-password-error')).toBeNull()

    await user.type(screen.getByLabelText('Password', { exact: true }), '1')
    expect(list.querySelector('[data-rule="hasNumber"]')).toHaveAttribute('data-state', 'passed')
    expect(list.querySelector('[data-rule="hasSpecial"]')).toHaveAttribute('data-state', 'failed')
    expect(document.getElementById('register-password-error')).toBeNull()
  })

  it('creates an account and sends the normalized email to /login while preserving return destination', async () => {
    server.use(
      unauthenticated(),
      http.get(`${testOrigin}/api/login/methods`, () => HttpResponse.json({ google: true })),
      http.post(`${testOrigin}/api/accounts`, async ({ request }) => {
        expect(await request.json()).toEqual({ email: 'ann@school.com', password: 'blue-river7' })
        return HttpResponse.json({ email: 'ann@school.com' }, { status: 201 })
      }),
    )
    const user = userEvent.setup()

    renderWithProviders(
      <Routes>
        <Route path="/register" element={<RegisterPage />} />
        <Route path="/login" element={<LoginStub />} />
      </Routes>,
      { route: { pathname: '/register', state: { from: '/host/sessions/10' } } },
    )

    expect(await screen.findByRole('link', { name: 'Continue with Google' })).toHaveAttribute('href', '/api/login/google')

    await user.type(screen.getByLabelText('Email'), ' Ann@School.com ')
    await user.type(screen.getByLabelText('Password'), 'blue-river7')
    await user.click(screen.getByRole('button', { name: 'Create account' }))

    expect(await screen.findByText('login:ann@school.com:/host/sessions/10')).toBeInTheDocument()
  })

  it('shows 409 duplicate-email error with a clickable Log in link', async () => {
    server.use(
      unauthenticated(),
      http.get(`${testOrigin}/api/login/methods`, () => HttpResponse.json({ google: false })),
      http.post(`${testOrigin}/api/accounts`, () => HttpResponse.json(
        {
          message: 'This email already has an account. Log in instead.',
          errors: [{ field: 'email', message: 'This email already has an account. Log in instead.' }],
        },
        { status: 409 },
      )),
    )
    const user = userEvent.setup()

    renderWithProviders(
      <Routes>
        <Route path="/register" element={<RegisterPage />} />
      </Routes>,
      { route: '/register' },
    )

    await user.type(screen.getByLabelText('Email'), 'ann@school.com')
    await user.type(screen.getByLabelText('Password'), 'blue-river7')
    await user.click(screen.getByRole('button', { name: 'Create account' }))

    expect(await screen.findByText(/This email already has an account/)).toBeInTheDocument()
    const errorLink = document.getElementById('register-email-error')?.querySelector('a')
    expect(errorLink).toHaveAttribute('href', '/login')
  })

  it('tells visitors in embedded in-app browsers to open their normal browser instead of showing the Google button', async () => {
    server.use(http.get(`${testOrigin}/api/login/methods`, () => HttpResponse.json({ google: true })))

    renderWithProviders(
      <GoogleLoginButton
        label="Log in with Google"
        userAgent="Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 [FBAN/FBIOS]"
      />,
    )

    expect(await screen.findByText('Open this page in your normal browser.')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Log in with Google' })).not.toBeInTheDocument()
  })
})
