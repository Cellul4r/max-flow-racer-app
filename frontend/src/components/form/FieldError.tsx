import { CircleAlert } from 'lucide-react'
import { errorId } from './fieldIds'

/** A field's error, right under it, with an icon so colour is never the only signal; screen readers hear "Error:" first. */
export function FieldError({ name, message }: { name: string; message: string | undefined }) {
  if (!message) return null
  return (
    <p id={errorId(name)} className="flex items-start gap-1.5 text-sm text-destructive">
      <CircleAlert aria-hidden className="mt-0.5 size-4 shrink-0" />
      <span><span className="sr-only">Error:</span>{' '}{message}</span>
    </p>
  )
}
