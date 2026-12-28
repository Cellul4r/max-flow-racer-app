import { Check, Circle, CircleAlert } from 'lucide-react'
import { cn } from '@/lib/utils'
import { evaluatePasswordRules } from './authForms'

/**
 * Split password rule checklist shown under new-password inputs so the user sees immediately
 * which individual rules passed and which ones did not pass.
 */
export function PasswordRuleList({
  id,
  password,
  showErrors,
}: {
  id: string
  password: string
  /** Highlights unmet rules as errors after the user attempts to submit. */
  showErrors: boolean
}) {
  const { rules, tooLong } = evaluatePasswordRules(password)

  return (
    <ul id={id} aria-label="Password requirements" className="grid gap-1.5 text-sm">
      {rules.map(rule => {
        const failed = !rule.passed && showErrors
        const Icon = rule.passed ? Check : failed ? CircleAlert : Circle

        return (
          <li
            key={rule.key}
            data-rule={rule.key}
            data-state={rule.passed ? 'passed' : failed ? 'failed' : 'pending'}
            className={cn(
              'flex items-center gap-2 transition-colors',
              rule.passed
                ? 'font-medium text-(--success)'
                : failed
                  ? 'font-medium text-destructive'
                  : 'text-muted-foreground',
            )}
          >
            <Icon aria-hidden className="size-4 shrink-0" />
            <span>
              <span className="sr-only">{rule.passed ? 'Passed:' : failed ? 'Not met:' : 'Required:'}</span>{' '}
              {rule.label}
            </span>
          </li>
        )
      })}
      {tooLong ? (
        <li
          data-rule="maxLength"
          data-state="failed"
          className="flex items-center gap-2 font-medium text-destructive"
        >
          <CircleAlert aria-hidden className="size-4 shrink-0" />
          <span><span className="sr-only">Not met:</span> At most 128 characters</span>
        </li>
      ) : null}
    </ul>
  )
}
