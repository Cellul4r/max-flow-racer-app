import { z } from 'zod'
import type { ApiErrorResponse } from '@/api/generated/models'
import { ApiError } from '@/api/http'

/** Mirrors the backend's Nickname, sentences included; the server still decides. */
const NICKNAME_MAX_LENGTH = 15

export const pinSchema = z.object({
  joinCode: z.string().regex(/^\d{6}$/, 'Enter the 6-digit game PIN.'),
})

export const nicknameSchema = z.object({
  nickname: z.string().trim()
    .min(1, 'Enter a nickname.')
    // Code points, not UTF-16 units, so an emoji counts as one character.
    .refine(value => [...value].length <= NICKNAME_MAX_LENGTH, `Your nickname can be at most ${NICKNAME_MAX_LENGTH} characters.`),
})

/** The digits of what was typed or pasted, such as "042 719". */
export function pinDigits(typed: string) {
  return typed.replace(/\D/g, '').slice(0, 6)
}

export type JoinProblem = { field: 'joinCode' | 'nickname' | null; message: string }

/** Which field a failed request is about, with the server's own sentence. */
export function joinProblem(error: unknown): JoinProblem {
  if (error instanceof ApiError && error.status < 500) {
    const violation = (error.body as ApiErrorResponse | undefined)?.errors?.[0]
    if (violation?.field === 'joinCode' || violation?.field === 'nickname') {
      return { field: violation.field, message: violation.message }
    }
  }
  return { field: null, message: "We couldn't reach the game. Try again." }
}
