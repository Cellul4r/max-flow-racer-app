import { z } from 'zod'
import type { ApiErrorResponse } from '@/api/generated/models'
import { ApiError } from '@/api/http'

/** Mirrors backend Email.java & Password.java rules and messages verbatim. */
const EMAIL_MAX_LENGTH = 254
const PASSWORD_MIN_LENGTH = 8
const PASSWORD_MAX_LENGTH = 128

const DOMAIN_PART = '[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?'
const EMAIL_SHAPE = new RegExp(`^[a-z0-9.!#$%&'*+/=?^_\`{|}~-]+@${DOMAIN_PART}(?:\\.${DOMAIN_PART})+$`)
const DIGIT = /\p{Nd}/u
const SPECIAL = /[\p{P}\p{S}]/u

export type PasswordRuleKey = 'minLength' | 'hasNumber' | 'hasSpecial'

export type PasswordRuleCheck = {
  key: PasswordRuleKey
  label: string
  missingLabel: string
  passed: boolean
}

export type PasswordEvaluation = {
  rules: PasswordRuleCheck[]
  tooLong: boolean
  isEmpty: boolean
  allPassed: boolean
}

/**
 * Evaluates every password requirement individually (matching Password.java NFC normalization and
 * Unicode code-point counting) so the UI can show exactly which rules passed or did not pass.
 */
export function evaluatePasswordRules(raw: string): PasswordEvaluation {
  const normalized = raw.normalize('NFC')
  const length = [...normalized].length
  const rules: PasswordRuleCheck[] = [
    {
      key: 'minLength',
      label: `At least ${PASSWORD_MIN_LENGTH} characters`,
      missingLabel: `at least ${PASSWORD_MIN_LENGTH} characters`,
      passed: length >= PASSWORD_MIN_LENGTH,
    },
    {
      key: 'hasNumber',
      label: 'At least one number (0–9)',
      missingLabel: 'a number',
      passed: DIGIT.test(normalized),
    },
    {
      key: 'hasSpecial',
      label: 'At least one special character (like ! or #)',
      missingLabel: 'a special character like ! or #',
      passed: SPECIAL.test(normalized),
    },
  ]
  const tooLong = length > PASSWORD_MAX_LENGTH
  const isEmpty = normalized.length === 0
  return {
    rules,
    tooLong,
    isEmpty,
    allPassed: !isEmpty && !tooLong && rules.every(rule => rule.passed),
  }
}

function formatMissingPasswordMessage(missing: PasswordRuleCheck[]): string {
  if (missing.length === 1) {
    switch (missing[0].key) {
      case 'minLength':
        return `Use at least ${PASSWORD_MIN_LENGTH} characters.`
      case 'hasNumber':
        return 'Add a number.'
      case 'hasSpecial':
        return 'Add a special character like ! or #.'
    }
  }
  if (missing.length === 2) {
    return `Password is missing: ${missing[0].missingLabel} and ${missing[1].missingLabel}.`
  }
  return `Password is missing: ${missing[0].missingLabel}, ${missing[1].missingLabel}, and ${missing[2].missingLabel}.`
}

function passwordFieldSchema(emptyMessage: string) {
  return z.string()
    .transform(value => value.normalize('NFC'))
    .superRefine((value, context) => {
      const evaluation = evaluatePasswordRules(value)
      if (evaluation.isEmpty) {
        context.addIssue({ code: 'custom', message: emptyMessage })
        return
      }
      if (evaluation.tooLong) {
        context.addIssue({ code: 'custom', message: `Your password can be at most ${PASSWORD_MAX_LENGTH} characters.` })
        return
      }
      const missing = evaluation.rules.filter(rule => !rule.passed)
      if (missing.length > 0) {
        context.addIssue({
          code: 'custom',
          message: formatMissingPasswordMessage(missing),
        })
      }
    })
}

function emailFieldSchema() {
  return z.string()
    .transform(value => value.trim().toLowerCase())
    .superRefine((value, context) => {
      if (!value) {
        context.addIssue({ code: 'custom', message: 'Enter your email.' })
        return
      }
      if (value.length > EMAIL_MAX_LENGTH || !EMAIL_SHAPE.test(value)) {
        context.addIssue({ code: 'custom', message: 'Enter a valid email, like ann@school.com.' })
      }
    })
}

export const registerSchema = z.object({
  email: emailFieldSchema(),
  password: passwordFieldSchema('Enter a password.'),
})

export const loginSchema = z.object({
  email: z.string().trim().min(1, 'Enter your email.'),
  password: z.string().min(1, 'Enter a password.'),
})

export const forgotPasswordSchema = z.object({
  email: emailFieldSchema(),
})

export const newPasswordSchema = z.object({
  newPassword: passwordFieldSchema('Enter a new password.'),
})

export const correctEmailSchema = z.object({
  email: emailFieldSchema(),
  currentPassword: z.string().min(1, 'Enter your current password.'),
})

export const reauthSchema = z.object({
  password: z.string().min(1, 'Enter your password.'),
})

export const changePasswordSchema = z.object({
  currentPassword: z.string().min(1, 'Enter your current password.'),
  newPassword: passwordFieldSchema('Enter a new password.'),
})

export type AuthField = 'email' | 'password' | 'currentPassword' | 'newPassword'

export type AuthProblem = {
  fieldErrors: Partial<Record<AuthField, string>>
  formError: string | null
  emailTaken: boolean
}

const DEFAULT_AUTH_FIELDS: readonly AuthField[] = ['email', 'password']

/** Maps a failed auth API call into field-level messages and any form-level banner text. */
export function authProblem(
  error: unknown,
  allowedFields: readonly AuthField[] = DEFAULT_AUTH_FIELDS,
): AuthProblem {
  if (error instanceof ApiError) {
    const body = error.body as Partial<ApiErrorResponse> | undefined
    const fieldErrors: Partial<Record<AuthField, string>> = {}
    for (const violation of body?.errors ?? []) {
      const field = violation.field as AuthField | undefined
      if (field && allowedFields.includes(field) && !fieldErrors[field]) {
        fieldErrors[field] = violation.message
      }
    }
    if (Object.keys(fieldErrors).length > 0) {
      return { fieldErrors, formError: null, emailTaken: error.status === 409 }
    }
    if (typeof body?.message === 'string' && body.message.trim()) {
      return { fieldErrors: {}, formError: body.message, emailTaken: error.status === 409 }
    }
  }
  return { fieldErrors: {}, formError: 'Something went wrong. Please try again.', emailTaken: false }
}

/** Accepts only same-origin relative host/app destinations; rejects protocol-relative or auth-loop paths. */
export function sanitizeReturnTo(raw: unknown): string {
  if (typeof raw !== 'string' || !raw.startsWith('/') || raw.startsWith('//')) return '/host/games'
  if (raw === '/login' || raw.startsWith('/login?') || raw === '/register' || raw.startsWith('/register?')) {
    return '/host/games'
  }
  return raw
}
