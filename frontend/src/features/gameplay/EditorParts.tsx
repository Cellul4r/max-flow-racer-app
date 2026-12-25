import type { ComponentProps, ReactNode, Ref } from 'react'
import { Check, CircleAlert, CircleCheck, CornerDownRight } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { cn } from '@/lib/utils'

// What the move editor and the final answer are made of, so both look and behave the same.

/**
 * The editor itself: a sheet at the bottom of a phone, the first part of the column on a computer.
 * It is `small` while the network above it is the input, and then covers none of it.
 */
export function EditorSheet({ label, small = false, className, ref, children }: {
  label: string
  small?: boolean
  className?: string
  ref?: Ref<HTMLElement>
  children: ReactNode
}) {
  return (
    <section
      ref={ref}
      tabIndex={-1}
      aria-label={label}
      className={cn(
        'flex outline-none min-h-0 flex-col max-md:overflow-hidden max-md:rounded-t-2xl max-md:border-t max-md:bg-card max-md:shadow-[0_-6px_24px_var(--shadow-soft)] md:shrink-0',
        // BoardFrame keeps this much free below the network. The other steps slide up over it.
        small ? 'max-md:h-25' : 'max-md:motion-safe:animate-in max-md:motion-safe:duration-200 max-md:motion-safe:slide-in-from-bottom-24',
        className,
      )}
    >
      {children}
    </section>
  )
}

/** The names of the steps, with the ones that are done and the one the player is at. */
export function Steps({ label, names, current, className }: { label: string; names: string[]; current: number; className?: string }) {
  return (
    <ol aria-label={label} className={cn('flex h-10 shrink-0 items-center justify-between gap-2 px-3 text-[13px] text-muted-foreground md:h-14 md:px-5 md:text-sm', className)}>
      {names.map((name, index) => (
        <li key={name} aria-current={index === current ? 'step' : undefined} className={cn('flex items-center gap-1.5', index === current && 'font-semibold text-foreground')}>
          <StepNumber className={index === current ? 'bg-primary text-primary-foreground' : index < current ? 'bg-accent text-accent-foreground' : 'bg-muted'}>
            {index < current ? <Check className="size-3" strokeWidth={3} /> : index + 1}
          </StepNumber>
          {name}
        </li>
      ))}
    </ol>
  )
}

export function StepNumber({ className, children }: { className?: string; children: ReactNode }) {
  return <span aria-hidden className={cn('grid size-5 shrink-0 place-items-center rounded-full text-xs font-semibold tabular-nums', className)}>{children}</span>
}

/** On a phone it takes the place of the step names, so the sheet keeps its height and fits above the keyboard. */
export function Message({ id, words, kind, praise = false, children }: {
  id: string
  /** The part that shakes. */
  words?: Ref<HTMLSpanElement>
  kind: 'hint' | 'problem' | 'done'
  /** Something was checked and is right, so it may be green. */
  praise?: boolean
  children: ReactNode
}) {
  const Icon = kind === 'problem' ? CircleAlert : kind === 'done' ? CircleCheck : CornerDownRight
  return (
    <p
      id={id}
      role={kind === 'problem' ? 'alert' : 'status'}
      className={cn(
        'flex min-h-10 shrink-0 items-center px-3 text-[13px] leading-tight font-medium md:mx-5 md:mb-3 md:rounded-lg md:py-2 md:text-sm md:leading-snug',
        kind === 'problem' ? 'bg-(--destructive-surface) text-destructive'
          : kind === 'done' && praise ? 'bg-(--success-surface) text-(--success)' : 'bg-accent text-accent-foreground',
      )}
    >
      <span ref={words} className="flex items-center gap-2">
        <Icon aria-hidden className="size-4 shrink-0" />
        {children}
      </span>
    </p>
  )
}

export const wrongField = 'aria-invalid:border-2 aria-invalid:border-(--destructive-border)! aria-invalid:bg-(--destructive-surface)'

/** A step with one number to type. Give it what the form's `register` returns for that number. */
export function NumberQuestion({ question, name, ...field }: { question: string; name: string } & ComponentProps<'input'>) {
  return (
    <>
      <label htmlFor={name} className="mt-2 mb-1.5 block text-[15px] font-medium">{question}</label>
      <Input
        id={name}
        name={name}
        inputMode="numeric"
        autoComplete="off"
        enterKeyHint="next"
        className={cn(wrongField, 'h-13 shrink-0 text-center text-2xl font-semibold tabular-nums md:text-2xl')}
        onFocus={event => event.currentTarget.select()}
        {...field}
      />
    </>
  )
}

/** The way back and the way on, with the main one on the right. Without `onNext` that one submits the form. */
export function Buttons({ back = 'Back', onBack, onNext, small = false, disabled, children }: {
  back?: string
  onBack: () => void
  onNext?: () => void
  small?: boolean
  disabled?: boolean
  children: ReactNode
}) {
  const size = small ? 'h-11' : 'h-12'
  return (
    <div className={cn('flex shrink-0 gap-2', !small && 'mt-3')}>
      <Button type="button" variant="outline" className={cn(size, 'px-5 text-base')} onClick={onBack}>{back}</Button>
      <Button type={onNext ? 'button' : 'submit'} className={cn(size, 'flex-1 text-base')} disabled={disabled} onClick={onNext}>{children}</Button>
    </div>
  )
}
