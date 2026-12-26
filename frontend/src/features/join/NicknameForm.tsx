import { useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useJoinSession } from '@/api/generated/live-sessions/live-sessions'
import { FieldError } from '@/components/form/FieldError'
import { errorId, fieldId } from '@/components/form/fieldIds'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { joinProblem, nicknameSchema } from './joinForms'

/** Step 2: the nickname, which joins the game and gives this browser its seat. */
export function NicknameForm({ pin, onChangePin, onPinRefused, onJoined }: {
  pin: string
  onChangePin: () => void
  /** The game started, filled up or ended since the PIN was checked. */
  onPinRefused: (message: string) => void
  onJoined: () => void
}) {
  const join = useJoinSession()
  const { register, handleSubmit, setError, formState: { errors } } = useForm({
    resolver: zodResolver(nicknameSchema),
    defaultValues: { nickname: '' },
  })
  const [failure, setFailure] = useState<string | null>(null)
  const message = errors.nickname?.message
  const hintId = `${fieldId('nickname')}-hint`

  const submit = handleSubmit(async ({ nickname }) => {
    setFailure(null)
    try {
      await join.mutateAsync({ data: { joinCode: pin, nickname } })
      onJoined()
    } catch (caught) {
      const problem = joinProblem(caught)
      if (problem.field === 'joinCode') onPinRefused(problem.message)
      else if (problem.field === 'nickname') setError('nickname', { type: 'server', message: problem.message }, { shouldFocus: true })
      else setFailure(problem.message)
    }
  })

  return (
    <form noValidate className="grid gap-4" onSubmit={event => void submit(event)}>
      <div className="flex min-h-11 items-center justify-between gap-3 rounded-lg bg-muted pl-4">
        <p className="text-sm text-muted-foreground">
          Game PIN <span className="font-semibold text-foreground tabular-nums">{`${pin.slice(0, 3)} ${pin.slice(3)}`}</span>
        </p>
        <Button type="button" variant="link" className="h-11 px-4" onClick={onChangePin}>Change</Button>
      </div>
      <div className="grid gap-2">
        <Label htmlFor={fieldId('nickname')} className="text-base">Your nickname</Label>
        <Input
          {...register('nickname')}
          id={fieldId('nickname')}
          autoFocus
          autoComplete="off"
          autoCapitalize="words"
          spellCheck={false}
          enterKeyHint="go"
          placeholder="e.g. Alex"
          aria-invalid={message ? true : undefined}
          aria-describedby={`${hintId}${message ? ` ${errorId('nickname')}` : ''}`}
          className="h-12 text-base md:text-base"
        />
        <FieldError name="nickname" message={message} />
        <p id={hintId} className="text-sm text-muted-foreground">You can change your avatar in the lobby.</p>
      </div>
      {failure ? <p role="alert" className="text-sm font-medium text-destructive">{failure}</p> : null}
      <Button type="submit" className="h-12 text-base" disabled={join.isPending}>
        {join.isPending ? 'Joining…' : 'Join game'}
      </Button>
    </form>
  )
}
