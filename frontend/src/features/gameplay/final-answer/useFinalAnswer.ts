import { useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import type { Attempt, Problem } from '../rules/attempt'
import type { FinalAnswer } from '../rules/finalAnswer'
import { MAX_ENTERED_VALUE, typedNumber } from '../rules/moves'

export type FinalStage = 'flow' | 'reachable' | 'cut'
export type FinalAnswerEntry = ReturnType<typeof useFinalAnswer>

const FLOW_RANGE = 'The maximum flow must be a whole number from 0 to 9,999.'
/** Checks only that the number is allowed, never whether it is right (FR-075). */
const schema = z.object({ flow: z.string().refine(text => typedNumber(text) <= MAX_ENTERED_VALUE, FLOW_RANGE) })

/**
 * The final answer a player is entering: the maximum flow, the nodes S still reaches, then the edges of
 * the minimum cut (FR-060). Nothing is suggested. `submit` checks it, and returns the problem or null;
 * this doesn't know who does that. What was entered stays until `reset`, also while the player goes
 * back to their moves. Nothing can be tapped or sent while something else is being saved (`blocked`).
 */
export function useFinalAnswer(attempt: Attempt, submit: (answer: FinalAnswer) => Problem | null | Promise<Problem | null>, blocked = false) {
  const { graph } = attempt
  const [stage, setStage] = useState<FinalStage | null>(null)
  const [nodes, setNodes] = useState([graph.source])
  const [edges, setEdges] = useState<number[]>([])
  // A flow that isn't allowed, or in the last step the verdict on a wrong answer.
  const [problem, setProblem] = useState<Problem | null>(null)
  const [asking, setAsking] = useState(false)
  const form = useForm<z.infer<typeof schema>>({ resolver: zodResolver(schema), defaultValues: { flow: '' } })
  const { isDirty: typed, isSubmitting: checking } = form.formState
  const locked = attempt.status !== 'SOLVING' || checking || blocked

  function goTo(next: FinalStage | null) {
    setStage(next)
    setProblem(null)
  }

  function tapNode(id: number) {
    if (stage === 'reachable' && !locked && id !== graph.source) setNodes(toggled(nodes, id))
  }

  function tapEdge(id: number) {
    if (stage !== 'cut' || locked) return
    setEdges(toggled(edges, id))
    setProblem(null)
  }

  /** The next step, or after the last one the summary. At once, so nothing typed right after Enter gets lost. */
  function next() {
    if (stage === 'cut') setAsking(true)
    else if (stage === 'reachable') goTo('cut')
    else if (schema.safeParse(form.getValues()).success) goTo('reachable')
    else setProblem({ message: FLOW_RANGE })
  }

  const send = form.handleSubmit(async ({ flow }) => {
    const wrong = await submit({ flow: typedNumber(flow), sourceSide: nodes, cutEdges: edges })
    if (wrong) setProblem(wrong)
    else goTo(null)
  })

  return {
    graph, stage, nodes, edges, form, problem, checking, tapNode, tapEdge, next,
    /** Something is entered that would be lost. */
    started: typed || nodes.length > 1 || edges.length > 0,
    open: () => { if (!locked) goTo('flow') },
    close: () => goTo(null),
    back: () => goTo(stage === 'cut' ? 'reachable' : 'flow'),
    /** After a wrong answer: to the part to fix. A wrong cut starts with its nodes. */
    edit: () => goTo(problem?.part === 'CUT' ? 'reachable' : 'flow'),
    /** The player sees a summary, and is asked whether to submit it. */
    asking,
    keepEditing: () => setAsking(false),
    submit: () => {
      setAsking(false)
      if (locked) return
      return send()
    },
    reset: () => {
      form.reset({ flow: '' })
      setNodes([graph.source])
      setEdges([])
      goTo(null)
    },
  }
}

function toggled(chosen: number[], id: number): number[] {
  return chosen.includes(id) ? chosen.filter(each => each !== id) : [...chosen, id]
}
