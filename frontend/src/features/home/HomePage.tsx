import { Link } from 'react-router'
import { SiteHeader } from '@/components/layout/SiteHeader'
import { NetworkDiagram } from '@/components/network/NetworkDiagram'
import { Button } from '@/components/ui/button'
import { maximumFlow, network } from '@/features/playground/network'

const facts = [
  { term: 'Join with a PIN', detail: 'Type the 6 digits on the screen and pick a nickname. No account needed.' },
  { term: 'Race the whole class', detail: 'Up to 50 players over 1 to 3 rounds, each against the clock.' },
  { term: 'Guided or Challenge', detail: 'Guided Mode checks every move. Challenge Mode waits until your final answer.' },
]

const HOME_NAV_ITEMS = [{ to: '/login', label: 'Log in' }]

/** The introduction for visitors. It opens with the question every round asks, on a real network. */
export function HomePage() {
  return (
    <div className="flex min-h-dvh flex-col">
      <title>MaxFlow Racer</title>
      <SiteHeader homeTo="/" navLabel="Main" navItems={HOME_NAV_ITEMS} />
      <main className="mx-auto flex w-full max-w-[1200px] flex-1 flex-col justify-center gap-10 px-4 py-8 sm:px-6 sm:py-12 lg:gap-16">
        <div className="grid items-center gap-8 lg:grid-cols-[minmax(0,1fr)_minmax(0,1.15fr)] lg:gap-12">
          <div className="grid gap-5">
            <h1 className="text-[2.5rem] leading-[1.05] font-semibold tracking-[-0.03em] text-balance sm:text-6xl lg:text-7xl">
              How much can flow from S to T?
            </h1>
            <p className="max-w-[46ch] text-base text-pretty text-muted-foreground sm:text-lg">
              MaxFlow Racer is a classroom race. Everyone gets the same network, where each number is
              the most that edge can carry, and hurries to find its maximum flow.
            </p>
            <div className="flex flex-col gap-3 pt-1 sm:flex-row">
              <Button asChild className="h-12 px-6 text-base">
                <Link to="/join">Join a game</Link>
              </Button>
              <Button asChild variant="outline" className="h-12 px-6 text-base">
                <Link to="/host/games">Host a game</Link>
              </Button>
            </div>
          </div>

          <figure className="grid justify-items-center gap-3">
            <NetworkDiagram graph={network} flow={maximumFlow} className="w-full max-w-[640px]" />
            <figcaption className="text-center text-sm text-muted-foreground sm:text-base">
              This one carries 11 at most.{' '}
              <Link
                to="/playground"
                className="inline-flex min-h-11 items-center rounded-sm font-medium text-primary underline underline-offset-4 outline-none hover:text-primary-hover focus-visible:ring-3 focus-visible:ring-ring/50"
              >
                Try it yourself in the playground
              </Link>
            </figcaption>
          </figure>
        </div>

        <dl className="grid gap-5 border-t pt-6 sm:grid-cols-3 sm:gap-8 sm:pt-8">
          {facts.map(fact => (
            <div key={fact.term} className="grid content-start gap-1">
              <dt className="font-semibold">{fact.term}</dt>
              <dd className="text-sm text-pretty text-muted-foreground sm:text-base">{fact.detail}</dd>
            </div>
          ))}
        </dl>
      </main>
      <footer className="border-t">
        <div className="mx-auto flex w-full max-w-[1200px] flex-wrap items-center justify-between gap-2 px-4 py-2 text-sm text-muted-foreground sm:px-6">
          <span>MaxFlow Racer</span>
          <nav aria-label="Legal" className="flex items-center gap-4">
            <Link
              to="/privacy"
              className="inline-flex min-h-11 items-center rounded-sm underline underline-offset-4 outline-none hover:text-foreground focus-visible:ring-3 focus-visible:ring-ring/50"
            >
              Privacy policy
            </Link>
            <Link
              to="/terms"
              className="inline-flex min-h-11 items-center rounded-sm underline underline-offset-4 outline-none hover:text-foreground focus-visible:ring-3 focus-visible:ring-ring/50"
            >
              Terms of use
            </Link>
          </nav>
        </div>
      </footer>
    </div>
  )
}
