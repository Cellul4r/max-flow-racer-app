import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { renderWithProviders } from '@/test/render'
import { BrandMark } from './BrandLogo'
import { SiteHeader } from './SiteHeader'

const sampleNav = [
  { to: '/host/games', label: 'My games' },
  { to: '/host/live', label: 'Live games' },
]

describe('BrandMark', () => {
  it('shows the logo as decoration, because the name is written beside it', () => {
    renderWithProviders(<BrandMark />)

    const mark = screen.getByTestId('brand-mark')
    expect(mark).toHaveAttribute('src', '/brand/mark.webp')
    expect(mark).toHaveAttribute('alt', '')
  })
})

describe('SiteHeader', () => {
  it('highlights the active nav item and keeps inactive items plain', () => {
    renderWithProviders(
      <SiteHeader
        homeTo="/host/games"
        navLabel="Host"
        navItems={sampleNav}
        trailing={<span>Local playground</span>}
      />,
      { route: '/host/games' },
    )

    const header = screen.getByRole('banner')
    const homeLink = within(header).getByRole('link', { name: 'MaxFlow Racer' })
    expect(homeLink).toHaveAttribute('href', '/host/games')
    expect(homeLink).toContainElement(within(header).getByTestId('brand-mark'))

    const nav = within(header).getByRole('navigation', { name: 'Host' })
    const active = within(nav).getByRole('link', { name: 'My games' })
    const inactive = within(nav).getByRole('link', { name: 'Live games' })
    expect(active).toHaveAttribute('aria-current', 'page')
    expect(active).toHaveClass('bg-accent', 'text-accent-foreground')
    expect(inactive).not.toHaveAttribute('aria-current')
    expect(inactive).not.toHaveClass('bg-accent')

    expect(within(header).getByText('Local playground')).toBeInTheDocument()
    expect(within(header).getByRole('button', { name: 'Switch to dark mode' })).toBeInTheDocument()
  })

  it('collapses navigation behind a menu button that opens, highlights the active route, and closes on Escape or selection', async () => {
    const user = userEvent.setup()
    renderWithProviders(
      <SiteHeader
        homeTo="/host/games"
        navLabel="Host"
        navItems={sampleNav}
      />,
      { route: '/host/games' },
    )

    const openButton = screen.getByRole('button', { name: 'Open navigation menu' })
    expect(openButton).toHaveAttribute('aria-expanded', 'false')
    expect(screen.queryByTestId('mobile-nav-menu')).not.toBeInTheDocument()

    await user.click(openButton)
    const closeButton = screen.getByRole('button', { name: 'Close navigation menu' })
    expect(closeButton).toHaveAttribute('aria-expanded', 'true')

    const drawer = screen.getByTestId('mobile-nav-menu')
    const activeInDrawer = within(drawer).getByRole('link', { name: 'My games' })
    expect(activeInDrawer).toHaveAttribute('aria-current', 'page')
    expect(activeInDrawer).toHaveClass('bg-accent', 'text-accent-foreground')

    await user.keyboard('{Escape}')
    expect(screen.queryByTestId('mobile-nav-menu')).not.toBeInTheDocument()
    const restoredButton = screen.getByRole('button', { name: 'Open navigation menu' })
    expect(restoredButton).toHaveAttribute('aria-expanded', 'false')
    expect(restoredButton).toHaveFocus()

    await user.click(restoredButton)
    await user.click(within(screen.getByTestId('mobile-nav-menu')).getByRole('link', { name: 'Live games' }))
    expect(screen.queryByTestId('mobile-nav-menu')).not.toBeInTheDocument()
  })

  it('uses a wider collapse breakpoint when the navbar is dense (more than 3 links)', () => {
    renderWithProviders(
      <SiteHeader
        homeTo="/host/games"
        navLabel="Host"
        navItems={[
          { to: '/host/games', label: 'My games' },
          { to: '/host/live', label: 'Live' },
          { to: '/host/results', label: 'Results' },
          { to: '/host/settings', label: 'Settings' },
        ]}
      />,
      { route: '/host/games' },
    )

    expect(screen.getByRole('navigation', { name: 'Host' })).toHaveClass('md:flex')
    expect(screen.getByRole('button', { name: 'Open navigation menu' })).toHaveClass('md:hidden')
  })

  it('offers Join game beside the theme button', () => {
    renderWithProviders(<SiteHeader homeTo="/" />, { route: '/' })
    expect(screen.getByRole('link', { name: 'Join game' })).toHaveAttribute('href', '/join')
    expect(screen.queryByRole('button', { name: 'Open navigation menu' })).not.toBeInTheDocument()
  })

  it('puts Join game beside the other links, also in the menu where they collapse', async () => {
    renderWithProviders(<SiteHeader homeTo="/host/games" navLabel="Host" navItems={sampleNav} />, { route: '/host/games' })
    const nav = screen.getByRole('navigation', { name: 'Host' })
    expect(within(nav).getAllByRole('link').at(-1)).toHaveTextContent('Join game')
    expect(screen.getAllByRole('link', { name: 'Join game' })).toHaveLength(1)
    await userEvent.click(screen.getByRole('button', { name: 'Open navigation menu' }))
    const menu = screen.getByTestId('mobile-nav-menu')
    expect(within(menu).getByRole('link', { name: 'Join game' })).toHaveAttribute('href', '/join')
  })

  it('leaves Join game out on the join page itself', () => {
    renderWithProviders(<SiteHeader homeTo="/" />, { route: '/join?pin=042719' })
    expect(screen.queryByRole('link', { name: 'Join game' })).not.toBeInTheDocument()
  })
})
