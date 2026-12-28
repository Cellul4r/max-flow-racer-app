import { RotateCw, TriangleAlert } from 'lucide-react'
import { Navigate, Outlet, useLocation, useNavigate } from 'react-router'
import { SiteHeader } from '@/components/layout/SiteHeader'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { HostSessionAuthProvider } from './HostSessionAuthContext'
import { useCurrentAccount } from './useCurrentAccount'

/**
 * Protects host routes (`/host/*`). Sends unauthenticated visitors (401 / `null`) to `/login` while
 * keeping where they wanted to go in `state.from`; server/network errors show a retry UI rather than
 * kicking an authenticated host out on a transient blip.
 */
export function RequireHostAuth() {
  const location = useLocation()
  const navigate = useNavigate()
  const { data, dataUpdatedAt, isPending, isError, refetch } = useCurrentAccount()

  if (isPending) {
    return (
      <div className="flex min-h-dvh flex-col bg-background" aria-busy="true">
        <SiteHeader homeTo="/host/games" />
        <main className="mx-auto flex w-full max-w-[1040px] flex-1 flex-col gap-6 px-4 py-8 sm:px-6">
          <p role="status" className="sr-only">Checking login…</p>
          <Skeleton className="h-10 w-48 rounded-lg" />
          <Skeleton className="h-28 w-full rounded-2xl" />
          <Skeleton className="h-28 w-full rounded-2xl" />
        </main>
      </div>
    )
  }

  if (isError) {
    return (
      <div className="flex min-h-dvh flex-col bg-background">
        <SiteHeader homeTo="/" />
        <main className="mx-auto flex w-full max-w-xl flex-1 flex-col items-center justify-center px-6 py-16">
          <div
            role="alert"
            className="flex w-full flex-wrap items-center gap-3 rounded-lg border border-(--destructive-border) bg-(--destructive-surface) p-4 text-destructive"
          >
            <TriangleAlert aria-hidden className="size-5 shrink-0" />
            <p className="flex-1">We couldn&apos;t check your login.</p>
            <Button type="button" variant="outline" className="h-11 px-4" onClick={() => void refetch()}>
              <RotateCw aria-hidden />
              Try again
            </Button>
          </div>
        </main>
      </div>
    )
  }

  if (!data) {
    const from = `${location.pathname}${location.search}${location.hash}`
    return <Navigate to="/login" replace state={{ from }} />
  }

  return (
    <HostSessionAuthProvider
      account={data}
      dataUpdatedAt={dataUpdatedAt}
      onLeave={() => navigate('/login', { replace: true })}
    >
      <Outlet />
    </HostSessionAuthProvider>
  )
}
