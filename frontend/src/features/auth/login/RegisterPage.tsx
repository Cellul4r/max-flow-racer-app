import { useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { CircleAlert } from 'lucide-react'
import { useForm, useWatch } from 'react-hook-form'
import { Link, Navigate, useLocation, useNavigate } from 'react-router'
import { registerAccount } from '@/api/generated/accounts/accounts'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { AuthPageFrame } from '../AuthPageFrame'
import { authProblem, registerSchema, sanitizeReturnTo } from '../authForms'
import { GoogleLoginButton } from './GoogleLoginButton'
import { PasswordInput } from '../PasswordInput'
import { PasswordRuleList } from '../PasswordRuleList'
import { useCurrentAccount } from '../session/useCurrentAccount'

/**
 * `/register`: creates a host account (`POST /api/accounts`). Registering does not log the host in;
 * on 201 it hands the email off to `/login`.
 */
export default function RegisterPage() {
  const location = useLocation()
  const navigate = useNavigate()
  const state = (location.state as { from?: unknown } | null) ?? null
  const returnTo = sanitizeReturnTo(state?.from)

  const accountQuery = useCurrentAccount()
  const [formError, setFormError] = useState<string | null>(null)
  const [emailTaken, setEmailTaken] = useState(false)

  const {
    control,
    register,
    handleSubmit,
    setError,
    setFocus,
    formState: { errors, isSubmitting, isSubmitted },
  } = useForm({
    resolver: zodResolver(registerSchema),
    defaultValues: { email: '', password: '' },
    reValidateMode: 'onChange',
  })
  const passwordValue = useWatch({ control, name: 'password', defaultValue: '' })
  const hasPasswordText = passwordValue.length > 0
  const showChecklistErrors = (isSubmitted || Boolean(errors.password)) && hasPasswordText
  const showPasswordErrorMessage = Boolean(errors.password?.message) && (!hasPasswordText || errors.password?.type === 'server')

  if (accountQuery.data) {
    return <Navigate to={returnTo} replace />
  }

  const onSubmit = handleSubmit(async values => {
    setFormError(null)
    setEmailTaken(false)
    try {
      const account = await registerAccount(values)
      navigate('/login', {
        replace: true,
        state: { registeredEmail: account.email, from: returnTo },
      })
    } catch (caught) {
      const problem = authProblem(caught)
      setEmailTaken(problem.emailTaken)
      if (problem.fieldErrors.email) setError('email', { type: 'server', message: problem.fieldErrors.email })
      if (problem.fieldErrors.password) setError('password', { type: 'server', message: problem.fieldErrors.password })
      if (problem.formError) setFormError(problem.formError)
      if (problem.fieldErrors.email) setFocus('email')
      else if (problem.fieldErrors.password) setFocus('password')
    }
  })

  return (
    <AuthPageFrame
      title="Create an account"
      heading="Create an account"
      subtitle="Build custom max-flow games and host them for your class."
      showLegalLinks
      footer={(
        <>
          Already have an account?{' '}
          <Link
            to="/login"
            state={{ from: returnTo }}
            className="rounded-sm font-medium text-primary underline underline-offset-4 outline-none hover:text-primary-hover focus-visible:ring-3 focus-visible:ring-ring/50"
          >
            Log in
          </Link>
        </>
      )}
    >
      <form noValidate className="grid gap-4" onSubmit={event => void onSubmit(event)}>
        <div className="grid gap-2">
          <Label htmlFor="register-email" className="text-base">Email</Label>
          <Input
            id="register-email"
            type="email"
            autoComplete="email"
            autoFocus
            placeholder="ann@school.com"
            className="h-12 text-base"
            aria-invalid={errors.email ? true : undefined}
            aria-describedby={errors.email ? 'register-email-error' : undefined}
            {...register('email', {
              onChange: () => {
                setFormError(null)
                setEmailTaken(false)
              },
            })}
          />
          {errors.email?.message ? (
            <p id="register-email-error" className="flex items-start gap-1.5 text-sm text-destructive">
              <CircleAlert aria-hidden className="mt-0.5 size-4 shrink-0" />
              <span>
                <span className="sr-only">Error:</span>{' '}
                {errors.email.message}
                {emailTaken ? (
                  <>
                    {' '}
                    <Link
                      to="/login"
                      state={{ from: returnTo }}
                      className="rounded-sm font-medium underline underline-offset-4 outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
                    >
                      Log in
                    </Link>
                  </>
                ) : null}
              </span>
            </p>
          ) : null}
        </div>

        <div className="grid gap-2">
          <Label htmlFor="register-password" className="text-base">Password</Label>
          <PasswordInput
            id="register-password"
            autoComplete="new-password"
            aria-invalid={errors.password ? true : undefined}
            aria-describedby={showPasswordErrorMessage ? 'register-password-error register-password-hint' : 'register-password-hint'}
            {...register('password', {
              onChange: () => setFormError(null),
            })}
          />
          <PasswordRuleList
            id="register-password-hint"
            password={passwordValue}
            showErrors={showChecklistErrors}
          />
          {showPasswordErrorMessage ? (
            <p id="register-password-error" className="flex items-start gap-1.5 text-sm text-destructive">
              <CircleAlert aria-hidden className="mt-0.5 size-4 shrink-0" />
              <span><span className="sr-only">Error:</span>{' '}{errors.password?.message}</span>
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

        <Button type="submit" className="h-12 text-base active:scale-[0.98]" disabled={isSubmitting}>
          {isSubmitting ? 'Creating account…' : 'Create account'}
        </Button>
      </form>

      <GoogleLoginButton label="Continue with Google" />
    </AuthPageFrame>
  )
}
