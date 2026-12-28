import { useCallback, useEffect, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { useQueryClient } from '@tanstack/react-query'
import { CircleAlert, ExternalLink } from 'lucide-react'
import { useForm } from 'react-hook-form'
import type { z } from 'zod'
import { getGetMyAccountQueryKey, getMyAccount, useLogIn } from '@/api/generated/accounts/accounts'
import type { LoginResponse } from '@/api/generated/models'
import { Button } from '@/components/ui/button'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'
import { Label } from '@/components/ui/label'
import { GoogleMark } from '../login/GoogleLoginButton'
import { PasswordInput } from '../PasswordInput'
import { authProblem, reauthSchema } from '../authForms'
import { isInAppBrowser } from '../login/googleAuth'
import { isUnauthenticatedError } from './useCurrentAccount'

type ReauthFormValues = z.infer<typeof reauthSchema>

/**
 * Prompts the host to re-authenticate in place without unmounting the underlying page or dropping
 * unsaved edits (WEB-12b). Password accounts re-login inline; Google-only accounts open Google in
 * a new tab and resume once signed back into the same email.
 */
export function ReauthDialog({
  open,
  account,
  onSuccess,
  onCancel,
  onLeave,
}: {
  open: boolean
  account: LoginResponse
  onSuccess: (fresh: LoginResponse) => void
  onCancel: () => void
  onLeave: () => void
}) {
  return (
    <Dialog open={open} onOpenChange={nextOpen => { if (!nextOpen) onCancel() }}>
      {open ? (
        <ReauthDialogBody
          account={account}
          onSuccess={onSuccess}
          onCancel={onCancel}
          onLeave={onLeave}
        />
      ) : null}
    </Dialog>
  )
}

function ReauthDialogBody({
  account,
  onSuccess,
  onCancel,
  onLeave,
}: {
  account: LoginResponse
  onSuccess: (fresh: LoginResponse) => void
  onCancel: () => void
  onLeave: () => void
}) {
  const queryClient = useQueryClient()
  const [formError, setFormError] = useState<string | null>(null)
  const [checkingGoogle, setCheckingGoogle] = useState(false)

  const {
    register,
    handleSubmit,
    setError,
    reset,
    formState: { errors, isSubmitting },
  } = useForm<ReauthFormValues>({
    resolver: zodResolver(reauthSchema),
    defaultValues: { password: '' },
  })

  const loginMutation = useLogIn()

  const completeRecovery = useCallback(
    (fresh: LoginResponse) => {
      queryClient.setQueryData(getGetMyAccountQueryKey(), fresh)
      setFormError(null)
      onSuccess(fresh)
    },
    [onSuccess, queryClient],
  )

  const checkGoogleSession = useCallback(
    async (explicit: boolean) => {
      if (checkingGoogle) return
      setCheckingGoogle(true)
      try {
        const fresh = await getMyAccount()
        if (fresh.email.toLowerCase() !== account.email.toLowerCase()) {
          setFormError(
            `You logged in as ${fresh.email}, not ${account.email}. Log back in with ${account.email} to keep this page's work.`,
          )
          return
        }
        completeRecovery(fresh)
      } catch (caught) {
        if (isUnauthenticatedError(caught)) {
          if (explicit) {
            setFormError("You're not logged in yet. Finish signing in with Google in the new tab, then try again.")
          }
          return
        }
        if (explicit) {
          setFormError("Couldn't check your login right now. Please try again.")
        }
      } finally {
        setCheckingGoogle(false)
      }
    },
    [account.email, checkingGoogle, completeRecovery],
  )

  useEffect(() => {
    if (account.hasPassword) return

    function handleFocus() {
      void checkGoogleSession(false)
    }

    function handleVisibility() {
      if (document.visibilityState === 'visible') {
        void checkGoogleSession(false)
      }
    }

    window.addEventListener('focus', handleFocus)
    document.addEventListener('visibilitychange', handleVisibility)
    return () => {
      window.removeEventListener('focus', handleFocus)
      document.removeEventListener('visibilitychange', handleVisibility)
    }
  }, [account.hasPassword, checkGoogleSession])

  async function onPasswordSubmit(values: ReauthFormValues) {
    setFormError(null)
    try {
      const fresh = await loginMutation.mutateAsync({
        data: { email: account.email, password: values.password },
      })
      reset({ password: '' })
      completeRecovery(fresh)
    } catch (error) {
      const problem = authProblem(error, ['password'])
      if (problem.fieldErrors.password) {
        setError('password', { type: 'server', message: problem.fieldErrors.password })
      }
      if (problem.formError) {
        setFormError(problem.formError)
      }
    }
  }

  return (
    <DialogContent>
        <DialogHeader>
          <DialogTitle>Log in again to continue</DialogTitle>
          <DialogDescription>
            Your login ended. Log back in as <span className="font-medium text-foreground">{account.email}</span> without losing your work on this page.
          </DialogDescription>
        </DialogHeader>

        {formError ? (
          <div
            role="alert"
            className="flex items-start gap-2.5 rounded-lg border border-destructive/30 bg-(--danger-surface) px-3.5 py-2.5 text-sm text-(--danger-strong)"
          >
            <CircleAlert aria-hidden className="mt-0.5 size-4 shrink-0" />
            <span>{formError}</span>
          </div>
        ) : null}

        {account.hasPassword ? (
          <form noValidate onSubmit={handleSubmit(onPasswordSubmit)} className="grid gap-4">
            <div className="grid gap-1.5">
              <Label htmlFor="reauth-password">Password</Label>
              <PasswordInput
                id="reauth-password"
                autoComplete="current-password"
                autoFocus
                aria-invalid={errors.password ? true : undefined}
                aria-describedby={errors.password ? 'reauth-password-error' : undefined}
                {...register('password')}
              />
              {errors.password?.message ? (
                <p id="reauth-password-error" className="text-xs font-medium text-(--danger)">
                  {errors.password.message}
                </p>
              ) : null}
            </div>
            <DialogFooter className="gap-2 sm:justify-between">
              <Button type="button" variant="ghost" onClick={onLeave}>
                Go to log in
              </Button>
              <div className="flex flex-wrap justify-end gap-2">
                <Button type="button" variant="outline" onClick={onCancel}>
                  Cancel
                </Button>
                <Button type="submit" disabled={isSubmitting || loginMutation.isPending}>
                  {isSubmitting || loginMutation.isPending ? 'Logging in…' : 'Log in and continue'}
                </Button>
              </div>
            </DialogFooter>
          </form>
        ) : (
          <div className="grid gap-4">
            {isInAppBrowser() ? (
              <p className="rounded-lg border bg-muted/60 px-3.5 py-2.5 text-sm text-foreground">
                Google login is blocked inside this app browser. Open the site in your normal browser to continue.
              </p>
            ) : (
              <a
                href="/api/login/google"
                target="_blank"
                rel="noopener noreferrer"
                className="inline-flex min-h-11 w-full items-center justify-center gap-3 rounded-lg border border-[#747775] bg-white px-4 text-sm font-medium text-[#1F1F1F] transition-colors outline-none hover:bg-[#F8F9FA] focus-visible:ring-3 focus-visible:ring-ring/50 dark:border-[#8E918F] dark:bg-[#131314] dark:text-[#E3E3E3] dark:hover:bg-[#1F1F21]"
              >
                <GoogleMark />
                <span>Log in with Google</span>
                <ExternalLink aria-hidden className="size-4 text-muted-foreground" />
              </a>
            )}
            <DialogFooter className="gap-2 sm:justify-between">
              <Button type="button" variant="ghost" onClick={onLeave}>
                Go to log in
              </Button>
              <div className="flex flex-wrap justify-end gap-2">
                <Button type="button" variant="outline" onClick={onCancel}>
                  Cancel
                </Button>
                <Button
                  type="button"
                  variant="secondary"
                  disabled={checkingGoogle}
                  onClick={() => {
                    void checkGoogleSession(true)
                  }}
                >
                  {checkingGoogle ? 'Checking…' : "I'm logged in"}
                </Button>
              </div>
            </DialogFooter>
          </div>
        )}
      </DialogContent>
  )
}
