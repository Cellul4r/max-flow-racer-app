import { useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { useQueryClient } from '@tanstack/react-query'
import { CircleAlert } from 'lucide-react'
import { useForm } from 'react-hook-form'
import type { z } from 'zod'
import { getGetMyAccountQueryKey, useCorrectEmail } from '@/api/generated/accounts/accounts'
import type { LoginResponse } from '@/api/generated/models'
import { ApiError } from '@/api/http'
import { Button } from '@/components/ui/button'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { authProblem, correctEmailSchema } from '../authForms'
import { PasswordInput } from '../PasswordInput'

type CorrectEmailValues = z.infer<typeof correctEmailSchema>

/**
 * Modal for fixing a mistyped email before it has been confirmed (`PUT /api/accounts/me/email`).
 * Requires the current password so an unattended computer cannot redirect reset links.
 */
export function CorrectEmailDialog({
  open,
  onOpenChange,
  currentEmail,
  onUpdated,
}: {
  open: boolean
  onOpenChange: (open: boolean) => void
  currentEmail: string
  onUpdated: (nextEmail: string) => void
}) {
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      {open ? (
        <CorrectEmailDialogBody
          currentEmail={currentEmail}
          onClose={() => onOpenChange(false)}
          onUpdated={onUpdated}
        />
      ) : null}
    </Dialog>
  )
}

function CorrectEmailDialogBody({
  currentEmail,
  onClose,
  onUpdated,
}: {
  currentEmail: string
  onClose: () => void
  onUpdated: (nextEmail: string) => void
}) {
  const queryClient = useQueryClient()
  const correctEmail = useCorrectEmail()
  const [formError, setFormError] = useState<string | null>(null)

  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<CorrectEmailValues>({
    resolver: zodResolver(correctEmailSchema),
    defaultValues: { email: currentEmail, currentPassword: '' },
    reValidateMode: 'onSubmit',
  })

  async function onSubmit(values: CorrectEmailValues) {
    setFormError(null)
    try {
      const updated = await correctEmail.mutateAsync({
        data: { email: values.email, currentPassword: values.currentPassword },
      })
      queryClient.setQueryData<LoginResponse | null>(getGetMyAccountQueryKey(), prev =>
        prev
          ? { ...prev, email: updated.email, emailConfirmed: false }
          : prev,
      )
      onUpdated(updated.email)
      onClose()
    } catch (caught) {
      const problem = authProblem(caught, ['email', 'currentPassword'])
      if (problem.fieldErrors.email) {
        setError('email', { type: 'server', message: problem.fieldErrors.email })
      }
      if (problem.fieldErrors.currentPassword) {
        setError('currentPassword', { type: 'server', message: problem.fieldErrors.currentPassword })
      }
      if (caught instanceof ApiError && caught.status === 409 && !problem.fieldErrors.email) {
        void queryClient.invalidateQueries({ queryKey: getGetMyAccountQueryKey() })
        onClose()
        return
      }
      if (problem.formError) {
        setFormError(problem.formError)
      }
    }
  }

  return (
    <DialogContent>
      <DialogHeader>
        <DialogTitle>Correct your email</DialogTitle>
        <DialogDescription>
          Enter the email where you want confirmation and password reset links sent.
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

      <form noValidate onSubmit={handleSubmit(onSubmit)} className="grid gap-4">
        <div className="grid gap-1.5">
          <Label htmlFor="correct-email-input">New email</Label>
          <Input
            id="correct-email-input"
            type="email"
            autoComplete="email"
            autoFocus
            aria-invalid={errors.email ? true : undefined}
            aria-describedby={errors.email ? 'correct-email-error' : undefined}
            {...register('email', { onChange: () => setFormError(null) })}
          />
          {errors.email?.message ? (
            <p id="correct-email-error" className="text-xs font-medium text-(--danger)">
              {errors.email.message}
            </p>
          ) : null}
        </div>

        <div className="grid gap-1.5">
          <Label htmlFor="correct-email-password">Current password</Label>
          <PasswordInput
            id="correct-email-password"
            autoComplete="current-password"
            aria-invalid={errors.currentPassword ? true : undefined}
            aria-describedby={errors.currentPassword ? 'correct-email-password-error' : undefined}
            {...register('currentPassword', { onChange: () => setFormError(null) })}
          />
          {errors.currentPassword?.message ? (
            <p id="correct-email-password-error" className="text-xs font-medium text-(--danger)">
              {errors.currentPassword.message}
            </p>
          ) : null}
        </div>

        <DialogFooter>
          <Button type="button" variant="ghost" onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit" disabled={isSubmitting || correctEmail.isPending}>
            {isSubmitting || correctEmail.isPending ? 'Saving…' : 'Save email'}
          </Button>
        </DialogFooter>
      </form>
    </DialogContent>
  )
}
