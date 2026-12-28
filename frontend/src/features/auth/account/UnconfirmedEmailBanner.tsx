import { useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { Mail } from 'lucide-react'
import { getGetMyAccountQueryKey, useSendConfirmationEmail } from '@/api/generated/accounts/accounts'
import type { LoginResponse } from '@/api/generated/models'
import { ApiError } from '@/api/http'
import { Button } from '@/components/ui/button'
import { authProblem } from '../authForms'
import { CorrectEmailDialog } from './CorrectEmailDialog'
import { useCurrentAccount } from '../session/useCurrentAccount'
import { useHostSessionAuth } from '../session/useHostSessionAuth'

/**
 * Non-blocking reminder shown on standard host pages (`HostLayout`, never `HostSessionPage`)
 * while `emailConfirmed` is false, offering a resend action and email correction (WEB-12e).
 */
export function UnconfirmedEmailBanner() {
  const auth = useHostSessionAuth()
  if (!auth) return null

  return <UnconfirmedEmailBannerBar fallbackAccount={auth.account} />
}

function UnconfirmedEmailBannerBar({ fallbackAccount }: { fallbackAccount: LoginResponse }) {
  const queryClient = useQueryClient()
  const { data: currentAccount } = useCurrentAccount()
  const account = currentAccount ?? fallbackAccount
  const sendConfirmation = useSendConfirmationEmail()
  const [dialogOpen, setDialogOpen] = useState(false)
  const [statusMessage, setStatusMessage] = useState<string | null>(null)
  const [errorMessage, setErrorMessage] = useState<string | null>(null)

  if (account.emailConfirmed) return null

  function handleSendLink() {
    setStatusMessage(null)
    setErrorMessage(null)
    sendConfirmation.mutate(undefined, {
      onSuccess: () => {
        setStatusMessage(`We sent a new confirmation link to ${account.email}. Check your inbox.`)
      },
      onError: error => {
        if (error instanceof ApiError && error.status === 409) {
          queryClient.setQueryData<LoginResponse | null>(getGetMyAccountQueryKey(), prev =>
            prev ? { ...prev, emailConfirmed: true } : prev,
          )
          return
        }
        const problem = authProblem(error)
        setErrorMessage(problem.formError ?? "Couldn't send a link right now. Please try again.")
      },
    })
  }

  return (
    <>
      <div
        role="status"
        data-testid="unconfirmed-email-banner"
        className="flex flex-wrap items-center justify-center gap-x-3 gap-y-2 border-b bg-accent/60 px-4 py-2 text-center text-sm text-foreground"
      >
        <div className="flex min-w-0 items-center gap-2">
          <Mail aria-hidden className="size-4 shrink-0 text-primary" />
          <span className="truncate">
            Confirm your email (<strong className="font-mono text-xs font-semibold sm:text-sm">{account.email}</strong>).
          </span>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <Button
            type="button"
            size="sm"
            variant="outline"
            disabled={sendConfirmation.isPending}
            onClick={handleSendLink}
            className="h-8 bg-background/80 px-3 text-xs font-semibold"
          >
            {sendConfirmation.isPending ? 'Sending…' : 'Send a new link'}
          </Button>
          {account.hasPassword ? (
            <Button
              type="button"
              size="sm"
              variant="ghost"
              onClick={() => setDialogOpen(true)}
              className="h-8 px-2.5 text-xs font-medium text-muted-foreground hover:text-foreground"
            >
              Correct email
            </Button>
          ) : null}
        </div>

        {statusMessage ? (
          <span className="w-full text-xs font-medium text-(--success-strong)">{statusMessage}</span>
        ) : null}
        {errorMessage ? (
          <span className="w-full text-xs font-medium text-(--danger-strong)">{errorMessage}</span>
        ) : null}
      </div>

      <CorrectEmailDialog
        open={dialogOpen}
        onOpenChange={setDialogOpen}
        currentEmail={account.email}
        onUpdated={nextEmail => {
          setErrorMessage(null)
          setStatusMessage(`Email updated to ${nextEmail}. We sent a confirmation link there.`)
        }}
      />
    </>
  )
}
