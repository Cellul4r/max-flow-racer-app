import { ArrowLeft } from 'lucide-react'
import { Link, useLocation, useNavigate } from 'react-router'
import { Button } from '@/components/ui/button'
import { cn } from '@/lib/utils'
import { ThemeToggle } from './ThemeToggle'

/**
 * Where a lost visitor is sent. Players have no account (they join with a game PIN and a seat
 * cookie the page cannot read), so the address decides: only hosts reach addresses under /host/,
 * and everyone else, players and hosts with a typo alike, starts again from the start page.
 * WEB-5 puts the join screen at / and renames the start-page button to 'Join a game'.
 */
function wayOn(pathname: string) {
  return pathname.startsWith('/host/')
    ? { home: '/host/games', label: 'Go to My games', offerHosting: false }
    : { home: '/', label: 'Go to the start page', offerHosting: true }
}

/** Shown for any address no route matches. Says what happened and offers a way on. */
export function NotFoundPage() {
  const location = useLocation()
  const navigate = useNavigate()
  // The first page of a visit has the key "default": there is nothing in this app to go back to.
  const canGoBack = location.key !== 'default'
  const { home, label, offerHosting } = wayOn(location.pathname)

  return (
    <div className="flex min-h-dvh flex-col">
      {/* React 19 moves this into <head>; each page has its own title (WCAG 2.4.2). */}
      <title>Page not found · MaxFlow Racer</title>

      <header className="border-b bg-card">
        <div className="mx-auto flex h-16 w-full max-w-6xl items-center justify-between gap-4 px-6">
          <Link
            to={home}
            className="rounded-md text-xl font-bold tracking-tight outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
          >
            MaxFlow Racer
          </Link>
          <ThemeToggle />
        </div>
      </header>

      {/* Centered, sitting a little above the middle so it reads as the page's subject. */}
      <main className="flex flex-1 flex-col items-center justify-center px-6 pt-12 pb-[10vh] text-center">
        <div className="flex w-full max-w-2xl flex-col items-center">
          <h1 className="text-[2rem] leading-10 font-semibold tracking-[-0.015em] text-balance">Page not found</h1>

          <NoPathDrawing address={location.pathname} />

          <p className="max-w-prose text-base text-pretty text-muted-foreground">
            There’s no page at this address. Check it for a typo.
          </p>

          <div className="mt-8 flex flex-wrap justify-center gap-3">
            <Button asChild className="h-11 px-5 text-base">
              <Link to={home}>{label}</Link>
            </Button>
            {canGoBack && (
              <Button variant="outline" className="h-11 px-5 text-base" onClick={() => navigate(-1)}>
                <ArrowLeft aria-hidden />
                Go back
              </Button>
            )}
          </div>

          {offerHosting && (
            <p className="mt-6 text-sm text-muted-foreground">
              Hosting a game?{' '}
              <Link
                to="/host/games"
                className="rounded-sm font-medium text-primary underline underline-offset-4 outline-none hover:text-primary-hover focus-visible:ring-3 focus-visible:ring-ring/50"
              >
                Go to My games
              </Link>
            </p>
          )}
        </div>
      </main>
    </div>
  )
}

/**
 * The address drawn as a node of a flow network, in the playground's own graph style: the source S
 * reaches it, but its only edge onward has capacity 0, so no path leads to the sink T.
 * Everything but the address is decoration and hidden from screen readers.
 * Vertical on phones so a long address never scrolls sideways; horizontal from 640px.
 */
function NoPathDrawing({ address }: { address: string }) {
  return (
    <div data-testid="no-path-drawing" className="my-10 flex w-full flex-col items-center gap-1 sm:flex-row">
      <span
        aria-hidden
        className="grid size-12 shrink-0 place-items-center rounded-full border-2 border-primary bg-card text-lg font-semibold text-primary ring-4 ring-(--node-halo)"
      >
        S
      </span>
      <Edge reached />
      <p className="min-w-0 rounded-2xl border-[1.5px] border-input bg-card px-4 py-2.5 text-lg leading-6 font-semibold wrap-anywhere text-foreground sm:max-w-80 shadow-[0_2px_7px_var(--shadow-soft)]">
        {address}
      </p>
      <Edge capacity={0} />
      <span
        aria-hidden
        className="grid size-12 shrink-0 place-items-center rounded-full border-2 border-foreground bg-foreground text-lg font-semibold text-card ring-4 ring-muted"
      >
        T
      </span>
    </div>
  )
}

/**
 * One edge with its arrowhead. The reached edge is cobalt and thick, like a chosen edge in the
 * playground: on load its line grows out of S (a transform, so it stays smooth) and its arrowhead
 * settles in as the line arrives; then the zero-capacity edge, in the zero-edge color, fades in.
 * All of it plays once, and only for people who allow motion.
 */
function Edge({ reached = false, capacity }: { reached?: boolean; capacity?: number }) {
  return (
    <div
      aria-hidden
      className={cn(
        // The zero edge is longer than the reached one: its label needs line on both sides to read as an edge.
        'relative w-12 shrink-0 sm:h-12 sm:w-auto sm:flex-1',
        reached ? 'h-14 sm:min-w-16' : 'h-20 sm:min-w-28',
        reached ? 'text-primary' : 'text-(--graph-arc-zero) motion-safe:animate-zero-edge',
      )}
    >
      <span
        className={cn(
          'absolute inset-x-0 top-1 bottom-2 mx-auto rounded-full bg-current',
          'sm:inset-x-auto sm:inset-y-0 sm:right-2 sm:left-1 sm:mx-0 sm:my-auto sm:w-auto',
          reached
            ? 'w-[3px] origin-top motion-safe:animate-draw-edge-y sm:h-[3px] sm:origin-left sm:motion-safe:animate-draw-edge-x'
            : 'w-0.5 sm:h-0.5',
        )}
      />
      <svg
        viewBox="0 0 12 12"
        className={cn(reached && 'motion-safe:animate-edge-arrive', 'absolute bottom-0 left-1/2 size-3 -translate-x-1/2 rotate-90 fill-current sm:top-1/2 sm:right-0 sm:bottom-auto sm:left-auto sm:translate-x-0 sm:-translate-y-1/2 sm:rotate-0')}
      >
        <path d="M0 0 12 6 0 12Z" />
      </svg>
      {capacity !== undefined && (
        <span className="absolute inset-0 m-auto h-fit w-fit min-w-6 rounded-[5px] border bg-card px-1 text-center text-[13px] leading-5 font-semibold text-foreground tabular-nums">
          {capacity}
        </span>
      )}
    </div>
  )
}
