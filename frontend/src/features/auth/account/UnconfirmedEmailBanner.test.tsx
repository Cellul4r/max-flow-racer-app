import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'
import type { LoginResponse } from '@/api/generated/models'
import { server } from '@/test/server'
import { HostSessionAuthProvider } from '../session/HostSessionAuthContext'
import { UnconfirmedEmailBanner } from './UnconfirmedEmailBanner'

function renderBanner(account: LoginResponse) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  client.setQueryData(['/api/accounts/me'], account)
  server.use(http.get('/api/accounts/me', () => HttpResponse.json(account)))

  return {
    client,
    ...render(
      <QueryClientProvider client={client}>
        <HostSessionAuthProvider account={account} dataUpdatedAt={Date.now()}>
          <UnconfirmedEmailBanner />
        </HostSessionAuthProvider>
      </QueryClientProvider>,
    ),
  }
}

describe('UnconfirmedEmailBanner & CorrectEmailDialog (WEB-12e)', () => {
  it('stays hidden when emailConfirmed is true', () => {
    renderBanner({
      email: 'ann@school.com',
      emailConfirmed: true,
      hasPassword: true,
      loginEndsAt: '2026-12-27T18:00:00Z',
      canExtend: true,
      serverTime: '2026-12-27T10:00:00Z',
    })

    expect(screen.queryByTestId('unconfirmed-email-banner')).not.toBeInTheDocument()
  })

  it('resends confirmation email and hides itself if the server says already confirmed (409)', async () => {
    const user = userEvent.setup()
    let calls = 0
    server.use(
      http.post('/api/accounts/me/confirmation-email', () => {
        calls += 1
        if (calls === 1) return new HttpResponse(null, { status: 204 })
        return HttpResponse.json({ message: 'Already confirmed.' }, { status: 409 })
      }),
    )

    renderBanner({
      email: 'mistyped@school.com',
      emailConfirmed: false,
      hasPassword: true,
      loginEndsAt: '2026-12-27T18:00:00Z',
      canExtend: true,
      serverTime: '2026-12-27T10:00:00Z',
    })

    expect(screen.getByTestId('unconfirmed-email-banner')).toHaveTextContent('mistyped@school.com')

    await user.click(screen.getByRole('button', { name: 'Send a new link' }))
    expect(
      await screen.findByText('We sent a new confirmation link to mistyped@school.com. Check your inbox.'),
    ).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Send a new link' }))
    await waitFor(() => {
      expect(screen.queryByTestId('unconfirmed-email-banner')).not.toBeInTheDocument()
    })
  })

  it('corrects a mistyped email after verifying current password and updates the cached email', async () => {
    const user = userEvent.setup()
    let attempts = 0
    server.use(
      http.put('/api/accounts/me/email', async ({ request }) => {
        attempts += 1
        const body = (await request.json()) as { email: string; currentPassword: string }
        if (body.currentPassword === 'wrong') {
          return HttpResponse.json(
            {
              message: 'Current password is incorrect.',
              errors: [{ field: 'currentPassword', message: 'Current password is incorrect.' }],
            },
            { status: 400 },
          )
        }
        return HttpResponse.json({
          email: body.email,
        })
      }),
    )

    const { client } = renderBanner({
      email: 'annn@school.com',
      emailConfirmed: false,
      hasPassword: true,
      loginEndsAt: '2026-12-27T18:00:00Z',
      canExtend: true,
      serverTime: '2026-12-27T10:00:00Z',
    })

    await user.click(screen.getByRole('button', { name: 'Correct email' }))
    const emailInput = await screen.findByLabelText('New email')
    expect(emailInput).toHaveValue('annn@school.com')

    await user.clear(emailInput)
    await user.type(emailInput, 'ann@school.com')
    await user.type(screen.getByLabelText('Current password'), 'wrong')
    await user.click(screen.getByRole('button', { name: 'Save email' }))

    expect(await screen.findByText('Current password is incorrect.')).toBeInTheDocument()

    await user.clear(screen.getByLabelText('Current password'))
    await user.type(screen.getByLabelText('Current password'), 'Right-pass-1!')
    await user.click(screen.getByRole('button', { name: 'Save email' }))

    expect(
      await screen.findByText('Email updated to ann@school.com. We sent a confirmation link there.'),
    ).toBeInTheDocument()
    expect(screen.getByTestId('unconfirmed-email-banner')).toHaveTextContent('ann@school.com')
    expect(client.getQueryData<LoginResponse>(['/api/accounts/me'])?.email).toBe('ann@school.com')
    expect(attempts).toBe(2)
  })
})
