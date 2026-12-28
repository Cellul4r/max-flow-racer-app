import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { Route, Routes } from 'react-router'
import { afterEach, describe, expect, it } from 'vitest'
import { renderWithProviders, testOrigin, useTestApiOrigin } from '@/test/render'
import { server } from '@/test/server'
import ConfirmEmailPage from './ConfirmEmailPage'

describe('ConfirmEmailPage (WEB-12e)', () => {
  useTestApiOrigin()

  afterEach(() => {
    window.history.replaceState(null, '', '/')
  })

  it('never confirms on mount, strips the address-bar fragment, and confirms without a login on button click', async () => {
    let confirmCalls = 0
    let submittedToken: string | null = null
    server.use(
      http.get(`${testOrigin}/api/accounts/me`, () =>
        HttpResponse.json({ message: 'Please log in first.' }, { status: 401 }),
      ),
      http.post(`${testOrigin}/api/confirm-email`, async ({ request }) => {
        confirmCalls += 1
        const body = (await request.json()) as { token: string }
        submittedToken = body.token
        return new HttpResponse(null, { status: 204 })
      }),
    )
    const user = userEvent.setup()

    window.history.replaceState(null, '', '/confirm-email#confirm-secret-1')
    renderWithProviders(
      <Routes>
        <Route path="/confirm-email" element={<ConfirmEmailPage />} />
      </Routes>,
      { route: { pathname: '/confirm-email', hash: '#confirm-secret-1' } },
    )

    await waitFor(() => expect(window.location.hash).toBe(''))
    expect(confirmCalls).toBe(0)

    await user.click(screen.getByRole('button', { name: 'Confirm my email' }))
    expect(await screen.findByText(/Your email is confirmed/)).toBeInTheDocument()
    expect(confirmCalls).toBe(1)
    expect(submittedToken).toBe('confirm-secret-1')
    expect(screen.getByRole('link', { name: 'Log in' })).toHaveAttribute('href', '/login')
  })

  it('offers Send a new link for logged-in unconfirmed hosts when the link returns 410 or hash is missing', async () => {
    let resendCalls = 0
    server.use(
      http.get(`${testOrigin}/api/accounts/me`, () =>
        HttpResponse.json({
          email: 'ann@school.com',
          emailConfirmed: false,
          hasPassword: true,
          loginEndsAt: '2026-12-27T18:00:00Z',
          canExtend: true,
          serverTime: '2026-12-27T10:00:00Z',
        }),
      ),
      http.post(`${testOrigin}/api/confirm-email`, () =>
        HttpResponse.json({ message: 'Expired.' }, { status: 410 }),
      ),
      http.post(`${testOrigin}/api/accounts/me/confirmation-email`, () => {
        resendCalls += 1
        return new HttpResponse(null, { status: 204 })
      }),
    )
    const user = userEvent.setup()

    renderWithProviders(
      <Routes>
        <Route path="/confirm-email" element={<ConfirmEmailPage />} />
      </Routes>,
      { route: { pathname: '/confirm-email', hash: '#old-token' } },
    )

    await user.click(screen.getByRole('button', { name: 'Confirm my email' }))
    expect(
      await screen.findByRole('heading', { name: "This confirmation link doesn't work anymore" }),
    ).toBeInTheDocument()

    await user.click(await screen.findByRole('button', { name: 'Send a new link' }))
    expect(
      await screen.findByText('We sent a new confirmation link to ann@school.com. Check your inbox.'),
    ).toBeInTheDocument()
    expect(resendCalls).toBe(1)
  })
})
