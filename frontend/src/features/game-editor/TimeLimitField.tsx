import { useController, type Control } from 'react-hook-form'
import { Minus, Plus } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { FieldError } from '@/components/form/FieldError'
import { errorId, fieldId } from '@/components/form/fieldIds'
import { MAX_TIME_LIMIT_MINUTES, type GameFormValues } from './form'

const TIME_LIMIT_STEP = 5

/**
 * Whole minutes, typed or stepped with − and +. What was typed is kept, so '0' or '121' shows its
 * error instead of being quietly corrected.
 */
export function TimeLimitField({ control, index }: { control: Control<GameFormValues>; index: number }) {
  const name = `rounds.${index}.timeLimitMinutes` as const
  const { field, fieldState } = useController({ control, name })
  const number = index + 1
  const minutes = /^\d+$/.test(field.value) ? Number(field.value) : null
  const step = (by: number) =>
    field.onChange(String(minutes === null ? TIME_LIMIT_STEP : Math.min(MAX_TIME_LIMIT_MINUTES, Math.max(1, minutes + by))))
  const error = fieldState.error?.message

  return (
    <div className="grid justify-items-end gap-1.5">
      <div className="flex items-center gap-3">
        <label htmlFor={fieldId(name)} className="text-sm font-medium">
          Time limit{' '}<span className="sr-only">for round {number}</span>
        </label>
        <div className="flex h-11 items-center rounded-lg border border-input bg-card has-aria-invalid:border-destructive dark:bg-(--surface-elevated)">
          <Button
            type="button"
            variant="ghost"
            className="size-11 rounded-r-none"
            aria-label={`Take ${TIME_LIMIT_STEP} minutes off round ${number}`}
            disabled={minutes === null || minutes <= 1}
            onClick={() => step(-TIME_LIMIT_STEP)}
          >
            <Minus aria-hidden />
          </Button>
          <input
            id={fieldId(name)}
            {...field}
            inputMode="numeric"
            aria-invalid={error ? true : false}
            aria-describedby={error ? errorId(name) : undefined}
            className="h-full w-14 bg-transparent text-center tabular-nums outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
          />
          <span aria-hidden className="pr-1 text-sm text-muted-foreground">min</span>
          <Button
            type="button"
            variant="ghost"
            className="size-11 rounded-l-none"
            aria-label={`Add ${TIME_LIMIT_STEP} minutes to round ${number}`}
            disabled={minutes !== null && minutes >= MAX_TIME_LIMIT_MINUTES}
            onClick={() => step(TIME_LIMIT_STEP)}
          >
            <Plus aria-hidden />
          </Button>
        </div>
      </div>
      <FieldError name={name} message={error} />
    </div>
  )
}
