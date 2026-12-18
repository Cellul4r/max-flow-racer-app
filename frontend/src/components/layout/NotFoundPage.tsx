import { ArrowLeft, LayoutGrid, RouteOff } from 'lucide-react'
import { Link, useLocation, useNavigate } from 'react-router'
import { Button } from '@/components/ui/button'

// Plays once and stops (no endless loop beside the text), and only for people who allow motion.
const popIn = 'motion-safe:animate-in zoom-in-75 fade-in duration-300 ease-out fill-mode-both'
const riseIn = 'motion-safe:animate-in fade-in slide-in-from-bottom-2 duration-300 ease-out fill-mode-both delay-100'

/** Shown for any address no route matches. Says what happened and offers a way on. */
export function NotFoundPage() {
  const location = useLocation()
  const navigate = useNavigate()
  // The first page of a visit has the key "default": there is nothing in this app to go back to.
  const canGoBack = location.key !== 'default'

  return (
    <main className="flex min-h-dvh items-center justify-center px-6 py-16">
      {/* React 19 moves this into <head>; each page has its own title (WCAG 2.4.2). */}
      <title>Page not found · MaxFlow Racer</title>

      <div className="flex w-full max-w-md flex-col items-center text-center">
        <div className={`mb-6 grid size-20 place-items-center rounded-2xl bg-accent text-accent-foreground ring-1 ring-primary/15 ${popIn}`}>
          <RouteOff aria-hidden className="size-10" strokeWidth={1.75} />
        </div>

        <div className={riseIn}>
          <h1 className="text-3xl font-semibold tracking-tight text-balance">Page not found</h1>
          <p className="mt-3 text-base text-pretty text-muted-foreground">
            We couldn’t find a page at{' '}
            <code className="rounded-md bg-card px-1.5 py-0.5 font-mono text-sm break-all text-foreground ring-1 ring-border">
              {location.pathname}
            </code>
            . Check the address for a typo.
          </p>

          <div className="mt-8 flex flex-col-reverse justify-center gap-3 sm:flex-row">
            {canGoBack && (
              <Button variant="outline" className="h-11 px-5 text-base" onClick={() => navigate(-1)}>
                <ArrowLeft aria-hidden />
                Go back
              </Button>
            )}
            <Button asChild className="h-11 px-5 text-base">
              <Link to="/host/games">
                <LayoutGrid aria-hidden />
                Go to My games
              </Link>
            </Button>
          </div>
        </div>
      </div>
    </main>
  )
}
