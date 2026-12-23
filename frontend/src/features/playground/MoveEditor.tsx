import { useEffect, useState } from 'react'
import { ArrowLeft, ArrowRight, Check, ChevronDown, ChevronUp, Eraser, Route } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import type { Graph, MoveRequest } from '@/api/generated/models'
import { BOTTLENECK_RANGE, capacityRange, isBottleneck, isCapacity, typedNumber } from '@/features/gameplay/moves'
import { nextEdges, pathNodes, pathOriginals, reachedSink } from '@/features/gameplay/path'
import { nodeName, residualEdges } from '@/features/gameplay/residual'
import type { ResidualEdge, Snapshot } from '@/features/gameplay/residual'
import { isFinished } from './session'
import type { Session, Stage } from './session'

type Values = { bottleneck: string; capacities: Record<string, string> }

/** Checks only that the typed numbers are allowed, never whether they are right. */
function moveSchema(graph: Graph) {
  return z.object({
    bottleneck: z.string().refine(text => isBottleneck(typedNumber(text)), BOTTLENECK_RANGE),
    capacities: z.record(z.string(), z.string()).superRefine((capacities, context) => {
      for (const edge of residualEdges(graph)) {
        const text = capacities[edge.key]
        if (text !== undefined && !isCapacity(typedNumber(text))) {
          context.addIssue({ code: 'custom', path: [edge.key], message: capacityRange(graph, edge) })
        }
      }
    }),
  })
}

export function MoveEditor({ graph, session, snapshot, stage, expanded, choices, onExpand, onStage, onClear, onEdge, onSave, onInvalid, onDirtyChange, onBackNode }: {
  graph: Graph; session: Session; snapshot: Snapshot; stage: Stage; expanded: boolean; choices: ResidualEdge[]
  onExpand: () => void; onStage: (stage: Stage) => void; onClear: () => void; onEdge: (key: string) => void
  onDirtyChange: (dirty: boolean) => void; onBackNode: () => void
  onInvalid: (text: string, field: string) => void
  onSave: (move: MoveRequest) => void
}) {
  const pairs = pathOriginals(graph, session.path).map(edge => residualEdges(graph).filter(residual => residual.edge === edge.id))
  const finished = isFinished(session)
  const form = useForm<Values>({
    resolver: zodResolver(moveSchema(graph)),
    defaultValues: { bottleneck: '', capacities: Object.fromEntries(pairs.flat().map(({ key }) => [key, String(snapshot[key])])) },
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
  const done = reachedSink(graph, session.path)
  const selected = session.started ? pathNodes(graph, session.path).map(id => nodeName(graph, id)) : []
  async function next() {
    if (await form.trigger('bottleneck')) goStage(2)
    else onInvalid(BOTTLENECK_RANGE, 'bottleneck')
  }
  function save({ bottleneck, capacities }: Values) {
    const typed = pairs.flat().map(({ edge, direction, key }) => ({ edge, direction, capacity: typedNumber(capacities[key]), before: snapshot[key] }))
    onSave({
      path: session.path.map(({ edge, direction }) => ({ edge, direction })),
      bottleneck: typedNumber(bottleneck),
      // Only the numbers the player changed (the server keeps the others).
      edits: typed.filter(({ capacity, before }) => capacity !== before).map(({ edge, direction, capacity }) => ({ edge, direction, capacity })),
    })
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
      <form onSubmit={form.handleSubmit(save, errors => {
        const [field, error] = errors.bottleneck ? ['bottleneck', errors.bottleneck] : Object.entries(errors.capacities ?? {})[0]
        onInvalid(error?.message ?? '', field)
      })} noValidate>
        {stage === 0 ? <div className="editor-content">
          <div className="step-title"><Route size={20} /><h2>From S to T, one node at a time.</h2></div>
          <p>Tap connected nodes or an arrow’s capacity. Tap a selected node to remove it and the nodes after it.</p>
          {choices.length > 0 ? <div className="edge-choices" role="group" aria-label="Choose which edge">
            <strong>Choose which edge</strong>
            {choices.map(edge => <button type="button" key={edge.key} onClick={() => onEdge(edge.key)}>
              {nodeName(graph, edge.from)} → {nodeName(graph, edge.to)} · {edge.direction === 'BACKWARD' ? 'Backward edge' : 'Forward edge'}
            </button>)}
          </div> : null}
          {session.started && !done && nextEdges(graph, snapshot, session.path).length === 0 ? <div className="dead-end" role="status">
            <strong>No next step from this node.</strong>
            <p>No edge with capacity left leads to a new node.</p>
            {selected.length > 1 ? <button type="button" className="text-action" onClick={onBackNode}><ArrowLeft size={15} /> Back one node</button> : null}
          </div> : null}
          <div className="selection-summary">{selected.length ? selected.join(' → ') : 'Start by tapping S on the graph.'}</div>
          <Button type="button" className="primary-action" disabled={!done || finished} onClick={() => goStage(1)}>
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
            {pairs.map(([forward, backward]) => <fieldset className="residual-pair" key={forward.edge}>
              <legend>Edge {nodeName(graph, forward.from)} → {nodeName(graph, forward.to)}</legend>
              {[forward, backward].map(({ key: id, direction, from, to }) => {
                const source = nodeName(graph, from)
                const target = nodeName(graph, to)
                const error = form.formState.errors.capacities?.[id]?.message ?? (session.notice?.field === id ? session.notice.text : undefined)
                return <div key={id} className={`capacity-field ${direction === 'BACKWARD' ? 'backward-field' : ''}`}>
                  <Label htmlFor={`capacity-${id}`}><span>{source} → {target}</span><small>{direction === 'FORWARD' ? 'Forward edge' : 'Backward edge'}</small></Label>
                  <div className="capacity-input"><span className="old-capacity" title="Current value">{snapshot[id]} <ArrowRight size={12} /></span>
                    <Input id={`capacity-${id}`} aria-label={`New residual ${source} to ${target}`} inputMode="numeric" autoComplete="off"
                      aria-invalid={!!error} aria-describedby={error ? `error-${id}` : undefined} {...form.register(`capacities.${id}`)} />
                  </div>
                  {error ? <span id={`error-${id}`} className="field-error">{error}</span> : null}
                </div>
              })}
            </fieldset>)}
          </div>
          <div className="save-dock"><Button type="submit" className="primary-action" disabled={finished}>
            {session.attempt.mode === 'GUIDED' ? 'Check & record move' : 'Record draft move'} <Check size={16} />
          </Button>
          <button type="button" className="text-action" onClick={() => goStage(1)}><ArrowLeft size={15} /> Back to bottleneck</button></div>
        </div> : null}
      </form>
      <p className="mode-note">{session.attempt.mode === 'GUIDED' ? 'Guided: the complete move is checked when you record it.' : 'Challenge: your moves are checked only with your final answer.'}</p>
    </div>
  </aside>
}
