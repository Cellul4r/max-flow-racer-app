import { useState } from 'react'
import { RotateCcw } from 'lucide-react'
import { useNavigate } from 'react-router'
import { useQueryClient } from '@tanstack/react-query'
import { getGetGameSessionQueryKey, useLaunchSession } from '@/api/generated/live-sessions/live-sessions'
import { ApiError } from '@/api/http'
import { tooOften } from '@/api/tooOften'
import { StageButton } from '../Stage'

/**
 * Launches a brand-new live lobby of the same saved game configuration (WEB-11f). Replaces the
 * current route so Back doesn't return to the finished podium, and handles deleted configs.
 */
export function PlayAgainButton({ configurationId, onError }: {
  configurationId: number
  onError: (message: string | null) => void
}) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const launch = useLaunchSession()
  const [navigating, setNavigating] = useState(false)

  const playAgain = () => {
    if (launch.isPending || navigating) return
    onError(null)
    launch.mutate({ data: { configurationId } }, {
      onSuccess: created => {
        setNavigating(true)
        queryClient.setQueryData(getGetGameSessionQueryKey(created.id), created)
        void navigate(`/host/sessions/${created.id}`, { replace: true })
      },
      onError: caught => {
        if (caught instanceof ApiError && caught.status === 404) {
          onError('This game is no longer in My games.')
        } else {
          onError(tooOften(caught) ?? "The new lobby couldn't be opened. Try again.")
        }
      },
    })
  }

  return (
    <StageButton main disabled={launch.isPending || navigating} onClick={playAgain}>
      <RotateCcw aria-hidden />
      {launch.isPending || navigating ? 'Opening lobby…' : 'Play again'}
    </StageButton>
  )
}
