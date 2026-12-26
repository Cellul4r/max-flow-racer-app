import type { Ref } from 'react'
import { fieldId } from '@/components/form/fieldIds'

export type FormProblem = { name: string; message: string }

/**
 * After Save finds mistakes: how many there are, each a link to its field. It takes focus, so a
 * screen reader hears it and a keyboard user goes straight to the first link.
 */
export function ErrorSummary({ problems, onGo, ref }: {
  problems: FormProblem[]
  onGo: (name: string) => void
  ref: Ref<HTMLElement>
}) {
  const heading = problems.length === 1 ? 'There is 1 problem with this form' : `There are ${problems.length} problems with this form`
  return (
    <section
      ref={ref}
      tabIndex={-1}
      aria-labelledby="game-error-summary"
      className="mb-8 rounded-lg border border-(--destructive-border) bg-(--destructive-surface) p-4 outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
    >
      <h2 id="game-error-summary" className="font-semibold text-destructive">{heading}</h2>
      <ul className="mt-2 grid gap-1">
        {problems.map(problem => (
          <li key={problem.name}>
            <a
              href={`#${fieldId(problem.name)}`}
              onClick={event => {
                event.preventDefault()
                onGo(problem.name)
              }}
              className="rounded-sm text-sm text-destructive underline underline-offset-4 outline-none hover:no-underline focus-visible:ring-3 focus-visible:ring-ring/50"
            >
              {problem.message}
            </a>
          </li>
        ))}
      </ul>
    </section>
  )
}
