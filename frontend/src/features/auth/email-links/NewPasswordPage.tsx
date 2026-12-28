import { useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { useQueryClient } from '@tanstack/react-query'
import { CircleAlert } from 'lucide-react'
import { useForm, useWatch } from 'react-hook-form'
import { Link, useNavigate } from 'react-router'
import type { z } from 'zod'
import { getGetMyAccountQueryKey, useChooseNewPassword } from '@/api/generated/accounts/accounts'
import { ApiError } from '@/api/http'
import { Button } from '@/components/ui/button'
import { Label } from '@/components/ui/label'
import { AuthPageFrame } from '../AuthPageFrame'
import { authProblem, newPasswordSchema } from '../authForms'
import { PasswordInput } from '../PasswordInput'
import { PasswordRuleList } from '../PasswordRuleList'
import { useLinkToken } from './useLinkToken'

type NewPasswordValues = z.infer<typeof newPasswordSchema>

/**
 * `/new-password`: lets the user set a new password using the one-time `#<token>` fragment
 * (`POST /api/new-password`), then redirects to `/login` once saved (WEB-12e).
 */
export default function NewPasswordPage() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { token } = useLinkToken()
  const [linkInvalid, setLinkInvalid] = useState(false)
  const [formError, setFormError] = useState<string | null>(null)
  const chooseNewPassword = useChooseNewPassword()

  const {
    control,
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting, submitCount, touchedFields },
  } = useForm<NewPasswordValues>({
    resolver: zodResolver(newPasswordSchema),
    mode: 'onTouched',
    defaultValues: { newPassword: '' },
  })

  const newPasswordValue = useWatch({ control, name: 'newPassword' }) ?? ''
  const hasPasswordText = newPasswordValue.length > 0
  const showChecklistErrors = submitCount > 0 || Boolean(touchedFields.newPassword) || Boolean(errors.newPassword)
  const showPasswordErrorMessage =
    Boolean(errors.newPassword?.message) && (!hasPasswordText || errors.newPassword?.type === 'server')

  const isDeadLink = !token || linkInvalid

  const onSubmit = handleSubmit(async values => {
    if (!token) {
      setLinkInvalid(true)
      return
    }
    setFormError(null)
    try {
      await chooseNewPassword.mutateAsync({
        data: { token, newPassword: values.newPassword },
      })
      queryClient.clear()
      queryClient.setQueryData(getGetMyAccountQueryKey(), null)
      navigate('/login', {
        replace: true,
        state: { notice: 'Password updated. All devices were logged out. Log in with your new password.' },
      })
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 410) {
        setLinkInvalid(true)
        return
      }
      const problem = authProblem(caught, ['newPassword'])
      if (problem.fieldErrors.newPassword) {
        setError('newPassword', { type: 'server', message: problem.fieldErrors.newPassword })
      }
      if (problem.formError) {
        setFormError(problem.formError)
      }
    }
  })

  return (
    <AuthPageFrame
      title="Choose a new password"
      heading={isDeadLink ? "This link doesn't work anymore" : 'Choose a new password'}
      subtitle={isDeadLink ? undefined : 'All devices will be logged out once you save.'}
      footer={(
        <Link
          to="/login"
          className="rounded-sm font-medium text-primary underline underline-offset-4 outline-none hover:text-primary-hover focus-visible:ring-3 focus-visible:ring-ring/50"
        >
          Back to log in
        </Link>
      )}
    >
      {isDeadLink ? (
        <div className="grid gap-5">
          <div
            role="alert"
            className="flex items-start gap-2.5 rounded-lg border border-(--destructive-border) bg-(--destructive-surface) px-4 py-3 text-sm font-medium text-destructive"
          >
            <CircleAlert aria-hidden className="mt-0.5 size-4 shrink-0" />
            <span>
              Reset links work once and expire after 1 hour. Request a new link to choose your password.
            </span>
          </div>
          <Button asChild className="h-12 text-base">
            <Link to="/forgot-password">Request a new link</Link>
          </Button>
        </div>
      ) : (
        <form noValidate className="grid gap-4" onSubmit={event => void onSubmit(event)}>
          <div className="grid gap-2">
            <Label htmlFor="new-password-input" className="text-base">New password</Label>
            <PasswordInput
              id="new-password-input"
              autoComplete="new-password"
              autoFocus
              aria-invalid={errors.newPassword ? true : undefined}
              aria-describedby={
                showPasswordErrorMessage
                  ? 'new-password-error new-password-rules'
                  : 'new-password-rules'
              }
              {...register('newPassword', {
                onChange: () => setFormError(null),
              })}
            />
            <PasswordRuleList
              id="new-password-rules"
              password={newPasswordValue}
              showErrors={showChecklistErrors}
            />
            {showPasswordErrorMessage ? (
              <p id="new-password-error" className="flex items-start gap-1.5 text-sm text-destructive">
                <CircleAlert aria-hidden className="mt-0.5 size-4 shrink-0" />
                <span><span className="sr-only">Error:</span>{' '}{errors.newPassword?.message}</span>
              </p>
            ) : null}
          </div>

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
            type="submit"
            className="h-12 text-base active:scale-[0.98]"
            disabled={isSubmitting || chooseNewPassword.isPending}
          >
            {isSubmitting || chooseNewPassword.isPending ? 'Saving password…' : 'Save new password'}
          </Button>
        </form>
      )}
    </AuthPageFrame>
  )
}
