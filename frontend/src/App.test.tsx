import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it, vi } from 'vitest'
import { server } from '@/test/server'
import { renderWithProviders, testOrigin, useTestApiOrigin } from '@/test/render'
import App from './App'

// The playground's graph canvas needs a real browser; its own journeys run in Playwright.
vi.mock('./features/playground/Playground', () => ({ Playground: () => <p>Playground</p> }))

const loggedInHost = {
  email: 'ann@school.com',
  emailConfirmed: true,
  hasPassword: true,
  loginEndsAt: '2026-12-27T18:00:00Z',
  canExtend: true,
  serverTime: '2026-12-27T10:00:00Z',
}

describe('routes', () => {
  useTestApiOrigin()

  it('introduces the game at the root and leads players, hosts and the curious on', () => {
    renderWithProviders(<App />, { route: '/' })

    const banner = screen.getByRole('banner')
    expect(within(banner).getByRole('link', { name: 'Log in' })).toHaveAttribute('href', '/login')

    const main = screen.getByRole('main')
    expect(within(main).getByRole('heading', { level: 1, name: 'How much can flow from S to T?' })).toBeInTheDocument()
    expect(main).toHaveTextContent('MaxFlow Racer is a classroom race')
    expect(within(main).getByRole('link', { name: 'Join a game' })).toHaveAttribute('href', '/join')
    expect(within(main).getByRole('link', { name: 'Host a game' })).toHaveAttribute('href', '/host/games')
    expect(within(main).getByRole('link', { name: 'Try it yourself in the playground' })).toHaveAttribute('href', '/playground')
    expect(within(main).getByRole('img', { name: 'Network with 6 nodes and 8 edges' })).toBeInTheDocument()
  })

  it('opens the practice playground at /playground', async () => {
    renderWithProviders(<App />, { route: '/playground' })
    expect(await screen.findByText('Playground')).toBeInTheDocument()
  })

  it('opens My games inside the host layout from /host', async () => {
    server.use(
      http.get(`${testOrigin}/api/accounts/me`, () => HttpResponse.json(loggedInHost)),
      http.get(`${testOrigin}/api/game-configurations`, () => HttpResponse.json([])),
    )

    renderWithProviders(<App />, { route: '/host' })

    expect(await screen.findByRole('heading', { level: 1, name: 'My games' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'My games' })).toHaveAttribute('aria-current', 'page')
    expect(screen.getByRole('button', { name: 'Log out' })).toBeInTheDocument()
  })

  it('redirects unauthenticated visitors from /host/games to /login', async () => {
    server.use(
      http.get(`${testOrigin}/api/accounts/me`, () => HttpResponse.json({ message: 'Please log in first.' }, { status: 401 })),
      http.get(`${testOrigin}/api/login/methods`, () => HttpResponse.json({ google: false })),
    )

    renderWithProviders(<App />, { route: '/host/games' })

    expect(await screen.findByRole('heading', { level: 1, name: 'Log in' })).toBeInTheDocument()
  })

  it("opens New game from My games' Create game, still inside My games", async () => {
    server.use(
      http.get(`${testOrigin}/api/accounts/me`, () => HttpResponse.json(loggedInHost)),
      http.get(`${testOrigin}/api/game-configurations`, () => HttpResponse.json([])),
      http.post(`${testOrigin}/api/problem-previews`, () => new Promise(() => {})),
    )
    const user = userEvent.setup()
    renderWithProviders(<App />, { route: '/host/games' })
    await screen.findByRole('heading', { name: 'No games yet' })

    await user.click(screen.getByRole('link', { name: 'Create game' }))

    // The editor's code loads on first use, which takes a while in a cold test run.
    expect(await screen.findByRole('heading', { level: 1, name: 'New game' }, { timeout: 5000 })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'My games' })).toHaveAttribute('aria-current', 'page')
  })

  describe('an unknown address', () => {
    it('explains what happened and names the address, with no error code', async () => {
      renderWithProviders(<App />, { route: '/hots/games' })

      const main = screen.getByRole('main')
      expect(within(main).getByRole('heading', { level: 1, name: 'Page not found' })).toBeInTheDocument()
      expect(within(main).getByText('/hots/games')).toBeInTheDocument()
      expect(main).toHaveTextContent('There’s no page at this address. Check it for a typo.')
      expect(main).not.toHaveTextContent('404')
      await waitFor(() => expect(document.title).toBe('Page not found · MaxFlow Racer'))
    })

    it('sends a player, who has no account, to the join page, and still offers hosts My games', () => {
      renderWithProviders(<App />, { route: '/lobyy' })

      const main = screen.getByRole('main')
      expect(within(main).getByRole('link', { name: 'Join a game' })).toHaveAttribute('href', '/join')
      expect(main).toHaveTextContent('Hosting a game? Go to My games')
      expect(within(main).getByRole('link', { name: 'Go to My games' })).toHaveAttribute('href', '/host/games')
      expect(screen.getByRole('link', { name: 'MaxFlow Racer' })).toHaveAttribute('href', '/')
    })

    it('sends a host who mistyped an address under /host/ straight to My games', () => {
      renderWithProviders(<App />, { route: '/host/gmaes' })

      const main = screen.getByRole('main')
      expect(within(main).getByRole('link', { name: 'Go to My games' })).toHaveAttribute('href', '/host/games')
      expect(within(main).queryByRole('link', { name: 'Join a game' })).not.toBeInTheDocument()
      expect(main).not.toHaveTextContent('Hosting a game?')
      expect(screen.getByRole('link', { name: 'MaxFlow Racer' })).toHaveAttribute('href', '/host/games')
    })

    it('reads the heading before the address, and hides the drawing\'s nodes and edges from screen readers', () => {
      const { container } = renderWithProviders(<App />, { route: '/no-such-page' })

      const main = screen.getByRole('main')
      const heading = within(main).getByRole('heading', { level: 1 })
      const address = within(main).getByText('/no-such-page')
      expect(heading.compareDocumentPosition(address) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
      // S, T, the edges and their arrowheads are drawing only; the address is the one thing read out.
      for (const svg of container.querySelectorAll('svg')) {
        expect(svg.closest('[aria-hidden="true"]')).not.toBeNull()
      }
      for (const node of ['S', 'T', '0']) {
        expect(within(main).getByText(node).closest('[aria-hidden="true"]')).not.toBeNull()
      }
    })

    it('offers to go back only when there is a page to go back to', async () => {
      const user = userEvent.setup()
      renderWithProviders(<App />, { route: ['/', '/no-such-page'] })

      await user.click(screen.getByRole('button', { name: 'Go back' }))

      expect(screen.getByRole('heading', { level: 1, name: 'How much can flow from S to T?' })).toBeInTheDocument()
    })

    it('leaves out "Go back" when the address was opened directly', () => {
      renderWithProviders(<App />, { route: '/no-such-page' })

      expect(screen.queryByRole('button', { name: 'Go back' })).not.toBeInTheDocument()
    })
  })
})
