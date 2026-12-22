import { useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { useNavigate } from 'react-router'
import {
  getListGameConfigurationsQueryKey,
  useCreateGameConfiguration,
} from '@/api/generated/game-configurations/game-configurations'
import { GameEditorForm } from './GameEditorForm'
import { newGameValues, toRequest, type GameFormValues } from './form'

/** /host/games/new: a new game, saved only as a whole once every round has a problem (FR-017). */
export default function NewGamePage() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { mutateAsync } = useCreateGameConfiguration()
  // Made once: the values the host's changes are measured against when they leave.
  const [initialValues] = useState(newGameValues)

  const save = async (values: GameFormValues) => {
    await mutateAsync({ data: toRequest(values) })
    void queryClient.invalidateQueries({ queryKey: getListGameConfigurationsQueryKey() })
    navigate('/host/games', { state: { notice: 'Game saved' } })
  }

  return (
    <div className="w-full overflow-x-clip px-4 pt-4 sm:px-6 sm:pt-8">
      <title>New game · MaxFlow Racer</title>
      <div className="mx-auto max-w-[880px]">
        <GameEditorForm
          heading="New game"
          initialValues={initialValues}
          discardTitle="Discard this game?"
          onSave={save}
          onLeave={() => navigate('/host/games')}
        />
      </div>
    </div>
  )
}
