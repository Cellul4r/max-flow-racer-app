import { useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { CheckCircle2, CircleAlert } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { Link, useLocation } from 'react-router'
import type { z } from 'zod'
import { useRequestNewPassword } from '@/api/generated/accounts/accounts'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { AuthPageFrame } from '../AuthPageFrame'
import { authProblem, forgotPasswordSchema } from '../authForms'

type ForgotPasswordValues = z.infer<typeof forgotPasswordSchema>

type ForgotPasswordLocationState = {
  email?: unknown
}

/**
 * `/forgot-password`: requests a password reset email (`POST /api/forgot-password`). Shows the
 * exact same confirmation regardless of whether an account exists for the address (WEB-12e).
 */
export default function ForgotPasswordPage() {
  const location = useLocation()
  const state = (location.state as ForgotPasswordLocationState | null) ?? null
  const prefilledEmail = typeof state?.email === 'string' ? state.email : ''

  const [sentEmail, setSentEmail] = useState<string | null>(null)
  const [formError, setFormError] = useState<string | null>(null)
  const requestNewPassword = useRequestNewPassword()

  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<ForgotPasswordValues>({
    resolver: zodResolver(forgotPasswordSchema),
    defaultValues: { email: prefilledEmail },
    reValidateMode: 'onSubmit',
  })

  const onSubmit = handleSubmit(async values => {
    setFormError(null)
    try {
      await requestNewPassword.mutateAsync({ data: { email: values.email } })
      setSentEmail(values.email)
    } catch (caught) {
      const problem = authProblem(caught, ['email'])
      if (problem.fieldErrors.email) {
        setError('email', { type: 'server', message: problem.fieldErrors.email })
      }
      if (problem.formError) {
        setFormError(problem.formError)
      }
    }
  })

  return (
    <AuthPageFrame
      title="Forgot password"
      heading="Forgot password"
      subtitle="Enter your email and we'll send a link to choose a new password."
      footer={(
        <Link
          to="/login"
          className="rounded-sm font-medium text-primary underline underline-offset-4 outline-none hover:text-primary-hover focus-visible:ring-3 focus-visible:ring-ring/50"
        >
          Back to log in
        </Link>
      )}
    >
      {sentEmail ? (
        <div className="grid gap-5">
          <div
            role="status"
            className="flex items-start gap-2.5 rounded-lg border border-(--success)/30 bg-(--success-surface) px-4 py-3 text-sm font-medium text-(--success-strong)"
          >
            <CheckCircle2 aria-hidden className="mt-0.5 size-4 shrink-0" />
            <span>
              If an account exists for <strong className="font-semibold">{sentEmail}</strong>, we sent a link to choose a new password. Check your inbox.
            </span>
          </div>
          <div className="flex flex-wrap items-center gap-3">
            <Button asChild className="h-11 flex-1 text-base">
              <Link to="/login">Back to log in</Link>
            </Button>
            <Button
              type="button"
              variant="outline"
              className="h-11"
              onClick={() => {
                setSentEmail(null)
                setFormError(null)
              }}
            >
              Try another email
            </Button>
          </div>
        </div>
      ) : (
        <form noValidate className="grid gap-4" onSubmit={event => void onSubmit(event)}>
          <div className="grid gap-2">
            <Label htmlFor="forgot-email" className="text-base">Email</Label>
            <Input
              id="forgot-email"
              type="email"
              autoComplete="email"
              autoFocus
              placeholder="ann@school.com"
              className="h-12 text-base"
              aria-invalid={errors.email ? true : undefined}
              aria-describedby={errors.email ? 'forgot-email-error' : undefined}
              {...register('email', {
                onChange: () => setFormError(null),
              })}
            />
            {errors.email?.message ? (
              <p id="forgot-email-error" className="flex items-start gap-1.5 text-sm text-destructive">
                <CircleAlert aria-hidden className="mt-0.5 size-4 shrink-0" />
                <span><span className="sr-only">Error:</span>{' '}{errors.email.message}</span>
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
            disabled={isSubmitting || requestNewPassword.isPending}
          >
            {isSubmitting || requestNewPassword.isPending ? 'Sending link…' : 'Send reset link'}
          </Button>
        </form>
      )}
    </AuthPageFrame>
  )
}
