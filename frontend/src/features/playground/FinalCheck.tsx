import { useEffect, useRef } from 'react'
import { ArrowLeft, ArrowRight, Check, Flag } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import type { Attempt } from '@/features/gameplay/attempt'
import { nodeName } from '@/features/gameplay/residual'
import type { FinalSubmission } from './useFinalSubmission'
import './playground.css'

const steps = ['Maximum flow', 'Reachable nodes', 'Minimum-cut edges']

export function FinalCheck({ attempt, submission }: { attempt: Attempt; submission: FinalSubmission }) {
  const { graph } = attempt
  const { stage, form, nodes, edges, feedback } = submission
  const finished = attempt.status !== 'SOLVING'
  const heading = useRef<HTMLHeadingElement>(null)
  const message = useRef<HTMLDivElement>(null)
  // Also scrolls back up to it, where the sheet or the column scrolls.
  useEffect(() => { heading.current?.focus() }, [stage])
  useEffect(() => {
    if (feedback) {
      message.current?.focus({ preventScroll: true })
      message.current?.scrollIntoView({ block: 'nearest' })
    }
  }, [feedback])
  const index = stage === 'flow' ? 0 : stage === 'reachable' ? 1 : 2
  return <aside className="final-check" aria-label="Final answer">
    <div className="final-heading"><span className="eyebrow">Finish your attempt</span><h2 ref={heading} tabIndex={-1}><Flag size={19} aria-hidden="true" />{steps[index]}</h2></div>
    <ol className="final-steps" aria-label="Final answer progress">{steps.map((label, number) => <li key={label} aria-current={index === number ? 'step' : undefined}>
      <span>{number + 1}</span>{label}
    </li>)}</ol>
    <form onChange={submission.clearFeedback} onSubmit={event => { if (stage === 'cut') void submission.submit(event); else { event.preventDefault(); void submission.next() } }} noValidate>
      {feedback ? <div ref={message} tabIndex={-1} className={`notice ${feedback.success ? 'success' : 'error'}`} role={feedback.success ? 'status' : 'alert'}>{feedback.text}</div> : null}
      {stage === 'flow' ? <>
        <p>Enter the maximum-flow value you found. Your answer is checked after all three steps.</p>
        <Label htmlFor="final-flow">Your maximum-flow value</Label>
        <Input id="final-flow" inputMode="numeric" autoComplete="off" disabled={finished} {...form.register('flow')}
          aria-invalid={!!form.formState.errors.flow} aria-describedby="final-flow-error" />
        <span id="final-flow-error" className="field-error" role={form.formState.errors.flow ? 'alert' : undefined}>{form.formState.errors.flow?.message}</span>
      </> : stage === 'reachable' ? <>
        <p>Select every node you believe is reachable from S through positive residual capacities. Tap the graph or use this list.</p>
        <fieldset className="answer-options"><legend>Reachable nodes · {nodes.length} selected</legend>
          {graph.nodes.map(node => <label key={node.id}><input type="checkbox" aria-label={`Reachable node ${node.label}`} checked={nodes.includes(node.id)} disabled={node.id === graph.source || finished}
            onChange={() => submission.toggleNode(node.id)} />{node.label}{node.id === graph.source ? <small>Source · included</small> : null}</label>)}
        </fieldset>
      </> : <>
        <p>The graph now shows original edges and original capacities. Select the edges you believe form the minimum cut.</p>
        <p className="answer-recap">Your reachable nodes: {graph.nodes.filter(node => nodes.includes(node.id)).map(node => node.label).join(', ')}</p>
        <fieldset className="answer-options"><legend>Minimum-cut edges · {edges.length} selected</legend>
          {graph.edges.map(edge => <label key={edge.id}><input type="checkbox" aria-label={`Cut edge ${nodeName(graph, edge.from)} to ${nodeName(graph, edge.to)}`} checked={edges.includes(edge.id)} disabled={finished}
            onChange={() => submission.toggleEdge(edge.id)} />{nodeName(graph, edge.from)} → {nodeName(graph, edge.to)}<small>Capacity {edge.capacity}</small></label>)}
        </fieldset>
      </>}
      {stage === 'cut' ? <Button type="submit" className="primary-action" disabled={finished}>Submit final answer <Check size={16} /></Button>
        : <Button type="submit" className="primary-action" disabled={finished}>{stage === 'flow' ? 'Select reachable nodes' : 'Select minimum-cut edges'} <ArrowRight size={16} /></Button>}
      {stage !== 'flow' ? <button type="button" className="text-action" disabled={finished} onClick={submission.back}><ArrowLeft size={15} />Back to {stage === 'cut' ? 'reachable nodes' : 'maximum flow'}</button> : null}
      <button type="button" className="text-action" disabled={finished} onClick={submission.close}><ArrowLeft size={15} />Back to solving</button>
    </form>
    {finished ? <p className="notice success" role="status">Practice complete. Start again to try once more.</p>
      : <p className="mode-note">All answers are checked locally only when you submit the final answer.</p>}
  </aside>
}
