import { useEffect, useRef, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { useController, useForm } from 'react-hook-form'
import { checkJoinCode } from '@/api/generated/live-sessions/live-sessions'
import { FieldError } from '@/components/form/FieldError'
import { errorId, fieldId } from '@/components/form/fieldIds'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { joinProblem, pinDigits, pinSchema } from './joinForms'

/** Step 1: the 6-digit game PIN, checked with the server before asking for a nickname. */
export function PinForm({ pin, error, checkAtOnce, onAccepted }: {
  pin: string
  /** Why the PIN was refused later on, when the player comes back from the nickname. */
  error: string | null
  /** Checks the given PIN without waiting for Continue. */
  checkAtOnce: boolean
  onAccepted: (pin: string) => void
}) {
  const { control, handleSubmit, setFocus, formState } = useForm({
    resolver: zodResolver(pinSchema),
    defaultValues: { joinCode: pin },
    reValidateMode: 'onSubmit',
  })
  const { field, fieldState } = useController({ control, name: 'joinCode' })
  const [refusal, setRefusal] = useState(error)
  const [failure, setFailure] = useState<string | null>(null)
  const message = fieldState.error?.message ?? refusal ?? undefined

  const submit = handleSubmit(async ({ joinCode }) => {
    setRefusal(null)
    setFailure(null)
    try {
      await checkJoinCode(joinCode)
      onAccepted(joinCode)
    } catch (caught) {
      const problem = joinProblem(caught)
      if (problem.field === null) setFailure(problem.message)
      else setRefusal(problem.message)
      setFocus('joinCode')
    }
  })

  const checked = useRef(false)
  useEffect(() => {
    if (!checkAtOnce || checked.current) return
    checked.current = true
    void submit()
  }, [checkAtOnce, submit])

  return (
    <form noValidate className="grid gap-4" onSubmit={event => void submit(event)}>
      <div className="grid gap-2">
        <Label htmlFor={fieldId('joinCode')} className="text-base">Game PIN</Label>
        <Input
          {...field}
          id={fieldId('joinCode')}
          onChange={event => {
            field.onChange(pinDigits(event.target.value))
            setRefusal(null)
          }}
          autoFocus
          inputMode="numeric"
          autoComplete="off"
          enterKeyHint="go"
          placeholder="000000"
          aria-invalid={message ? true : undefined}
          aria-describedby={message ? errorId('joinCode') : undefined}
          className="h-16 text-center font-mono text-4xl font-bold tracking-[0.22em] tabular-nums placeholder:font-normal placeholder:text-muted-foreground/40 md:text-4xl"
        />
        <FieldError name="joinCode" message={message} />
      </div>
      {failure ? <p role="alert" className="text-sm font-medium text-destructive">{failure}</p> : null}
      <Button type="submit" className="h-12 text-base active:scale-[0.98]" disabled={formState.isSubmitting}>
        {formState.isSubmitting ? 'Checking…' : 'Continue'}
      </Button>
    </form>
  )
}
