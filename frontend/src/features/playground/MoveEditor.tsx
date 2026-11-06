import { useEffect, useState } from 'react'
import { ArrowLeft, ArrowRight, Check, ChevronDown, ChevronUp, Eraser, Route } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { availableArcs, completePath, pathEdges, pathNodes } from './model'
import type { Arc, Capacities, Network, Session, Stage } from './model'

const nonnegative = z.string().refine(value => /^\d+$/.test(value) && Number.isSafeInteger(Number(value)), 'Enter a non-negative whole number.')
const moveSchema = z.object({
  bottleneck: z.string().refine(value => /^\d+$/.test(value) && Number.isSafeInteger(Number(value)) && Number(value) > 0, 'Enter a positive whole number.'),
  capacities: z.record(z.string(), nonnegative),
})
type Values = z.infer<typeof moveSchema>

export function MoveEditor({ graph, session, snapshot, stage, expanded, choices, onExpand, onStage, onClear, onArc, onSave, onInvalid, onDirtyChange, onBackNode }: {
  graph: Network; session: Session; snapshot: Capacities; stage: Stage; expanded: boolean; choices: Arc[]
  onExpand: () => void; onStage: (stage: Stage) => void; onClear: () => void; onArc: (id: string) => void
  onDirtyChange: (dirty: boolean) => void; onBackNode: () => void
  onInvalid: (text: string, field: string) => void
  onSave: (bottleneck: number, capacities: Record<string, string>) => void
}) {
  const pairs = pathEdges(session.path, graph)
  const form = useForm<Values>({
    resolver: zodResolver(moveSchema),
    defaultValues: { bottleneck: '', capacities: Object.fromEntries(pairs.flatMap(edge =>
      [`${edge.id}:f`, `${edge.id}:r`].map(id => [id, String(snapshot[id])]),
    )) },
  })
  const dirty = form.formState.isDirty
  useEffect(() => {
    onDirtyChange(dirty)
    return () => onDirtyChange(false)
  }, [dirty, onDirtyChange])
  const [furthest, setFurthest] = useState(stage)
  function goStage(next: Stage) {
    setFurthest(previous => Math.max(previous, next) as Stage)
    onStage(next)
  }
  const labels = ['Select path', 'Bottleneck', 'Residuals']
  const done = completePath(session.path, graph)
  const selected = session.started ? pathNodes(session.path, graph) : []
  async function next() {
    if (await form.trigger('bottleneck')) goStage(2)
    else onInvalid('Enter a positive whole-number bottleneck.', 'bottleneck')
  }
  return <aside className={`move-editor ${expanded ? 'expanded' : 'collapsed'}`} aria-label="Move editor">
    <button type="button" className="editor-heading" aria-expanded={expanded} aria-controls="move-editor-body" onClick={onExpand}>
      <span><span className="eyebrow">Your next move</span><strong>{labels[stage]}</strong></span>
      <span className="editor-toggle">{expanded ? <ChevronDown size={20} /> : <ChevronUp size={20} />}</span>
    </button>
    <div id="move-editor-body" hidden={!expanded}>
      <ol className="step-tabs" aria-label="Move progress">
        {labels.map((label, index) => <li key={label} className={stage === index ? 'active' : index < stage ? 'done' : ''}>
          <button type="button" aria-label={label} aria-current={stage === index ? 'step' : undefined}
            disabled={index > furthest || (index > 0 && !done)} onClick={() => goStage(index as Stage)}>
            <span>{index < stage ? <Check size={13} /> : index + 1}</span><span>{label}</span>
          </button>
        </li>)}
      </ol>
      <form onSubmit={form.handleSubmit(values => onSave(Number(values.bottleneck), values.capacities), errors => {
        const field = errors.bottleneck ? 'bottleneck' : Object.keys(errors.capacities ?? {})[0]
        onInvalid('Enter a positive whole-number bottleneck and non-negative whole numbers for residual capacities.', field)
      })} noValidate>
        {stage === 0 ? <div className="editor-content">
          <div className="step-title"><Route size={20} /><h2>From S to T, one node at a time.</h2></div>
          <p>Tap connected nodes or an arrow’s capacity. Tap a selected node to remove it and the nodes after it.</p>
          {choices.length > 0 ? <div className="arc-choices" role="group" aria-label="Choose a directed arc">
            <strong>Choose the exact arc</strong>
            {choices.map(arc => <button type="button" key={arc.id} onClick={() => onArc(arc.id)}>
              {arc.source} → {arc.target} · {arc.reverse ? 'Backward edge' : 'Forward edge'} · edge {arc.edgeId}
            </button>)}
          </div> : null}
          {session.started && !done && availableArcs(session, graph).length === 0 ? <div className="dead-end" role="status">
            <strong>No next step from this node.</strong>
            <p>There are no unvisited nodes reachable by a positive outgoing arc in your displayed graph.</p>
            {selected.length > 1 ? <button type="button" className="text-action" onClick={onBackNode}><ArrowLeft size={15} /> Back one node</button> : null}
          </div> : null}
          <div className="selection-summary">{selected.length ? selected.join(' → ') : 'Start by tapping S on the graph.'}</div>
          <Button type="button" className="primary-action" disabled={!done || session.finished} onClick={() => goStage(1)}>
            Enter bottleneck <ArrowRight size={16} />
          </Button>
          {session.started ? <button type="button" className="text-action" onClick={onClear}><Eraser size={15} /> Clear draft path</button> : null}
        </div> : null}
        {stage === 1 ? <div className="editor-content">
          <h2>What is your bottleneck?</h2>
          <p>Read the capacities along your path and enter the exact amount to augment.</p>
          <Label htmlFor="bottleneck">Bottleneck value</Label>
          <Input id="bottleneck" inputMode="numeric" autoComplete="off" placeholder="Enter a whole number"
            aria-invalid={!!form.formState.errors.bottleneck || session.notice?.field === 'bottleneck'} aria-describedby="bottleneck-error" {...form.register('bottleneck')} />
          <span id="bottleneck-error" className="field-error" role={form.formState.errors.bottleneck ? 'alert' : undefined}>{form.formState.errors.bottleneck?.message ?? (session.notice?.field === 'bottleneck' ? session.notice.text : undefined)}</span>
          <Button type="button" className="primary-action" onClick={next}>Edit residual capacities <ArrowRight size={16} /></Button>
          <button type="button" className="text-action" onClick={() => goStage(0)}><ArrowLeft size={15} /> Back to path</button>
        </div> : null}
        {stage === 2 ? <div className="editor-content">
          <h2>Update both directions.</h2>
          <p>Fields start at the current values. Enter your new capacities; nothing is calculated for you. A backward edge allows previously sent flow to be undone.</p>
          <div className="residual-pairs">
            {pairs.map(edge => <fieldset className="residual-pair" key={edge.id}>
              <legend>Edge {edge.source} → {edge.target}</legend>
              {(['f', 'r'] as const).map(direction => {
                const id = `${edge.id}:${direction}`
                const source = direction === 'f' ? edge.source : edge.target
                const target = direction === 'f' ? edge.target : edge.source
                const error = form.formState.errors.capacities?.[id]?.message ?? (session.notice?.field === id ? session.notice.text : undefined)
                return <div key={id} className={`capacity-field ${direction === 'r' ? 'reverse-field' : ''}`}>
                  <Label htmlFor={`capacity-${id}`}><span>{source} → {target}</span><small>{direction === 'f' ? 'Forward edge' : 'Backward edge'}</small></Label>
                  <div className="capacity-input"><span className="old-capacity" title="Current value">{snapshot[id]} <ArrowRight size={12} /></span>
                    <Input id={`capacity-${id}`} aria-label={`New residual ${source} to ${target}`} inputMode="numeric" autoComplete="off"
                      aria-invalid={!!error} aria-describedby={error ? `error-${id}` : undefined} {...form.register(`capacities.${id}`)} />
                  </div>
                  {error ? <span id={`error-${id}`} className="field-error">{error}</span> : null}
                </div>
              })}
            </fieldset>)}
          </div>
          <div className="save-dock"><Button type="submit" className="primary-action" disabled={session.finished}>
            {session.mode === 'guided' ? 'Check & record move' : 'Record draft move'} <Check size={16} />
          </Button>
          <button type="button" className="text-action" onClick={() => goStage(1)}><ArrowLeft size={15} /> Back to bottleneck</button></div>
        </div> : null}
      </form>
      <p className="mode-note">{session.mode === 'guided' ? 'Guided: the complete move is checked when you record it.' : 'Challenge: your moves are checked only with your final answer.'}</p>
    </div>
  </aside>
}
