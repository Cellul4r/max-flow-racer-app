import { useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { submitFinalAnswer } from '@/features/gameplay/attempt'
import type { Attempt } from '@/features/gameplay/attempt'
import { MAX_ENTERED_VALUE, typedNumber } from '@/features/gameplay/moves'

export type FinalStage = 'flow' | 'reachable' | 'cut'
const schema = z.object({ flow: z.string().refine(text => typedNumber(text) <= MAX_ENTERED_VALUE, 'The flow must be between 0 and 9,999.') })

/** `picking`: the player is still entering a move, so the attempt can't be finished yet. */
export function useFinalSubmission(attempt: Attempt, picking: boolean, onFinish: (attempt: Attempt) => void) {
  const { graph } = attempt
  const [stage, setStage] = useState<FinalStage | null>(null)
  const [nodes, setNodes] = useState([graph.source])
  const [edges, setEdges] = useState<number[]>([])
  const [feedback, setFeedback] = useState<{ text: string; success: boolean; revision: number } | null>(null)
  const form = useForm<z.infer<typeof schema>>({ resolver: zodResolver(schema), defaultValues: { flow: '' } })
  const flow = useWatch({ control: form.control, name: 'flow' })
  const finished = attempt.status !== 'SOLVING'
  function toggleNode(id: number) {
    if (stage !== 'reachable' || finished || id === graph.source) return
    setNodes(previous => previous.includes(id) ? previous.filter(node => node !== id) : [...previous, id])
    setFeedback(null)
  }
  function toggleEdge(id: number) {
    if (stage !== 'cut' || finished) return
    setEdges(previous => previous.includes(id) ? previous.filter(edge => edge !== id) : [...previous, id])
    setFeedback(null)
  }
  async function next() {
    if (stage === 'flow' && await form.trigger('flow', { shouldFocus: true })) setStage('reachable')
    else if (stage === 'reachable') setStage('cut')
  }
  function reset() {
    form.reset({ flow: '' })
    setNodes([graph.source])
    setEdges([])
    setStage(null)
    setFeedback(null)
  }
  const submit = form.handleSubmit(values => {
    if (stage !== 'cut' || picking || finished) return
    const result = submitFinalAnswer(attempt, { flow: typedNumber(values.flow), sourceSide: nodes, cutEdges: edges })
    if ('problem' in result) {
      setFeedback({ success: false, revision: attempt.revision, text: result.problem.message })
    } else {
      setFeedback({ success: true, revision: result.attempt.revision, text: 'Solution verified locally. Your moves, maximum flow, reachable nodes, and minimum-cut edges agree.' })
      onFinish(result.attempt)
    }
  })
  return {
    stage, nodes, edges, form, flow, next, submit, reset, toggleNode, toggleEdge,
    dirty: form.formState.isDirty || nodes.length > 1 || edges.length > 0,
    feedback: feedback?.revision === attempt.revision ? feedback : null,
    clearFeedback: () => setFeedback(null),
    open: () => { if (!picking && !finished) setStage('flow') },
    close: () => setStage(null),
    back: () => setStage(previous => previous === 'cut' ? 'reachable' : 'flow'),
  }
}
export type FinalSubmission = ReturnType<typeof useFinalSubmission>
