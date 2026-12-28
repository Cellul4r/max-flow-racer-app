import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { Route, Routes } from 'react-router'
import { describe, expect, it } from 'vitest'
import { renderWithProviders, testOrigin, useTestApiOrigin } from '@/test/render'
import { server } from '@/test/server'
import ForgotPasswordPage from './ForgotPasswordPage'

describe('ForgotPasswordPage (WEB-12e)', () => {
  useTestApiOrigin()

  it('pre-fills email from router state, validates shape, and shows neutral confirmation', async () => {
    let sentEmail: string | null = null
    server.use(
      http.post(`${testOrigin}/api/forgot-password`, async ({ request }) => {
        const body = (await request.json()) as { email: string }
        sentEmail = body.email
        return new HttpResponse(null, { status: 204 })
      }),
    )
    const user = userEvent.setup()

    renderWithProviders(
      <Routes>
        <Route path="/forgot-password" element={<ForgotPasswordPage />} />
      </Routes>,
      { route: { pathname: '/forgot-password', state: { email: 'ann@school.com' } } },
    )

    const input = screen.getByLabelText('Email')
    expect(input).toHaveValue('ann@school.com')

    await user.clear(input)
    await user.type(input, 'not-an-email')
    await user.click(screen.getByRole('button', { name: 'Send reset link' }))
    expect(await screen.findByText(/Enter a valid email/)).toBeInTheDocument()
    expect(sentEmail).toBeNull()

    await user.clear(input)
    await user.type(input, 'ANN@SCHOOL.COM')
    await user.click(screen.getByRole('button', { name: 'Send reset link' }))

    expect(await screen.findByRole('status')).toHaveTextContent(
      'If an account exists for ann@school.com, we sent a link to choose a new password. Check your inbox.',
    )
    expect(sentEmail).toBe('ann@school.com')

    await user.click(screen.getByRole('button', { name: 'Try another email' }))
    expect(screen.getByLabelText('Email')).toBeInTheDocument()
  })

  it('maps server rate-limit errors cleanly', async () => {
    server.use(
      http.post(`${testOrigin}/api/forgot-password`, () =>
        HttpResponse.json({ message: 'Too many requests. Wait a bit.' }, { status: 429 }),
      ),
    )
    const user = userEvent.setup()

    renderWithProviders(
      <Routes>
        <Route path="/forgot-password" element={<ForgotPasswordPage />} />
      </Routes>,
      { route: '/forgot-password' },
    )

    await user.type(screen.getByLabelText('Email'), 'ann@school.com')
    await user.click(screen.getByRole('button', { name: 'Send reset link' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Too many requests. Wait a bit.')
  })
})
