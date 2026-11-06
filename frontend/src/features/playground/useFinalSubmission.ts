import { useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { verifySolution } from './model'
import type { Network, Session } from './model'

export type FinalStage = 'flow' | 'reachable' | 'cut'
const schema = z.object({ flow: z.string().refine(value => /^\d+$/.test(value) && Number.isSafeInteger(Number(value)), 'Enter a non-negative whole number.') })

export function useFinalSubmission(graph: Network, session: Session, onFinish: () => void) {
  const [stage, setStage] = useState<FinalStage | null>(null)
  const [nodes, setNodes] = useState([graph.source])
  const [edges, setEdges] = useState<string[]>([])
  const [feedback, setFeedback] = useState<{ text: string; success: boolean; revision: number } | null>(null)
  const form = useForm<z.infer<typeof schema>>({ resolver: zodResolver(schema), defaultValues: { flow: '' } })
  const flow = useWatch({ control: form.control, name: 'flow' })
  function toggleNode(id: string) {
    if (stage !== 'reachable' || session.finished || id === graph.source) return
    setNodes(previous => previous.includes(id) ? previous.filter(node => node !== id) : [...previous, id])
    setFeedback(null)
  }
  function toggleEdge(id: string) {
    if (stage !== 'cut' || session.finished) return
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
    if (stage !== 'cut' || session.started || session.finished) return
    const success = verifySolution(session, graph, { flow: Number(values.flow), reachableNodeIds: nodes, cutEdgeIds: edges })
    setFeedback({ success, revision: session.revision, text: success
      ? 'Solution verified locally. Your moves, maximum flow, reachable nodes, and minimum-cut edges agree.'
      : 'Solution not verified. Review your recorded moves and all three answers, then try again.' })
    if (success) onFinish()
  })
  return {
    stage, nodes, edges, form, flow, next, submit, reset, toggleNode, toggleEdge,
    dirty: form.formState.isDirty || nodes.length > 1 || edges.length > 0,
    feedback: feedback?.revision === session.revision ? feedback : null,
    clearFeedback: () => setFeedback(null),
    open: () => { if (!session.started && !session.finished) setStage('flow') },
    close: () => setStage(null),
    back: () => setStage(previous => previous === 'cut' ? 'reachable' : 'flow'),
  }
}
export type FinalSubmission = ReturnType<typeof useFinalSubmission>
