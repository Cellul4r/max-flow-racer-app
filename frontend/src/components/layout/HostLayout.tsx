import { Outlet } from 'react-router'
import { SiteHeader } from './SiteHeader'

const HOST_NAV_ITEMS = [{ to: '/host/games', label: 'My games' }]

/** The frame around every host page: wordmark, host navigation, and the page itself. */
export function HostLayout() {
  return (
    <div className="flex min-h-dvh flex-col">
      <SiteHeader homeTo="/host/games" navLabel="Host" navItems={HOST_NAV_ITEMS} />
      <main className="flex-1">
        <Outlet />
      </main>
    </div>
  )
}
