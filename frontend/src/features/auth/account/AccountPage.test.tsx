import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'
import type { LoginResponse } from '@/api/generated/models'
import { server } from '@/test/server'
import AccountPage from './AccountPage'

function renderAccountPage(account: LoginResponse) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  client.setQueryData(['/api/accounts/me'], account)
  server.use(http.get('/api/accounts/me', () => HttpResponse.json(account)))
  return render(
    <QueryClientProvider client={client}>
      <AccountPage />
    </QueryClientProvider>,
  )
}

describe('AccountPage (WEB-12d)', () => {
  it('validates rules cleanly without duplicate error lines and changes password', async () => {
    const user = userEvent.setup()
    let sentBody: unknown = null

    server.use(
      http.post('/api/accounts/me/password', async ({ request }) => {
        sentBody = await request.json()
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

    renderAccountPage({
      email: 'ann@school.com',
      emailConfirmed: true,
      hasPassword: true,
      loginEndsAt: '2026-12-27T18:00:00Z',
      canExtend: true,
      serverTime: '2026-12-27T10:00:00Z',
    })

    expect(screen.getByRole('heading', { name: 'Account' })).toBeInTheDocument()
    expect(screen.getByText("You'll stay logged in here. Other devices will be logged out.")).toBeInTheDocument()

    await user.type(screen.getByLabelText('Current password'), 'Old-password-1!')
    await user.type(screen.getByLabelText('New password'), 'short')
    await user.click(screen.getByRole('button', { name: 'Update password' }))

    expect(screen.getByText(/At least 8 characters/)).toBeInTheDocument()
    expect(screen.queryByText(/Password is missing:/)).not.toBeInTheDocument()

    await user.clear(screen.getByLabelText('New password'))
    await user.type(screen.getByLabelText('New password'), 'New-strong-pass-2!')
    await user.click(screen.getByRole('button', { name: 'Update password' }))

    expect(await screen.findByText('Password updated. Other devices have been logged out.')).toBeInTheDocument()
    expect(sentBody).toEqual({
      currentPassword: 'Old-password-1!',
      newPassword: 'New-strong-pass-2!',
    })
    expect(screen.getByLabelText('Current password')).toHaveValue('')
    expect(screen.getByLabelText('New password')).toHaveValue('')
  })

  it('shows server wrong-current-password field error', async () => {
    const user = userEvent.setup()
    server.use(
      http.post('/api/accounts/me/password', () =>
        HttpResponse.json(
          {
            message: 'Current password is incorrect.',
            errors: [{ field: 'currentPassword', message: 'Current password is incorrect.' }],
          },
          { status: 400 },
        ),
      ),
    )

    renderAccountPage({
      email: 'ann@school.com',
      emailConfirmed: true,
      hasPassword: true,
      loginEndsAt: '2026-12-27T18:00:00Z',
      canExtend: true,
      serverTime: '2026-12-27T10:00:00Z',
    })

    await user.type(screen.getByLabelText('Current password'), 'Wrong-pass-1!')
    await user.type(screen.getByLabelText('New password'), 'Valid-strong-2!')
    await user.click(screen.getByRole('button', { name: 'Update password' }))

    expect(await screen.findByText('Current password is incorrect.')).toBeInTheDocument()
  })

  it('lets a Google-only host request a Choose a password email link', async () => {
    const user = userEvent.setup()
    let requestedEmail: string | null = null

    server.use(
      http.post('/api/forgot-password', async ({ request }) => {
        const body = (await request.json()) as { email: string }
        requestedEmail = body.email
        return new HttpResponse(null, { status: 204 })
      }),
    )

    renderAccountPage({
      email: 'google-host@school.com',
      emailConfirmed: true,
      hasPassword: false,
      loginEndsAt: '2026-12-27T18:00:00Z',
      canExtend: true,
      serverTime: '2026-12-27T10:00:00Z',
    })

    expect(screen.queryByLabelText('Current password')).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Choose a password' }))

    expect(
      await screen.findByText('We sent a link to google-host@school.com to choose a password. Check your inbox.'),
    ).toBeInTheDocument()
    expect(requestedEmail).toBe('google-host@school.com')
  })
})
