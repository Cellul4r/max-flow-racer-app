import { useCallback, useEffect, useId, useRef, useState } from 'react'
import { Link } from 'react-router'
import {
  useFieldArray,
  useForm,
  useFormState,
  useWatch,
  type Control,
  type FieldErrors,
  type FieldPath,
  type UseFormRegister,
} from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { ArrowLeft, Plus, RotateCw, Trash2, TriangleAlert } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Textarea } from '@/components/ui/textarea'
import { difficultyLabel } from '@/features/host-games/format'
import { cn } from '@/lib/utils'
import { ChangeDifficultyDialog } from './ChangeDifficultyDialog'
import { DiscardDialog } from './DiscardDialog'
import { ErrorSummary, type FormProblem } from './ErrorSummary'
import { FieldError } from '@/components/form/FieldError'
import { errorId, fieldId } from '@/components/form/fieldIds'
import { OptionCards } from './OptionCards'
import { RoundCard } from './RoundCard'
import { InfoTip } from './InfoTip'
import { SwitchRow } from './SwitchRow'
import {
  gameFormSchema,
  hasChanges,
  MAX_DESCRIPTION_LENGTH,
  MAX_ROUNDS,
  MAX_TITLE_LENGTH,
  messages,
  newRound,
  saveErrorToForm,
  type Difficulty,
  type GameFormValues,
  type RoundProblem,
} from './form'
import { useRoundProblems } from './useRoundProblems'

const difficulties = [
  { value: 'EASY', label: 'Easy', hint: '5 nodes, 6 edges' },
  { value: 'MEDIUM', label: 'Medium', hint: '7 nodes, 10 edges' },
  { value: 'HARD', label: 'Hard', hint: '9 nodes, 15 edges' },
] as const

const modes = [
  { value: 'GUIDED', label: 'Guided', hint: 'Checks each move right away and explains mistakes.' },
  { value: 'CHALLENGE', label: 'Challenge', hint: 'Checks only the final answer, with optional penalties.' },
] as const

/**
 * The game editor, shared by New game and Edit game: details, rules and rounds, with Save and
 * Cancel in a footer that stays in view. `onSave` sends the game; when it throws, the error is
 * shown on the form (on its fields when the server names them).
 */
export function GameEditorForm({ heading, initialValues, discardTitle, confirmDifficultyChange = false, onSave, onLeave, onReload, onDelete }: {
  heading: string
  initialValues: GameFormValues
  discardTitle: string
  /** Ask before a new difficulty replaces every round's problem (Edit game, where they are saved). */
  confirmDifficultyChange?: boolean
  onSave: (values: GameFormValues) => Promise<void>
  onLeave: () => void
  /** Load the latest saved game, offered when someone else saved it meanwhile (409). */
  onReload?: () => void
  /** Offer 'Delete game' at the far left of the footer (Edit game only). */
  onDelete?: () => void
}) {
  const form = useForm<GameFormValues>({
    resolver: zodResolver(gameFormSchema),
    defaultValues: initialValues,
    mode: 'onTouched',
    reValidateMode: 'onChange',
    // The error summary takes focus instead, so the host first hears how many things to fix.
    shouldFocusError: false,
  })
  const { control, register, getValues, setValue, setError, clearErrors, setFocus, handleSubmit, formState } = form
  const rounds = useFieldArray({ control, name: 'rounds' })

  // A problem goes to the round it was generated for, found by key wherever that round now is.
  const placeProblem = useCallback((key: string, problem: RoundProblem) => {
    const index = getValues('rounds').findIndex(round => round.key === key)
    if (index < 0) return
    setValue(`rounds.${index}.problem`, problem)
    clearErrors(`rounds.${index}.problem`)
  }, [clearErrors, getValues, setValue])
  const problems = useRoundProblems(placeProblem)
  const { generate } = problems

  // A round with no problem yet starts generating one when the page opens.
  const started = useRef(false)
  useEffect(() => {
    if (started.current) return
    started.current = true
    for (const round of getValues('rounds')) {
      if (round.problem === null) generate(round.key, getValues('difficulty'))
    }
  }, [generate, getValues])

  const regenerate = (key: string) => generate(key, getValues('difficulty'))

  // A new difficulty needs a new problem in every round: a kept one would no longer match (FR-009).
  const [newDifficulty, setNewDifficulty] = useState<Difficulty | null>(null)
  const regenerateAll = (difficulty: Difficulty) => {
    setNewDifficulty(difficulty)
    for (const round of getValues('rounds')) generate(round.key, difficulty)
  }
  const [askingDifficulty, setAskingDifficulty] = useState<Difficulty | null>(null)
  const changeDifficulty = (difficulty: string) => {
    if (confirmDifficultyChange) {
      setAskingDifficulty(difficulty as Difficulty)
      return false
    }
    regenerateAll(difficulty as Difficulty)
  }
  const confirmDifficulty = () => {
    if (askingDifficulty === null) return
    setValue('difficulty', askingDifficulty)
    regenerateAll(askingDifficulty)
    setAskingDifficulty(null)
  }

  // Penalties exist only in Challenge Mode (FR-013), so going back to Guided turns them off.
  const changeMode = (mode: string) => {
    if (mode === 'GUIDED') setValue('penaltiesEnabled', false)
  }

  const addRound = () => {
    const round = newRound()
    rounds.append(round, { shouldFocus: false })
    regenerate(round.key)
  }

  const removeRound = (index: number) => {
    const remaining = getValues('rounds').length - 1
    problems.forget(getValues(`rounds.${index}.key`))
    rounds.remove(index)
    if (remaining > 0) {
      const nextIndex = Math.min(index, remaining - 1)
      queueMicrotask(() => document.getElementById(fieldId(`rounds.${nextIndex}.problem`))?.focus())
    }
  }

  // Saving: the summary takes focus whenever a save attempt finds mistakes, here or on the server.
  // The form counts the attempt only after reporting the mistakes, so the focus waits until the
  // summary is on screen, and happens once per attempt, never while the host is typing a fix.
  const listed = formState.submitCount > 0 ? problemsIn(formState.errors, rounds.fields.length) : []
  const summaryShown = listed.length > 0
  const summary = useRef<HTMLElement>(null)
  const focusSummary = useRef(false)
  const [summaryRequests, setSummaryRequests] = useState(0)
  useEffect(() => {
    if (!focusSummary.current || !summaryShown) return
    focusSummary.current = false
    summary.current?.focus()
  }, [summaryRequests, summaryShown])
  const showSummary = () => {
    focusSummary.current = true
    setSummaryRequests(count => count + 1)
  }
  const [formError, setFormError] = useState<string | null>(null)
  const [stale, setStale] = useState(false)

  const saveValid = async (values: GameFormValues) => {
    setFormError(null)
    try {
      await onSave(values)
    } catch (error) {
      const result = saveErrorToForm(error)
      for (const { name, message } of result.fieldErrors) setError(name, { type: 'server', message })
      setFormError(result.formError)
      setStale(result.stale === true)
      if (result.fieldErrors.length > 0) showSummary()
    }
  }

  const goTo = (name: string) => {
    if (name.endsWith('.problem')) document.getElementById(fieldId(name))?.focus()
    else setFocus(name as FieldPath<GameFormValues>)
  }

  // Leaving: ask first when it would lose something the host did.
  const [askingToLeave, setAskingToLeave] = useState(false)
  const leave = (event?: React.MouseEvent) => {
    if (!hasChanges(getValues(), initialValues)) return onLeave()
    event?.preventDefault()
    setAskingToLeave(true)
  }

  return (
    <>
      <Link
        to="/host/games"
        onClick={event => leave(event)}
        className="inline-flex min-h-11 items-center gap-1.5 rounded-md text-sm font-medium text-muted-foreground outline-none hover:text-foreground focus-visible:ring-3 focus-visible:ring-ring/50"
      >
        <ArrowLeft aria-hidden className="size-4" />
        Back to my games
      </Link>
      <h1 className="mt-1 mb-6 text-[1.75rem] sm:mb-8 sm:text-[2rem] leading-tight font-semibold tracking-tight">{heading}</h1>

      {summaryShown ? <ErrorSummary ref={summary} problems={listed} onGo={goTo} /> : null}

      <form noValidate onSubmit={event => void handleSubmit(saveValid, showSummary)(event)}>
        <Section title="Details">
          <TitleField control={control} register={register} />
          <DescriptionField control={control} register={register} />
        </Section>

        <Section title="Rules">
          <div className="grid gap-2">
            <OptionCards control={control} name="difficulty" legend="Difficulty" options={difficulties} columns={3} onChange={changeDifficulty} />
            <p role="status" className={newDifficulty === null ? 'sr-only' : 'text-sm text-muted-foreground'}>
              {newDifficulty === null ? null : problems.anyGenerating
                ? `Generating a new ${difficultyLabel[newDifficulty]} problem for each round…`
                : `Each round has a new ${difficultyLabel[newDifficulty]} problem.`}
            </p>
          </div>
          <OptionCards control={control} name="mode" legend="Mode" options={modes} columns={2} onChange={changeMode} />
          <div className="divide-y">
            <PenaltyRow control={control} />
            <SwitchRow
              control={control}
              name="spectatingEnabled"
              label="Players who finish can watch others"
              info={<InfoTip label="About watching others">A player who finishes a round can watch another player's moves live until the round ends. Watchers can't change anything, and the player being watched sees how many are watching.</InfoTip>}
            />
          </div>
        </Section>

        <Section title={`Rounds (${rounds.fields.length} of ${MAX_ROUNDS})`}>
          <div className="grid gap-4">
            {rounds.fields.map((field, index) => (
              <RoundCard
                key={field.id}
                control={control}
                index={index}
                generation={problems.generationOf(field.key)}
                onRegenerate={() => regenerate(field.key)}
                onRemove={rounds.fields.length > 1 ? () => removeRound(index) : undefined}
              />
            ))}
          </div>
          <AddRoundButton full={rounds.fields.length >= MAX_ROUNDS} onAdd={addRound} />
        </Section>

        <Footer
          control={control}
          waiting={problems.anyGenerating}
          saving={formState.isSubmitting}
          formError={formError}
          onReload={stale ? onReload : undefined}
          onDelete={onDelete}
          onCancel={() => leave()}
        />
      </form>

      <ChangeDifficultyDialog
        difficulty={askingDifficulty}
        onCancel={() => setAskingDifficulty(null)}
        onConfirm={confirmDifficulty}
      />

      <DiscardDialog
        open={askingToLeave}
        title={discardTitle}
        onKeep={() => setAskingToLeave(false)}
        onDiscard={onLeave}
      />
    </>
  )
}

/** Every mistake on the form, in the order the fields appear. */
function problemsIn(errors: FieldErrors<GameFormValues>, roundCount: number): FormProblem[] {
  const listed: FormProblem[] = []
  const add = (name: string, message: string | undefined) => {
    if (message) listed.push({ name, message })
  }
  add('title', errors.title?.message)
  add('description', errors.description?.message)
  add('penaltiesEnabled', errors.penaltiesEnabled?.message)
  add('rounds', errors.rounds?.root?.message ?? errors.rounds?.message)
  for (let index = 0; index < roundCount; index += 1) {
    add(`rounds.${index}.timeLimitMinutes`, errors.rounds?.[index]?.timeLimitMinutes?.message)
    add(`rounds.${index}.problem`, errors.rounds?.[index]?.problem?.message)
  }
  return listed
}

function TitleField({ control, register }: { control: Control<GameFormValues>; register: UseFormRegister<GameFormValues> }) {
  const value = useWatch({ control, name: 'title' })
  const { errors } = useFormState({ control, name: 'title' })
  const message = errors.title?.message
  return (
    <div className="grid gap-2">
      <div className="flex items-baseline justify-between gap-4">
        <label htmlFor={fieldId('title')} className="text-sm font-medium">Title</label>
        <span
          aria-hidden="true"
          className={cn('text-xs tabular-nums', value.length > MAX_TITLE_LENGTH ? 'font-medium text-destructive' : 'text-muted-foreground')}
        >
          {value.length} / {MAX_TITLE_LENGTH}
        </span>
      </div>
      <Input
        id={fieldId('title')}
        className="h-11"
        aria-invalid={message ? true : false}
        aria-describedby={message ? errorId('title') : undefined}
        {...register('title')}
      />
      <FieldError name="title" message={message} />
    </div>
  )
}

function DescriptionField({ control, register }: { control: Control<GameFormValues>; register: UseFormRegister<GameFormValues> }) {
  const value = useWatch({ control, name: 'description' })
  const { errors } = useFormState({ control, name: 'description' })
  const message = errors.description?.message
  return (
    <div className="grid gap-2">
      <div className="flex items-baseline justify-between gap-4">
        <label htmlFor={fieldId('description')} className="text-sm font-medium">
          Description <span className="font-normal text-muted-foreground">(optional)</span>
        </label>
        <span
          aria-hidden="true"
          className={cn('text-xs tabular-nums', value.length > MAX_DESCRIPTION_LENGTH ? 'font-medium text-destructive' : 'text-muted-foreground')}
        >
          {value.length} / {MAX_DESCRIPTION_LENGTH}
        </span>
      </div>
      <Textarea
        id={fieldId('description')}
        rows={3}
        aria-invalid={message ? true : false}
        aria-describedby={message ? errorId('description') : undefined}
        {...register('description')}
      />
      <FieldError name="description" message={message} />
    </div>
  )
}

function PenaltyRow({ control }: { control: Control<GameFormValues> }) {
  const mode = useWatch({ control, name: 'mode' })
  if (mode === 'GUIDED') return null
  return (
    <SwitchRow
      control={control}
      name="penaltiesEnabled"
      label="Penalty for incorrect final answers"
      hint="−50 pts each, at most −250 per round"
      info={<InfoTip label="About penalties">Each wrong final answer takes 50 points off the player's score for that round, up to 250. They can still fix their answer and submit again.</InfoTip>}
    />
  )
}

function AddRoundButton({ full, onAdd }: { full: boolean; onAdd: () => void }) {
  const hintId = useId()
  return (
    <div className="flex flex-wrap items-center gap-3">
      <Button type="button" variant="outline" className="h-11 px-4" disabled={full} onClick={onAdd} aria-describedby={full ? hintId : undefined}>
        <Plus aria-hidden />
        Add round
      </Button>
      {full ? <span id={hintId} className="text-sm text-muted-foreground">Up to {MAX_ROUNDS} rounds</span> : null}
    </div>
  )
}

/** Save and Cancel, kept in view at the bottom of the window while the host scrolls. */
function Footer({ control, waiting, saving, formError, onReload, onDelete, onCancel }: {
  control: Control<GameFormValues>
  waiting: boolean
  saving: boolean
  formError: string | null
  onReload?: () => void
  onDelete?: () => void
  onCancel: () => void
}) {
  const rounds = useWatch({ control, name: 'rounds' })
  const missingProblem = waiting || rounds.some(round => round.problem === null)
  const hintId = useId()

  return (
    <div className="sticky bottom-0 z-10 mx-[calc(50%-50vw)] mt-4 border-t bg-card px-[calc(50vw-50%)] py-4">
      {formError ? (
        <div role="alert" className="mb-3 flex flex-wrap items-center gap-x-3 gap-y-1 text-sm text-destructive">
          <p className="flex items-start gap-2">
            <TriangleAlert aria-hidden className="mt-0.5 size-4 shrink-0" />
            {formError}
          </p>
          {onReload ? (
            <Button type="button" variant="outline" className="h-11 px-4" onClick={onReload}>
              <RotateCw aria-hidden />
              Reload
            </Button>
          ) : null}
        </div>
      ) : null}
      <div className="flex flex-wrap items-center justify-end gap-3">
        {onDelete ? (
          <Button type="button" variant="ghost" className="mr-auto h-11 px-4 text-destructive hover:bg-(--destructive-surface) hover:text-destructive" onClick={onDelete}>
            <Trash2 aria-hidden />
            Delete game
          </Button>
        ) : null}
        {missingProblem ? <span id={hintId} className={`${onDelete ? '' : 'mr-auto '}text-sm text-muted-foreground`}>{messages.waitForProblem}</span> : null}
        <Button type="button" variant="ghost" className="h-11 px-4" onClick={onCancel}>Cancel</Button>
        <Button
          type="submit"
          className={`h-11 px-5 ${onDelete ? 'w-full sm:w-auto' : ''}`}
          disabled={missingProblem || saving}
          aria-describedby={missingProblem ? hintId : undefined}
        >
          {saving ? 'Saving…' : 'Save game'}
        </Button>
      </div>
    </div>
  )
}

/** A plain section: a heading and a thin rule above it, no box. */
function Section({ title, children }: { title: string; children: React.ReactNode }) {
  const headingId = useId()
  return (
    <section aria-labelledby={headingId} className="grid gap-6 border-t py-6 first:border-t-0 first:pt-0">
      <h2 id={headingId} className="text-xl font-semibold tracking-tight">{title}</h2>
      {children}
    </section>
  )
}
