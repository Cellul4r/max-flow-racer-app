import { useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { useQueryClient } from '@tanstack/react-query'
import { CheckCircle2, CircleAlert, KeyRound } from 'lucide-react'
import { useForm, useWatch } from 'react-hook-form'
import type { z } from 'zod'
import {
  getGetMyAccountQueryKey,
  useChangePassword,
  useRequestNewPassword,
} from '@/api/generated/accounts/accounts'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Label } from '@/components/ui/label'
import { PasswordInput } from '../PasswordInput'
import { PasswordRuleList } from '../PasswordRuleList'
import { authProblem, changePasswordSchema } from '../authForms'
import { useCurrentAccount } from '../session/useCurrentAccount'

type ChangePasswordValues = z.infer<typeof changePasswordSchema>

/**
 * Dedicated host account settings page (`/host/account`, WEB-12d). Supports changing password for
 * password-backed hosts, or requesting a "choose a password" link for Google-only hosts.
 */
export default function AccountPage() {
  const queryClient = useQueryClient()
  const { data: account } = useCurrentAccount()
  const [formError, setFormError] = useState<string | null>(null)
  const [successMessage, setSuccessMessage] = useState<string | null>(null)

  const changePassword = useChangePassword()
  const requestNewPassword = useRequestNewPassword()

  const {
    control,
    register,
    handleSubmit,
    reset,
    setError,
    formState: { errors, isSubmitting, submitCount, touchedFields },
  } = useForm<ChangePasswordValues>({
    resolver: zodResolver(changePasswordSchema),
    mode: 'onTouched',
    defaultValues: { currentPassword: '', newPassword: '' },
  })

  const newPasswordValue = useWatch({ control, name: 'newPassword' }) ?? ''
  const hasNewPasswordText = newPasswordValue.length > 0
  const showChecklistErrors = submitCount > 0 || Boolean(touchedFields.newPassword) || Boolean(errors.newPassword)
  const showNewPasswordError =
    Boolean(errors.newPassword?.message) && (!hasNewPasswordText || errors.newPassword?.type === 'server')

  async function onSubmit(values: ChangePasswordValues) {
    setFormError(null)
    setSuccessMessage(null)
    try {
      const updated = await changePassword.mutateAsync({
        data: {
          currentPassword: values.currentPassword,
          newPassword: values.newPassword,
        },
      })
      queryClient.setQueryData(getGetMyAccountQueryKey(), updated)
      reset({ currentPassword: '', newPassword: '' })
      setSuccessMessage('Password updated. Other devices have been logged out.')
    } catch (error) {
      const problem = authProblem(error, ['currentPassword', 'newPassword'])
      if (problem.fieldErrors.currentPassword) {
        setError('currentPassword', { type: 'server', message: problem.fieldErrors.currentPassword })
      }
      if (problem.fieldErrors.newPassword) {
        setError('newPassword', { type: 'server', message: problem.fieldErrors.newPassword })
      }
      if (problem.formError) {
        setFormError(problem.formError)
      }
    }
  }

  function handleChoosePassword() {
    if (!account?.email) return
    setFormError(null)
    setSuccessMessage(null)
    requestNewPassword.mutate(
      { data: { email: account.email } },
      {
        onSuccess: () => {
          setSuccessMessage(`We sent a link to ${account.email} to choose a password. Check your inbox.`)
        },
        onError: error => {
          const problem = authProblem(error)
          setFormError(problem.formError ?? 'Something went wrong. Please try again.')
        },
      },
    )
  }

  return (
    <div className="mx-auto flex w-full max-w-2xl flex-col gap-6 px-4 py-8 sm:px-6 sm:py-10">
      <header className="grid gap-1">
        <h1 className="text-2xl font-bold tracking-tight text-foreground sm:text-3xl">Account</h1>
        {account?.email ? (
          <p className="font-mono text-sm text-muted-foreground">{account.email}</p>
        ) : null}
      </header>

      {successMessage ? (
        <div
          role="status"
          className="flex items-start gap-2.5 rounded-lg border border-(--success)/30 bg-(--success-surface) px-4 py-3 text-sm font-medium text-(--success-strong)"
        >
          <CheckCircle2 aria-hidden className="mt-0.5 size-4 shrink-0" />
          <span>{successMessage}</span>
        </div>
      ) : null}

      {formError ? (
        <div
          role="alert"
          className="flex items-start gap-2.5 rounded-lg border border-destructive/30 bg-(--danger-surface) px-4 py-3 text-sm text-(--danger-strong)"
        >
          <CircleAlert aria-hidden className="mt-0.5 size-4 shrink-0" />
          <span>{formError}</span>
        </div>
      ) : null}

      {account?.hasPassword ? (
        <Card>
          <CardHeader>
            <CardTitle className="flex items-center gap-2 text-lg">
              <KeyRound aria-hidden className="size-4 text-primary" />
              <span>Change password</span>
            </CardTitle>
            <CardDescription>
              You&apos;ll stay logged in here. Other devices will be logged out.
            </CardDescription>
          </CardHeader>
          <CardContent>
            <form noValidate onSubmit={handleSubmit(onSubmit)} className="grid max-w-md gap-5">
              <div className="grid gap-1.5">
                <Label htmlFor="account-current-password">Current password</Label>
                <PasswordInput
                  id="account-current-password"
                  autoComplete="current-password"
                  aria-invalid={errors.currentPassword ? true : undefined}
                  aria-describedby={errors.currentPassword ? 'account-current-password-error' : undefined}
                  {...register('currentPassword')}
                />
                {errors.currentPassword?.message ? (
                  <p id="account-current-password-error" className="text-xs font-medium text-(--danger)">
                    {errors.currentPassword.message}
                  </p>
                ) : null}
              </div>

              <div className="grid gap-2">
                <Label htmlFor="account-new-password">New password</Label>
                <PasswordInput
                  id="account-new-password"
                  autoComplete="new-password"
                  aria-invalid={errors.newPassword ? true : undefined}
                  aria-describedby={
                    showNewPasswordError
                      ? 'account-password-rules account-new-password-error'
                      : 'account-password-rules'
                  }
                  {...register('newPassword')}
                />
                <PasswordRuleList
                  id="account-password-rules"
                  password={newPasswordValue}
                  showErrors={showChecklistErrors}
                />
                {showNewPasswordError ? (
                  <p id="account-new-password-error" className="text-xs font-medium text-(--danger)">
                    {errors.newPassword?.message}
                  </p>
                ) : null}
              </div>

              <div>
                <Button
                  type="submit"
                  className="min-h-11"
                  disabled={isSubmitting || changePassword.isPending}
                >
                  {isSubmitting || changePassword.isPending ? 'Updating password…' : 'Update password'}
                </Button>
              </div>
            </form>
          </CardContent>
        </Card>
      ) : (
        <Card>
          <CardHeader>
            <CardTitle className="flex items-center gap-2 text-lg">
              <KeyRound aria-hidden className="size-4 text-primary" />
              <span>Choose a password</span>
            </CardTitle>
            <CardDescription>
              You currently log in with Google. Add a password so you can also log in with {account?.email ?? 'your email'}.
            </CardDescription>
          </CardHeader>
          <CardContent>
            <Button
              type="button"
              className="min-h-11"
              disabled={requestNewPassword.isPending || !account?.email}
              onClick={handleChoosePassword}
            >
              {requestNewPassword.isPending ? 'Sending link…' : 'Choose a password'}
            </Button>
          </CardContent>
        </Card>
      )}
    </div>
  )
}
