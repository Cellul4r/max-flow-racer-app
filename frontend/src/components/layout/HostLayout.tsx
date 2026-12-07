import { NavLink, Outlet } from 'react-router'
import { cn } from '@/lib/utils'

/** The frame around every host page: wordmark, host navigation, and the page itself. */
export function HostLayout() {
  return (
    <div className="flex min-h-dvh flex-col">
      <header className="border-b bg-card">
        <div className="mx-auto flex h-16 w-full max-w-6xl items-center gap-10 px-6">
          <span className="text-xl font-bold tracking-tight">MaxFlow Racer</span>
          <nav aria-label="Host">
            <NavLink
              to="/host/games"
              className={({ isActive }) => cn(
                'rounded-md px-2 py-1 font-medium outline-none focus-visible:ring-3 focus-visible:ring-ring/50',
                isActive ? 'text-accent-foreground' : 'text-muted-foreground hover:text-foreground',
              )}
            >
              My games
            </NavLink>
          </nav>
        </div>
      </header>
      <main className="flex-1">
        <Outlet />
      </main>
    </div>
  )
}
