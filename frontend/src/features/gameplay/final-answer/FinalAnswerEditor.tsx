import { useId, useLayoutEffect, useRef } from 'react'
import { cn } from '@/lib/utils'
import { Buttons, EditorSheet, Message, NumberQuestion, StepNumber, Steps } from '../EditorParts'
import { typedNumber } from '../rules/moves'
import { costOfAnother } from '../rules/penalty'
import type { WrongAnswerCount } from '../rules/penalty'
import { Question } from '../Question'
import { nodeName } from '../rules/residual'
import { focusField, shake } from '../shake'
import type { FinalAnswerEntry, FinalStage } from './useFinalAnswer'
import { WrongAnswers } from './WrongAnswers'

const STEPS: FinalStage[] = ['flow', 'reachable', 'cut']
const STEP_NAMES = ['Flow', 'Nodes', 'Cut']

/**
 * Enters the final answer in three steps, in the move editor's place. The nodes and edges are tapped on
 * the network, so on a phone those steps are only two lines high. So is the reply to a wrong answer,
 * which names the first part that is wrong and never which node or edge (FR-075).
 */
export function FinalAnswerEditor({ answer, saving = false, wrongAnswers }: {
  answer: FinalAnswerEntry
  /** An answer takes long. */
  saving?: boolean
  /** Given where wrong answers are counted. */
  wrongAnswers?: WrongAnswerCount
}) {
  const { stage, problem, form, checking } = answer
  const messageId = useId()
  const sheet = useRef<HTMLElement>(null)
  const fields = useRef<HTMLFormElement>(null)
  const sentence = useRef<HTMLParagraphElement>(null)
  const words = useRef<HTMLSpanElement>(null)
  // On the sentence and not on "Next", so holding Enter down doesn't run through the steps.
  useLayoutEffect(() => {
    if (stage === 'flow') focusField(fields.current, 'flow')
    else sentence.current?.focus({ preventScroll: true })
  }, [stage])
  // Runs for each new problem, so the same one shakes again.
  useLayoutEffect(() => {
    if (!problem) return
    shake(words.current)
    if (fields.current) shake(focusField(fields.current, 'flow'))
    else sheet.current?.focus({ preventScroll: true })
  }, [problem])

  return (
    <EditorSheet ref={sheet} label="Final answer" small={stage !== 'flow'}>
      <Steps
        label="Steps of the final answer" names={STEP_NAMES} current={STEPS.indexOf(stage!)}
        className={cn((stage !== 'flow' || problem) && 'max-md:hidden')}
      />
      {problem ? <Message id={messageId} words={words} kind="problem">
        {problem.part && wrongAnswers ? <span>{problem.message}<WrongAnswers {...wrongAnswers} /></span> : problem.message}
      </Message> : null}
      {stage === 'flow' ? (
        <form
          ref={fields}
          noValidate
          className="flex flex-col px-3 pb-3 motion-safe:animate-in motion-safe:fade-in motion-safe:duration-150 md:px-5 md:pb-5"
          onSubmit={event => {
            event.preventDefault()
            answer.next()
          }}
        >
          <NumberQuestion
            question="What is the maximum flow?"
            {...(problem ? { 'aria-invalid': true, 'aria-describedby': messageId } : {})}
            {...form.register('flow')}
          />
          <Buttons back="Back to moves" onBack={answer.close}>{saving ? 'Saving…' : 'Next'}</Buttons>
        </form>
      ) : (
        <div className="flex flex-1 flex-col justify-end gap-2 px-3 pb-2 md:gap-4 md:px-5 md:pb-5">
          {problem ? <AfterAWrongAnswer answer={answer} /> : (
            <>
              <p ref={sentence} tabIndex={-1} className="flex flex-1 items-center gap-2 text-[15px] leading-snug font-medium outline-none">
                {/* A phone has no room for the names of the steps here. */}
                <StepNumber className="bg-primary text-primary-foreground md:hidden">{STEPS.indexOf(stage!) + 1}</StepNumber>
                {stage === 'reachable' ? 'Tap every node S can still reach.' : 'Tap the edges of the minimum cut.'}
              </p>
              <Buttons small onBack={answer.back} onNext={answer.next} disabled={checking}>{saving ? 'Saving…' : stage === 'cut' ? 'Submit final answer' : 'Next'}</Buttons>
            </>
          )}
        </div>
      )}
      <Question
        ask={answer.asking ? {
          title: 'Submit this answer?', text: `Your moves are checked too.${wrongAnswers ? costOfAnother(wrongAnswers) : ''}`, details: <Summary answer={answer} />,
          stay: 'Cancel', go: 'Submit', onGo: () => void answer.submit(),
        } : null}
        onStay={answer.keepEditing}
        whenGone={() => sheet.current}
      />
    </EditorSheet>
  )
}

/** Two ways on. The main one leads to what is wrong: the answer, or the moves before it. */
function AfterAWrongAnswer({ answer }: { answer: FinalAnswerEntry }) {
  return answer.problem?.part === 'MOVES'
    ? <Buttons small back="Edit answer" onBack={answer.edit} onNext={answer.close}>Back to moves</Buttons>
    : <Buttons small back="Back to moves" onBack={answer.close} onNext={answer.edit}>Edit answer</Buttons>
}

function Summary({ answer: { graph, form, nodes, edges } }: { answer: FinalAnswerEntry }) {
  const parts = [
    ['Maximum flow', String(typedNumber(form.getValues('flow')))],
    ['Reachable nodes', graph.nodes.filter(({ id }) => nodes.includes(id)).map(({ label }) => label).join(', ')],
    ['Cut edges', graph.edges.filter(({ id }) => edges.includes(id)).map(({ from, to }) => `${nodeName(graph, from)} → ${nodeName(graph, to)}`).join(', ') || 'None'],
  ]
  return (
    <dl className="grid grid-cols-[auto_1fr] items-baseline gap-x-4 gap-y-2 rounded-lg bg-muted px-4 py-3 text-left">
      {parts.map(([name, value]) => (
        <div key={name} className="contents">
          <dt className="text-sm text-muted-foreground">{name}</dt>
          <dd className="font-semibold tabular-nums">{value}</dd>
        </div>
      ))}
    </dl>
  )
}
