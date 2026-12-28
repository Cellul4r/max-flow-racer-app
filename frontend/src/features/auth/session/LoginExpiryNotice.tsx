import { useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { ClockAlert } from 'lucide-react'
import { getGetMyAccountQueryKey, useExtendLogin } from '@/api/generated/accounts/accounts'
import type { LoginResponse } from '@/api/generated/models'
import { Button } from '@/components/ui/button'
import { computeClockOffsetMs, formatTimer, remainingSeconds } from '@/lib/serverClock'
import { useNow } from '@/lib/useNow'
import { isUnauthenticatedError, useCurrentAccount } from './useCurrentAccount'
import { useHostSessionAuth } from './useHostSessionAuth'

const LOGIN_WARNING_SECONDS = 10 * 60

/**
 * Warns the host 10 minutes before `loginEndsAt` using server clock offset (WEB-12c). Allows one
 * extension via `POST /api/login/extend` while `canExtend` is true, then prompts full re-login.
 */
export function LoginExpiryNotice() {
  const auth = useHostSessionAuth()
  if (!auth) return null

  return <LoginExpiryNoticeBar fallbackAccount={auth.account} requestReauth={auth.requestReauth} />
}

function LoginExpiryNoticeBar({
  fallbackAccount,
  requestReauth,
}: {
  fallbackAccount: LoginResponse
  requestReauth: () => Promise<boolean>
}) {
  const queryClient = useQueryClient()
  const { data: currentAccount, dataUpdatedAt } = useCurrentAccount()
  const account = currentAccount ?? fallbackAccount
  const [fallbackReceivedAt] = useState(() => Date.now())
  const [extendError, setExtendError] = useState<string | null>(null)
  const extendLogin = useExtendLogin()
  const nowMs = useNow()

  const clockOffsetMs = computeClockOffsetMs(account.serverTime, dataUpdatedAt || fallbackReceivedAt)
  const secondsLeft = remainingSeconds(account.loginEndsAt, clockOffsetMs, nowMs)

  if (secondsLeft > LOGIN_WARNING_SECONDS) return null

  const expired = secondsLeft <= 0
  const message = expired
    ? 'Your login expired.'
    : account.canExtend
      ? `Your login ends in ${formatTimer(secondsLeft)}.`
      : `Your login ends in ${formatTimer(secondsLeft)} and cannot be extended again.`

  function handleExtend() {
    setExtendError(null)
    extendLogin.mutate(undefined, {
      onSuccess: updated => {
        queryClient.setQueryData(getGetMyAccountQueryKey(), updated)
      },
      onError: error => {
        if (isUnauthenticatedError(error)) {
          void requestReauth()
          return
        }
        setExtendError("Couldn't extend your login. Please try again.")
      },
    })
  }

  return (
    <div
      role="status"
      data-testid="login-expiry-notice"
      className="flex flex-wrap items-center justify-center gap-x-3 gap-y-2 border-b bg-(--warning-surface) px-4 py-2 text-center text-sm font-medium text-(--warning) tabular-nums"
    >
      <div className="flex items-center gap-2">
        <ClockAlert aria-hidden className="size-4 shrink-0" />
        <span>{message}</span>
      </div>
      {!expired && account.canExtend ? (
        <Button
          type="button"
          size="sm"
          variant="outline"
          disabled={extendLogin.isPending}
          onClick={handleExtend}
          className="h-8 border-(--warning)/40 bg-background/80 px-3 text-xs font-semibold text-foreground hover:bg-background"
        >
          {extendLogin.isPending ? 'Extending…' : 'Stay logged in'}
        </Button>
      ) : account.hasPassword ? (
        <Button
          type="button"
          size="sm"
          variant="outline"
          onClick={() => {
            void requestReauth()
          }}
          className="h-8 border-(--warning)/40 bg-background/80 px-3 text-xs font-semibold text-foreground hover:bg-background"
        >
          Log in again
        </Button>
      ) : (
        <Button
          type="button"
          size="sm"
          variant="outline"
          onClick={() => {
            void requestReauth()
          }}
          className="h-8 border-(--warning)/40 bg-background/80 px-3 text-xs font-semibold text-foreground hover:bg-background"
        >
          Log in with Google
        </Button>
      )}
      {extendError ? (
        <span className="text-xs font-medium text-(--danger-strong)">{extendError}</span>
      ) : null}
    </div>
  )
}
