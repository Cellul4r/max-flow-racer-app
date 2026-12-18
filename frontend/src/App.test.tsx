import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it, vi } from 'vitest'
import { server } from '@/test/server'
import { renderWithProviders, testOrigin, useTestApiOrigin } from '@/test/render'
import App from './App'

// The playground's graph canvas needs a real browser; its own journeys run in Playwright.
vi.mock('./features/playground/Playground', () => ({ Playground: () => <p>Playground</p> }))

describe('routes', () => {
  useTestApiOrigin()

  it('keeps the playground at the start page for now', () => {
    renderWithProviders(<App />, { route: '/' })
    expect(screen.getByText('Playground')).toBeInTheDocument()
  })

  it('opens My games inside the host layout from /host', async () => {
    server.use(http.get(`${testOrigin}/api/game-configurations`, () => HttpResponse.json([])))

    renderWithProviders(<App />, { route: '/host' })

    expect(await screen.findByRole('heading', { level: 1, name: 'My games' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'My games' })).toHaveAttribute('aria-current', 'page')
  })

  describe('an unknown address', () => {
    it('explains what happened, names the address, and links to My games', async () => {
      renderWithProviders(<App />, { route: '/hots/games' })

      const main = screen.getByRole('main')
      expect(within(main).getByRole('heading', { level: 1, name: 'Page not found' })).toBeInTheDocument()
      expect(main).toHaveTextContent('We couldn’t find a page at /hots/games. Check the address for a typo.')
      expect(main).not.toHaveTextContent('404')
      expect(screen.getByRole('link', { name: 'Go to My games' })).toHaveAttribute('href', '/host/games')
      await waitFor(() => expect(document.title).toBe('Page not found · MaxFlow Racer'))
    })

    it('hides the decorative icon from screen readers', () => {
      const { container } = renderWithProviders(<App />, { route: '/no-such-page' })

      const icon = container.querySelector('svg')
      expect(icon).toHaveAttribute('aria-hidden', 'true')
    })

    it('offers to go back only when there is a page to go back to', async () => {
      const user = userEvent.setup()
      renderWithProviders(<App />, { route: ['/', '/no-such-page'] })

      await user.click(screen.getByRole('button', { name: 'Go back' }))

      expect(screen.getByText('Playground')).toBeInTheDocument()
    })

    it('leaves out "Go back" when the address was opened directly', () => {
      renderWithProviders(<App />, { route: '/no-such-page' })

      expect(screen.queryByRole('button', { name: 'Go back' })).not.toBeInTheDocument()
    })
  })
})
