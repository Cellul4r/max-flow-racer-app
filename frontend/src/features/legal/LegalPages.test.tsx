import { screen } from '@testing-library/react'
import { Route, Routes } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderWithProviders } from '@/test/render'
import PrivacyPage from './PrivacyPage'
import TermsPage from './TermsPage'

afterEach(() => {
  vi.unstubAllEnvs()
})

describe('Legal pages (/privacy & /terms)', () => {
  it('renders Privacy Policy facts, Google scopes note, cookies, and operator fallback when VITE_CONTACT_EMAIL is unset', () => {
    vi.stubEnv('VITE_CONTACT_EMAIL', '')
    renderWithProviders(
      <Routes>
        <Route path="/privacy" element={<PrivacyPage />} />
      </Routes>,
      { route: '/privacy' },
    )

    expect(screen.getByRole('heading', { name: 'Privacy Policy' })).toBeInTheDocument()
    expect(screen.getByText(/__Host-mfr_login/)).toBeInTheDocument()
    expect(screen.getByText(/mfr_seat/)).toBeInTheDocument()
    expect(screen.getByText(/mfr-theme/)).toBeInTheDocument()
    expect(screen.getByText(/Do not request access to Google Drive/i)).toBeInTheDocument()
    expect(screen.getByText(/contact the site operator/i)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Terms of use' })).toHaveAttribute('href', '/terms')
  })

  it('shows configurable mailto contact email on both /privacy and /terms when VITE_CONTACT_EMAIL is set', () => {
    vi.stubEnv('VITE_CONTACT_EMAIL', 'support@school.edu')

    const { unmount } = renderWithProviders(
      <Routes>
        <Route path="/privacy" element={<PrivacyPage />} />
      </Routes>,
      { route: '/privacy' },
    )

    const privacyContact = screen.getByRole('link', { name: 'support@school.edu' })
    expect(privacyContact).toHaveAttribute('href', 'mailto:support@school.edu')
    unmount()

    renderWithProviders(
      <Routes>
        <Route path="/terms" element={<TermsPage />} />
      </Routes>,
      { route: '/terms' },
    )

    expect(screen.getByRole('heading', { name: 'Terms of Use' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'support@school.edu' })).toHaveAttribute('href', 'mailto:support@school.edu')
    expect(screen.getByRole('link', { name: 'Privacy policy' })).toHaveAttribute('href', '/privacy')
  })
})
