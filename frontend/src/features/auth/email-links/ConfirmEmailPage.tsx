import { useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { CheckCircle2, CircleAlert, MailCheck } from 'lucide-react'
import { Link } from 'react-router'
import {
  getGetMyAccountQueryKey,
  useConfirmEmail,
  useSendConfirmationEmail,
} from '@/api/generated/accounts/accounts'
import type { LoginResponse } from '@/api/generated/models'
import { ApiError } from '@/api/http'
import { Button } from '@/components/ui/button'
import { AuthPageFrame } from '../AuthPageFrame'
import { authProblem } from '../authForms'
import { useCurrentAccount } from '../session/useCurrentAccount'
import { useLinkToken } from './useLinkToken'

/**
 * `/confirm-email`: confirms an email address with the `#<token>` fragment (`POST /api/confirm-email`).
 * Works without logging in and never confirms automatically on page open so mail link scanners
 * cannot consume the link unintentionally (WEB-12e).
 */
export default function ConfirmEmailPage() {
  const queryClient = useQueryClient()
  const { token } = useLinkToken()
  const { data: account } = useCurrentAccount()
  const confirmEmail = useConfirmEmail()
  const sendConfirmation = useSendConfirmationEmail()

  const [confirmed, setConfirmed] = useState(false)
  const [linkInvalid, setLinkInvalid] = useState(false)
  const [resendNotice, setResendNotice] = useState<string | null>(null)
  const [formError, setFormError] = useState<string | null>(null)

  const isDeadLink = !confirmed && (!token || linkInvalid)

  async function handleConfirm() {
    if (!token) {
      setLinkInvalid(true)
      return
    }
    setFormError(null)
    try {
      await confirmEmail.mutateAsync({ data: { token } })
      setConfirmed(true)
      queryClient.setQueryData<LoginResponse | null>(getGetMyAccountQueryKey(), current =>
        current ? { ...current, emailConfirmed: true } : current,
      )
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 410) {
        setLinkInvalid(true)
        return
      }
      const problem = authProblem(caught)
      setFormError(problem.formError ?? 'Something went wrong. Please try again.')
    }
  }

  async function handleResend() {
    setFormError(null)
    setResendNotice(null)
    try {
      await sendConfirmation.mutateAsync()
      setResendNotice(
        account?.email
          ? `We sent a new confirmation link to ${account.email}. Check your inbox.`
          : 'We sent a new confirmation link. Check your inbox.',
      )
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 409) {
        setConfirmed(true)
        queryClient.setQueryData<LoginResponse | null>(getGetMyAccountQueryKey(), current =>
          current ? { ...current, emailConfirmed: true } : current,
        )
        return
      }
      const problem = authProblem(caught)
      setFormError(problem.formError ?? 'Could not send a new link right now. Please try again.')
    }
  }

  return (
    <AuthPageFrame
      title="Confirm email"
      heading={
        confirmed
          ? 'Email confirmed'
          : isDeadLink
            ? "This confirmation link doesn't work anymore"
            : 'Confirm your email'
      }
      subtitle={
        confirmed || isDeadLink
          ? undefined
          : 'Click below to confirm this email belongs to your MaxFlow Racer account.'
      }
      footer={
        confirmed
          ? undefined
          : account
            ? (
              <Link
                to="/host/games"
                className="rounded-sm font-medium text-primary underline underline-offset-4 outline-none hover:text-primary-hover focus-visible:ring-3 focus-visible:ring-ring/50"
              >
                Go to my games
              </Link>
              )
            : (
              <Link
                to="/login"
                className="rounded-sm font-medium text-primary underline underline-offset-4 outline-none hover:text-primary-hover focus-visible:ring-3 focus-visible:ring-ring/50"
              >
                Log in
              </Link>
              )
      }
    >
      {confirmed ? (
        <div className="grid gap-5">
          <div
            role="status"
            className="flex items-start gap-2.5 rounded-lg border border-(--success)/30 bg-(--success-surface) px-4 py-3 text-sm font-medium text-(--success-strong)"
          >
            <CheckCircle2 aria-hidden className="mt-0.5 size-4 shrink-0" />
            <span>Your email is confirmed. You&apos;re all set.</span>
          </div>
          <Button asChild className="h-12 text-base">
            <Link to={account ? '/host/games' : '/login'}>
              {account ? 'Go to my games' : 'Log in'}
            </Link>
          </Button>
        </div>
      ) : isDeadLink ? (
        <div className="grid gap-4">
          <div
            role="alert"
            className="flex items-start gap-2.5 rounded-lg border border-(--destructive-border) bg-(--destructive-surface) px-4 py-3 text-sm font-medium text-destructive"
          >
            <CircleAlert aria-hidden className="mt-0.5 size-4 shrink-0" />
            <span>
              Confirmation links expire after 24 hours, and requesting a new link replaces older ones.
            </span>
          </div>

          {resendNotice ? (
            <p
              role="status"
              className="flex items-start gap-2 rounded-lg border border-(--success)/30 bg-(--success-surface) px-4 py-3 text-sm font-medium text-(--success-strong)"
            >
              <CheckCircle2 aria-hidden className="mt-0.5 size-4 shrink-0" />
              <span>{resendNotice}</span>
            </p>
          ) : null}

          {formError ? (
            <div
              role="alert"
              className="flex items-start gap-2.5 rounded-lg border border-(--destructive-border) bg-(--destructive-surface) px-4 py-3 text-sm font-medium text-destructive"
            >
              <CircleAlert aria-hidden className="mt-0.5 size-4 shrink-0" />
              <span>{formError}</span>
            </div>
          ) : null}

          {account && !account.emailConfirmed ? (
            <Button
              type="button"
              className="h-12 text-base"
              disabled={sendConfirmation.isPending}
              onClick={() => void handleResend()}
            >
              {sendConfirmation.isPending ? 'Sending link…' : 'Send a new link'}
            </Button>
          ) : (
            <Button asChild className="h-12 text-base">
              <Link to={account ? '/host/games' : '/login'}>
                {account ? 'Back to my games' : 'Log in to get a new link'}
              </Link>
            </Button>
          )}
        </div>
      ) : (
        <div className="grid gap-4">
          {formError ? (
            <div
              role="alert"
              className="flex items-start gap-2.5 rounded-lg border border-(--destructive-border) bg-(--destructive-surface) px-4 py-3 text-sm font-medium text-destructive"
            >
              <CircleAlert aria-hidden className="mt-0.5 size-4 shrink-0" />
              <span>{formError}</span>
            </div>
          ) : null}
          <Button
            type="button"
            className="h-12 gap-2 text-base active:scale-[0.98]"
            disabled={confirmEmail.isPending}
            onClick={() => void handleConfirm()}
          >
            <MailCheck aria-hidden className="size-4" />
            <span>{confirmEmail.isPending ? 'Confirming…' : 'Confirm my email'}</span>
          </Button>
        </div>
      )}
    </AuthPageFrame>
  )
}
