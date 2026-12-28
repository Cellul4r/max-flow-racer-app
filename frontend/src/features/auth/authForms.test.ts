import { describe, expect, it } from 'vitest'
import { ApiError } from '@/api/http'
import { authProblem, evaluatePasswordRules, registerSchema, sanitizeReturnTo } from './authForms'
import { googleErrorMessage, isInAppBrowser } from './login/googleAuth'

describe('registerSchema', () => {
  it('accepts trimmed lower-case emails and NFC passwords with a digit and special character', () => {
    const parsed = registerSchema.parse({ email: ' Ann@School.COM ', password: 'blue-river7' })
    expect(parsed).toEqual({ email: 'ann@school.com', password: 'blue-river7' })
  })

  it('matches backend validation messages for missing or invalid email/password', () => {
    const empty = registerSchema.safeParse({ email: '   ', password: '' })
    expect(empty.success).toBe(false)
    if (!empty.success) {
      const flattened = empty.error.flatten().fieldErrors
      expect(flattened.email).toEqual(['Enter your email.'])
      expect(flattened.password).toEqual(['Enter a password.'])
    }

    const bad = registerSchema.safeParse({ email: 'ann', password: 'password1' })
    expect(bad.success).toBe(false)
    if (!bad.success) {
      const flattened = bad.error.flatten().fieldErrors
      expect(flattened.email).toEqual(['Enter a valid email, like ann@school.com.'])
      expect(flattened.password).toEqual(['Add a special character like ! or #.'])
    }
  })

  it('reports only the individual password rules that fail', () => {
    const shortOnly = registerSchema.safeParse({ email: 'ann@school.com', password: 'a1!' })
    expect(shortOnly.success).toBe(false)
    if (!shortOnly.success) {
      expect(shortOnly.error.flatten().fieldErrors.password).toEqual(['Use at least 8 characters.'])
    }

    const noNumber = registerSchema.safeParse({ email: 'ann@school.com', password: 'password!' })
    expect(noNumber.success).toBe(false)
    if (!noNumber.success) {
      expect(noNumber.error.flatten().fieldErrors.password).toEqual(['Add a number.'])
    }

    const shortAndNoSpecial = registerSchema.safeParse({ email: 'ann@school.com', password: 'abc1' })
    expect(shortAndNoSpecial.success).toBe(false)
    if (!shortAndNoSpecial.success) {
      expect(shortAndNoSpecial.error.flatten().fieldErrors.password).toEqual([
        'Password is missing: at least 8 characters and a special character like ! or #.',
      ])
    }

    expect(evaluatePasswordRules('abcdefgh').rules.map(rule => [rule.key, rule.passed])).toEqual([
      ['minLength', true],
      ['hasNumber', false],
      ['hasSpecial', false],
    ])
    expect(evaluatePasswordRules('abcdefgh1!').allPassed).toBe(true)
  })

  it('counts Unicode code points when checking the 128-character limit', () => {
    const tooLong = registerSchema.safeParse({
      email: 'ann@school.com',
      password: `${'🙂'.repeat(127)}1!`,
    })
    expect(tooLong.success).toBe(false)
    if (!tooLong.success) {
      expect(tooLong.error.flatten().fieldErrors.password).toEqual(['Your password can be at most 128 characters.'])
    }
  })
})

describe('authProblem', () => {
  it('maps field errors, 409 conflicts, and form-level error messages', () => {
    expect(authProblem(new ApiError(400, {
      message: 'Check your email and password.',
      errors: [
        { field: 'email', message: 'Enter a valid email, like ann@school.com.' },
        { field: 'password', message: 'Enter a password.' },
      ],
    }))).toEqual({
      fieldErrors: {
        email: 'Enter a valid email, like ann@school.com.',
        password: 'Enter a password.',
      },
      formError: null,
      emailTaken: false,
    })

    expect(authProblem(new ApiError(409, {
      message: 'This email already has an account. Log in instead.',
      errors: [{ field: 'email', message: 'This email already has an account. Log in instead.' }],
    }))).toMatchObject({ emailTaken: true })

    expect(authProblem(new ApiError(401, {
      message: 'Wrong email or password. Please try again.',
    }))).toEqual({
      fieldErrors: {},
      formError: 'Wrong email or password. Please try again.',
      emailTaken: false,
    })
  })
})

describe('sanitizeReturnTo', () => {
  it('keeps relative app routes and rejects open redirects or auth-page loops', () => {
    expect(sanitizeReturnTo('/host/games/new?step=2')).toBe('/host/games/new?step=2')
    expect(sanitizeReturnTo('//evil.example/steal')).toBe('/host/games')
    expect(sanitizeReturnTo('https://evil.example')).toBe('/host/games')
    expect(sanitizeReturnTo('/login?google=failed')).toBe('/host/games')
    expect(sanitizeReturnTo('/register')).toBe('/host/games')
    expect(sanitizeReturnTo(null)).toBe('/host/games')
  })
})

describe('googleAuth helpers', () => {
  it('returns the exact WEB-12f error messages and stays silent on cancel', () => {
    expect(googleErrorMessage('use-password')).toEqual({
      message: 'This email already has an account. Please log in with your password.',
    })
    expect(googleErrorMessage('email-not-confirmed')).toEqual({
      message: "Google hasn't confirmed your email yet. Please register with a password.",
      offerRegister: true,
    })
    expect(googleErrorMessage('try-later')).toEqual({
      message: 'Too many tries with Google. Please wait a minute and try again.',
    })
    expect(googleErrorMessage('failed')).toEqual({
      message: "Logging in with Google didn't work. Please try again.",
    })
    expect(googleErrorMessage('cancelled')).toBeNull()
    expect(googleErrorMessage(null)).toBeNull()
  })

  it('detects common social/messaging in-app browsers while allowing standard browsers', () => {
    expect(isInAppBrowser('Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 [FBAN/FBIOS]')).toBe(true)
    expect(isInAppBrowser('Mozilla/5.0 (Linux; Android 14; Pixel 8; wv) AppleWebKit/537.36 Chrome/120.0.0.0 Mobile Safari/537.36')).toBe(true)
    expect(isInAppBrowser('Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1')).toBe(false)
    expect(isInAppBrowser('Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36')).toBe(false)
  })
})
