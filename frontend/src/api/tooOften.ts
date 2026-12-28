import type { ApiErrorResponse } from './generated/models'
import { ApiError } from './http'

/**
 * The server's sentence for someone who did a thing too often (429), which says how long to wait.
 * Undefined for every other error, and when something in front of the server refused without a sentence.
 */
export function tooOften(error: unknown): string | undefined {
  if (!(error instanceof ApiError) || error.status !== 429) return undefined
  return (error.body as Partial<ApiErrorResponse> | undefined)?.message
}
