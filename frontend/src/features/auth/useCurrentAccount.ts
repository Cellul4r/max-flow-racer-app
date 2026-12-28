import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useNavigate } from 'react-router'
import { getGetMyAccountQueryKey, getMyAccount, useLogOut } from '@/api/generated/accounts/accounts'
import type { LoginResponse } from '@/api/generated/models'
import { ApiError } from '@/api/http'

export function isUnauthenticatedError(error: unknown): boolean {
  return error instanceof ApiError && error.status === 401
}

/** Reads the signed-in host account (`GET /api/accounts/me`). Returns `null` on 401 without treating it as an outage. */
export function useCurrentAccount() {
  return useQuery<LoginResponse | null>({
    queryKey: getGetMyAccountQueryKey(),
    queryFn: async ({ signal }) => {
      try {
        return await getMyAccount({ signal })
      } catch (caught) {
        if (isUnauthenticatedError(caught)) return null
        throw caught
      }
    },
    retry: false,
    staleTime: 60_000,
    refetchOnWindowFocus: false,
  })
}

/** Ends the current browser's login (`POST /api/logout`), clears cached host state, and returns to `/login`. */
export function useHostLogout() {
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  return useLogOut({
    mutation: {
      onSuccess: () => {
        queryClient.clear()
        queryClient.setQueryData(getGetMyAccountQueryKey(), null)
        navigate('/login', { replace: true, state: { notice: "You've been logged out." } })
      },
    },
  })
}
