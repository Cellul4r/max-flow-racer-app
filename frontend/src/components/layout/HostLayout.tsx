import { CircleAlert, LogOut, UserRound } from 'lucide-react'
import { Link, Outlet } from 'react-router'
import { Button } from '@/components/ui/button'
import { LoginExpiryNotice } from '@/features/auth/session/LoginExpiryNotice'
import { UnconfirmedEmailBanner } from '@/features/auth/account/UnconfirmedEmailBanner'
import { useCurrentAccount, useHostLogout } from '@/features/auth/session/useCurrentAccount'
import { SiteHeader } from './SiteHeader'

const HOST_NAV_ITEMS = [{ to: '/host/games', label: 'My games' }]

/** The frame around every host page: wordmark, host navigation, logout, and the page itself. */
export function HostLayout() {
  const { data: account } = useCurrentAccount()
  const logout = useHostLogout()
  const email = account?.email

  return (
    <div className="flex min-h-dvh flex-col">
      <SiteHeader
        homeTo="/host/games"
        navLabel="Host"
        navItems={HOST_NAV_ITEMS}
        trailing={(
          <div className="hidden items-center gap-1 md:gap-2 sm:flex">
            {email ? (
              <Link
                to="/host/account"
                aria-label="Account"
                title={`Account (${email})`}
                className="inline-flex h-11 min-w-11 items-center justify-center gap-2 rounded-lg px-2.5 text-sm text-muted-foreground transition-colors hover:bg-muted hover:text-foreground focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50 md:px-3"
              >
                <UserRound aria-hidden className="size-4 shrink-0" />
                <span className="hidden max-w-[220px] truncate md:inline">{email}</span>
              </Link>
            ) : null}
            <Button
              type="button"
              variant="ghost"
              aria-label={logout.isPending ? 'Logging out…' : 'Log out'}
              title="Log out"
              className="h-11 min-w-11 gap-2 px-2.5 text-muted-foreground hover:text-foreground md:px-3"
              disabled={logout.isPending}
              onClick={() => logout.mutate()}
            >
              <LogOut aria-hidden className="size-4" />
              <span className="hidden md:inline">{logout.isPending ? 'Logging out…' : 'Log out'}</span>
            </Button>
          </div>
        )}
        menuFooter={(
          <>
            {email ? (
              <Link
                to="/host/account"
                className="flex h-11 items-center gap-2 rounded-md px-3 text-sm font-medium text-muted-foreground transition-colors hover:bg-muted hover:text-foreground"
                title={email}
              >
                <UserRound aria-hidden className="size-4 shrink-0" />
                <span className="truncate">{email}</span>
              </Link>
            ) : null}
            <Button
              type="button"
              variant="ghost"
              className="h-11 w-full justify-start gap-2 px-3 text-sm font-medium text-foreground"
              disabled={logout.isPending}
              onClick={() => logout.mutate()}
            >
              <LogOut aria-hidden className="size-4" />
              <span>{logout.isPending ? 'Logging out…' : 'Log out'}</span>
            </Button>
          </>
        )}
      />
      <LoginExpiryNotice />
      <UnconfirmedEmailBanner />
      {logout.isError ? (
        <div
          role="alert"
          className="flex items-center justify-center gap-2 border-b border-(--destructive-border) bg-(--destructive-surface) px-4 py-2 text-sm font-medium text-destructive"
        >
          <CircleAlert aria-hidden className="size-4 shrink-0" />
          <span>We couldn&apos;t log you out. Try again.</span>
        </div>
      ) : null}
      <main className="flex-1">
        <Outlet />
      </main>
    </div>
  )
}
