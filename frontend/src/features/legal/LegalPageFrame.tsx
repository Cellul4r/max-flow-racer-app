import type { ReactNode } from 'react'
import { ArrowLeft } from 'lucide-react'
import { Link } from 'react-router'
import { SiteHeader } from '@/components/layout/SiteHeader'

/**
 * Shared readable column frame for public legal pages (`/privacy` and `/terms`).
 */
export function LegalPageFrame({
  title,
  heading,
  updated,
  otherLink,
  children,
}: {
  title: string
  heading: string
  updated: string
  otherLink: { to: string; label: string }
  children: ReactNode
}) {
  return (
    <div className="flex min-h-dvh flex-col bg-background">
      <title>{`${title} · MaxFlow Racer`}</title>
      <SiteHeader homeTo="/" />
      <main className="mx-auto w-full max-w-[68ch] flex-1 px-4 py-8 sm:px-6 sm:py-12">
        <Link
          to="/"
          className="mb-4 inline-flex min-h-11 items-center gap-1.5 rounded-sm text-sm font-medium text-muted-foreground transition-colors outline-none hover:text-foreground focus-visible:ring-3 focus-visible:ring-ring/50"
        >
          <ArrowLeft aria-hidden className="size-4" />
          <span>Back to home</span>
        </Link>

        <header className="mb-8 grid gap-2 border-b pb-6">
          <h1 className="text-3xl font-semibold tracking-tight sm:text-4xl">{heading}</h1>
          <p className="text-sm text-muted-foreground">Last updated: {updated}</p>
        </header>

        <div className="grid gap-8 text-base leading-relaxed text-foreground">
          {children}
        </div>
      </main>

      <footer className="border-t">
        <div className="mx-auto flex w-full max-w-[68ch] flex-wrap items-center justify-between gap-4 px-4 py-4 text-sm text-muted-foreground sm:px-6">
          <span>MaxFlow Racer</span>
          <div className="flex items-center gap-4">
            <Link
              to="/"
              className="inline-flex min-h-11 items-center rounded-sm underline underline-offset-4 outline-none hover:text-foreground focus-visible:ring-3 focus-visible:ring-ring/50"
            >
              Home
            </Link>
            <Link
              to={otherLink.to}
              className="inline-flex min-h-11 items-center rounded-sm underline underline-offset-4 outline-none hover:text-foreground focus-visible:ring-3 focus-visible:ring-ring/50"
            >
              {otherLink.label}
            </Link>
          </div>
        </div>
      </footer>
    </div>
  )
}
