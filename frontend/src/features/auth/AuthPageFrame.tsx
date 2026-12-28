import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { SiteHeader } from '@/components/layout/SiteHeader'

/** Centered single-card stage for host authentication pages, matching JoinPage. */
export function AuthPageFrame({
  title,
  heading,
  subtitle,
  children,
  footer,
  showLegalLinks = false,
}: {
  title: string
  heading: string
  subtitle?: string
  children: ReactNode
  footer?: ReactNode
  showLegalLinks?: boolean
}) {
  return (
    <div className="lobby-grid flex min-h-dvh flex-col">
      <title>{`${title} · MaxFlow Racer`}</title>
      <SiteHeader homeTo="/" />
      <main className="mx-auto grid w-full max-w-[440px] flex-1 content-start gap-6 px-4 py-8 sm:content-center sm:pb-[10vh]">
        <div className="grid gap-2 text-center">
          <h1 className="text-3xl font-semibold tracking-tight">{heading}</h1>
          {subtitle ? <p className="text-base text-pretty text-muted-foreground">{subtitle}</p> : null}
        </div>
        <div className="rounded-2xl border bg-card p-5 shadow-[0_12px_32px_-16px_var(--shadow-dialog)] sm:p-6">
          {children}
        </div>
        {footer ? <p className="text-center text-sm text-muted-foreground">{footer}</p> : null}
        {showLegalLinks ? (
          <nav aria-label="Legal" className="flex items-center justify-center gap-3 text-xs text-muted-foreground">
            <Link
              to="/privacy"
              className="inline-flex min-h-11 items-center rounded-sm underline underline-offset-4 outline-none hover:text-foreground focus-visible:ring-3 focus-visible:ring-ring/50"
            >
              Privacy policy
            </Link>
            <span aria-hidden="true">·</span>
            <Link
              to="/terms"
              className="inline-flex min-h-11 items-center rounded-sm underline underline-offset-4 outline-none hover:text-foreground focus-visible:ring-3 focus-visible:ring-ring/50"
            >
              Terms of use
            </Link>
          </nav>
        ) : null}
      </main>
    </div>
  )
}
