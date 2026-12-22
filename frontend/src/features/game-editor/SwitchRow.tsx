import { useId, type ReactNode } from 'react'
import { useController, type Control, type FieldPathByValue } from 'react-hook-form'
import { Switch } from '@/components/ui/switch'
import { FieldError } from '@/components/form/FieldError'
import { errorId } from '@/components/form/fieldIds'
import type { GameFormValues } from './form'

/** A plain row: what the switch does (and a hint) on the left, the switch on the right. */
export function SwitchRow({ control, name, label, hint, info, disabled }: {
  control: Control<GameFormValues>
  name: FieldPathByValue<GameFormValues, boolean>
  label: string
  hint?: string
  /** An InfoTip beside the label, for the longer explanation; kept outside the label so it stays its own button. */
  info?: ReactNode
  disabled?: boolean
}) {
  // Taken apart at once: the field object holds the ref, and reading a ref during render is not allowed.
  const { field: { ref, value, onChange, onBlur }, fieldState: { error: fieldError } } = useController({ control, name })
  const error = fieldError?.message
  const id = useId()
  const describedBy = [hint ? `${id}-hint` : '', error ? errorId(name) : ''].filter(Boolean).join(' ')

  return (
    <div className="grid gap-1.5 py-3.5 first:pt-0 last:pb-0">
      <div className="flex min-h-10 items-center justify-between gap-6">
        <div className="grid gap-1">
          <div className="flex items-center gap-1">
            <label id={`${id}-label`} htmlFor={id} className="text-sm font-medium">{label}</label>
            {info ? <span className="-my-1.5">{info}</span> : null}
          </div>
          {hint ? <span id={`${id}-hint`} className="text-sm text-muted-foreground">{hint}</span> : null}
        </div>
        <Switch
          id={id}
          ref={ref}
          name={name}
          checked={value}
          onCheckedChange={onChange}
          onBlur={onBlur}
          disabled={disabled}
          aria-labelledby={`${id}-label`}
          aria-describedby={describedBy || undefined}
          aria-invalid={error ? true : undefined}
          size="lg"
        />
      </div>
      <FieldError name={name} message={error} />
    </div>
  )
}
