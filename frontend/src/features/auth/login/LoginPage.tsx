import { useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { useQueryClient } from '@tanstack/react-query'
import { CircleAlert } from 'lucide-react'
import { useForm, useWatch } from 'react-hook-form'
import { Link, Navigate, useLocation, useNavigate, useSearchParams } from 'react-router'
import { getGetMyAccountQueryKey, logIn } from '@/api/generated/accounts/accounts'
import { FieldError } from '@/components/form/FieldError'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { AuthPageFrame } from '../AuthPageFrame'
import { authProblem, loginSchema, sanitizeReturnTo } from '../authForms'
import { googleErrorMessage } from './googleAuth'
import { GoogleLoginButton } from './GoogleLoginButton'
import { PasswordInput } from '../PasswordInput'
import { useCurrentAccount } from '../session/useCurrentAccount'

type LoginLocationState = {
  from?: unknown
  registeredEmail?: string
  notice?: string
}

/**
 * `/login`: host sign-in with email + password (`POST /api/login`) or Google (`GET /api/login/google`).
 * Redirects back to `state.from` (or `/host/games`) once authenticated.
 */
export default function LoginPage() {
  const location = useLocation()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [searchParams] = useSearchParams()
  const state = (location.state as LoginLocationState | null) ?? null
  const returnTo = sanitizeReturnTo(state?.from)
  const registeredEmail = typeof state?.registeredEmail === 'string' ? state.registeredEmail : undefined
  const notice = typeof state?.notice === 'string' ? state.notice : undefined
  const googleBanner = googleErrorMessage(searchParams.get('google'))

  const accountQuery = useCurrentAccount()
  const [formError, setFormError] = useState<string | null>(null)

  const {
    control,
    register,
    handleSubmit,
    setError,
    setFocus,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(loginSchema),
    defaultValues: {
      email: registeredEmail ?? '',
      password: '',
    },
    reValidateMode: 'onSubmit',
  })

  const typedEmail = (useWatch({ control, name: 'email' }) ?? '').trim()

  if (accountQuery.data && !googleBanner) {
    return <Navigate to={returnTo} replace />
  }

  const onSubmit = handleSubmit(async values => {
    setFormError(null)
    try {
      const login = await logIn(values)
      queryClient.clear()
      queryClient.setQueryData(getGetMyAccountQueryKey(), login)
      navigate(returnTo, { replace: true })
    } catch (caught) {
      const problem = authProblem(caught)
      if (problem.fieldErrors.email) setError('email', { message: problem.fieldErrors.email })
      if (problem.fieldErrors.password) setError('password', { message: problem.fieldErrors.password })
      if (problem.formError) {
        setFormError(problem.formError)
        setFocus('password')
      }
    }
  })

  return (
    <AuthPageFrame
      title="Log in"
      heading="Log in"
      subtitle="Manage your games and host live classroom races."
      showLegalLinks
      footer={(
        <>
          New to MaxFlow Racer?{' '}
          <Link
            to="/register"
            state={{ from: returnTo }}
            className="rounded-sm font-medium text-primary underline underline-offset-4 outline-none hover:text-primary-hover focus-visible:ring-3 focus-visible:ring-ring/50"
          >
            Create an account
          </Link>
        </>
      )}
    >
      <div className="grid gap-4">
        {registeredEmail ? (
          <p role="status" className="rounded-lg border bg-accent px-4 py-3 text-sm font-medium text-accent-foreground">
            Account created for <strong className="font-semibold">{registeredEmail}</strong>. Log in to continue.
          </p>
        ) : notice ? (
          <p role="status" className="rounded-lg border bg-accent px-4 py-3 text-sm font-medium text-accent-foreground">
            {notice}
          </p>
        ) : null}

        {googleBanner ? (
          <div
            role="alert"
            className="flex items-start gap-2.5 rounded-lg border border-(--destructive-border) bg-(--destructive-surface) px-4 py-3 text-sm font-medium text-destructive"
          >
            <CircleAlert aria-hidden className="mt-0.5 size-4 shrink-0" />
            <span>
              {googleBanner.message}
              {googleBanner.offerRegister ? (
                <>
                  {' '}
                  <Link
                    to="/register"
                    state={{ from: returnTo }}
                    className="rounded-sm underline underline-offset-4 outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
                  >
                    Create an account
                  </Link>
                </>
              ) : null}
            </span>
          </div>
        ) : null}

        <form noValidate className="grid gap-4" onSubmit={event => void onSubmit(event)}>
          <div className="grid gap-2">
            <Label htmlFor="login-email" className="text-base">Email</Label>
            <Input
              id="login-email"
              type="email"
              autoComplete="email"
              autoFocus={!registeredEmail}
              placeholder="ann@school.com"
              className="h-12 text-base"
              aria-invalid={errors.email ? true : undefined}
              aria-describedby={errors.email ? 'login-email-error' : undefined}
              {...register('email', {
                onChange: () => setFormError(null),
              })}
            />
            {errors.email?.message ? (
              <p id="login-email-error" className="flex items-start gap-1.5 text-sm text-destructive">
                <CircleAlert aria-hidden className="mt-0.5 size-4 shrink-0" />
                <span><span className="sr-only">Error:</span>{' '}{errors.email.message}</span>
              </p>
            ) : null}
          </div>

          <div className="grid gap-2">
            <div className="flex items-baseline justify-between gap-2">
              <Label htmlFor="login-password" className="text-base">Password</Label>
              <Link
                to="/forgot-password"
                state={typedEmail ? { email: typedEmail } : undefined}
                className="rounded-sm text-sm font-medium text-primary underline underline-offset-4 outline-none hover:text-primary-hover focus-visible:ring-3 focus-visible:ring-ring/50"
              >
                Forgot password?
              </Link>
            </div>
            <PasswordInput
              id="login-password"
              autoComplete="current-password"
              autoFocus={Boolean(registeredEmail)}
              aria-invalid={errors.password ? true : undefined}
              aria-describedby={errors.password ? 'login-password-error' : undefined}
              {...register('password', {
                onChange: () => setFormError(null),
              })}
            />
            <FieldError name="password" message={errors.password?.message} />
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
            {isSubmitting ? 'Logging in…' : 'Log in'}
          </Button>
        </form>
      </div>

      <GoogleLoginButton label="Log in with Google" />
    </AuthPageFrame>
  )
}
