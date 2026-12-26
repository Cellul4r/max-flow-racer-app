import { useId } from 'react'
import { useController, type Control, type FieldPathByValue } from 'react-hook-form'
import { RadioGroup, RadioGroupItem } from '@/components/ui/radio-group'
import { cn } from '@/lib/utils'
import type { GameFormValues } from './form'

type Option = { value: string; label: string; hint: string }

/**
 * A few choices shown side by side as cards, so every option and what it means is visible. One
 * radio group: arrow keys move the choice, and the whole card is the click target.
 */
export function OptionCards({ control, name, legend, options, columns, onChange }: {
  control: Control<GameFormValues>
  name: FieldPathByValue<GameFormValues, string>
  legend: string
  options: readonly Option[]
  columns: 2 | 3
  /**
   * Called with the new value before it is stored, for choices that change other fields too.
   * Returning false keeps the old value, for a choice that asks first.
   */
  onChange?: (value: string) => boolean | void
}) {
  const { field } = useController({ control, name })
  const legendId = useId()
  const idPrefix = useId()
  return (
    <div role="group" aria-labelledby={legendId} className="grid gap-2">
      <span id={legendId} className="text-sm font-medium">{legend}</span>
      <RadioGroup
        name={field.name}
        value={field.value}
        onValueChange={value => {
          if (onChange?.(value) === false) return
          field.onChange(value)
        }}
        aria-labelledby={legendId}
        className={cn('grid gap-3', columns === 3 ? 'sm:grid-cols-3' : 'sm:grid-cols-2')}
      >
        {options.map(option => {
          const id = `${idPrefix}-${option.value}`
          return (
            <label
              key={option.value}
              htmlFor={id}
              className="flex min-h-11 cursor-pointer items-start gap-3 rounded-lg border bg-card p-4 transition-colors has-data-checked:border-primary has-data-checked:bg-accent"
            >
              <RadioGroupItem
                id={id}
                value={option.value}
                aria-labelledby={`${id}-label`}
                aria-describedby={`${id}-hint`}
                className="mt-0.5"
              />
              <span className="grid gap-1">
                <span id={`${id}-label`} className="text-sm font-medium">{option.label}</span>
                <span id={`${id}-hint`} className="text-sm text-muted-foreground">{option.hint}</span>
              </span>
            </label>
          )
        })}
      </RadioGroup>
    </div>
  )
}
