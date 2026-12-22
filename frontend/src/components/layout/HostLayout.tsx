import { Link, NavLink, Outlet } from 'react-router'
import { cn } from '@/lib/utils'
import { ThemeToggle } from './ThemeToggle'

/** The frame around every host page: wordmark, host navigation, and the page itself. */
export function HostLayout() {
  return (
    <div className="flex min-h-dvh flex-col">
      <header className="sticky top-0 z-20 border-b bg-card">
        <div className="mx-auto flex h-16 w-full max-w-[880px] items-center gap-4 px-6 sm:gap-8">
          <Link
            to="/host/games"
            className="rounded-md py-1 text-lg font-semibold tracking-tight outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
          >
            MaxFlow Racer
          </Link>
          <nav aria-label="Host">
            <NavLink
              to="/host/games"
              className={({ isActive }) => cn(
                'rounded-md px-2 py-1 font-medium outline-none focus-visible:ring-3 focus-visible:ring-ring/50',
                isActive ? 'text-foreground' : 'text-muted-foreground hover:text-foreground',
              )}
            >
              My games
            </NavLink>
          </nav>
          <div className="ml-auto">
            <ThemeToggle />
          </div>
        </div>
      </header>
      <main className="flex-1">
        <Outlet />
      </main>
    </div>
  )
}
