import { lazy, Suspense, useCallback, useEffect, useRef, useState } from 'react'
import { useSearchParams } from 'react-router'
import { AlertCircle, ArrowRight, CheckCircle2, Flag, CircleHelp, GitBranch, RotateCcw, Undo2 } from 'lucide-react'
import { SiteHeader } from '@/components/layout/SiteHeader'
import { Dialog } from 'radix-ui'
import { Button } from '@/components/ui/button'
import { useLastValue } from '@/lib/useLastValue'
import { MoveEditor } from './MoveEditor'
import { FinalCheck } from './FinalCheck'
import { LegendEdge } from './LegendEdge'
import { useFinalSubmission } from './useFinalSubmission'
import type { Graph, MoveRequest, ResidualEdgeRequest } from '@/api/generated/models'
import { currentSnapshot, visibleHistory } from '@/features/gameplay/attempt'
import type { Attempt } from '@/features/gameplay/attempt'
import type { Mode } from '@/features/gameplay/moves'
import { nextEdges, pathNodes, reachedSink } from '@/features/gameplay/path'
import { nodeName, residualEdges } from '@/features/gameplay/residual'
import type { ResidualEdge } from '@/features/gameplay/residual'
import { openedNetwork } from './exampleNetwork'
import { isFinished, newSession, recordMove, undoMove } from './session'
import type { Session, Stage } from './session'
import './playground.css'

const FlowCanvas = lazy(() => import('@/features/gameplay/FlowCanvas').then(module => ({ default: module.FlowCanvas })))

/** A recorded move's nodes, such as 'S → A → T'. */
function movePath(graph: Graph, path: ResidualEdgeRequest[]): string {
  const edges = path.map(id => residualEdges(graph).find(edge => edge.edge === id.edge && edge.direction === id.direction)!)
  return pathNodes(graph, edges).map(id => nodeName(graph, id)).join(' → ')
}

export function Playground() {
  const [search] = useSearchParams()
  const [session, setSession] = useState<Session>(() => newSession(openedNetwork(search.get('network'))))
  const [stage, setStage] = useState<Stage>(0)
  const [expanded, setExpanded] = useState(true)
  const [showZero, setShowZero] = useState(false)
  const [choices, setChoices] = useState<ResidualEdge[]>([])
  const [confirmation, setConfirmation] = useState<'reset' | 'undo' | 'path' | Mode | null>(null)
  const shownConfirmation = useLastValue(confirmation)
  const [attempt, setAttempt] = useState(0)
  const [pendingPath, setPendingPath] = useState<{ path: ResidualEdge[]; started: boolean } | null>(null)
  const moveDirty = useRef(false)
  const markMoveDirty = useCallback((dirty: boolean) => { moveDirty.current = dirty }, [])
  const finish = useCallback((attempt: Attempt) => setSession({ attempt, path: [], started: false, notice: null }), [])
  const { graph, mode, revision } = session.attempt
  const submission = useFinalSubmission(graph, session, finish)
  const canvasMode = submission.stage ?? 'augment'
  const updatePath = useCallback((path: ResidualEdge[], started: boolean) => {
    if (moveDirty.current) {
      setPendingPath({ path, started })
      setConfirmation('path')
      return
    }
    setSession(previous => ({ ...previous, path, started, notice: null }))
    setStage(0)
    setChoices([])
  }, [])
  const errorSummary = useRef<HTMLDivElement>(null)
  useEffect(() => {
    if (session.notice?.kind === 'error') {
      errorSummary.current?.focus({ preventScroll: true })
      errorSummary.current?.scrollIntoView({ block: 'start', behavior: 'instant' })
    }
  }, [session.notice])
  const finished = isFinished(session)
  const snapshot = currentSnapshot(session.attempt)
  const history = visibleHistory(session.attempt).filter(entry => !entry.undone)
  const selected = session.started ? pathNodes(graph, session.path) : []

  const clearDraft = useCallback(() => updatePath([], false), [updatePath])

  const selectEdge = useCallback((key: string) => {
    if (isFinished(session)) return
    const { graph } = session.attempt
    const last = pathNodes(graph, session.path).at(-1)!
    const edge = session.started ? nextEdges(graph, currentSnapshot(session.attempt), session.path).find(next => next.key === key) : undefined
    if (!edge) {
      setSession(previous => ({ ...previous, notice: { kind: 'error', text: !session.started
        ? 'Tap S to start your path.'
        : reachedSink(graph, session.path)
          ? 'Your path already reaches T.'
          : `Choose an edge that starts at ${nodeName(graph, last)} and has capacity left.` } }))
      return
    }
    updatePath([...session.path, edge], true)
  }, [session, updatePath])

  const selectNode = useCallback((id: number) => {
    if (isFinished(session)) return
    const { graph } = session.attempt
    if (!session.started) {
      if (id === graph.source) updatePath([], true)
      else setSession(previous => ({ ...previous, notice: { kind: 'error', text: 'Start your augmenting path at source S.' } }))
      return
    }
    const nodes = pathNodes(graph, session.path)
    const earlier = nodes.indexOf(id)
    if (earlier >= 0) {
      updatePath(session.path.slice(0, Math.max(0, earlier - 1)), earlier > 0)
      return
    }
    const candidates = nextEdges(graph, currentSnapshot(session.attempt), session.path).filter(edge => edge.to === id)
    if (candidates.length === 1) selectEdge(candidates[0].key)
    else if (candidates.length > 1) { setChoices(candidates); setExpanded(true); setStage(0) }
    else setSession(previous => ({ ...previous, notice: { kind: 'error', text: reachedSink(graph, session.path)
      ? 'Your path already reaches T.'
      : `No edge with capacity left goes from ${nodeName(graph, nodes.at(-1)!)} to ${nodeName(graph, id)}.` } }))
  }, [session, selectEdge, updatePath])

  function save(move: MoveRequest) {
    const next = recordMove(session, move)
    setSession(next)
    if (next.notice?.kind === 'error') {
      setExpanded(true)
      if (next.notice.field === 'bottleneck') setStage(1)
    }
    if (next.attempt.revision !== revision) { setStage(0); setChoices([]) }
  }

  function undo() {
    submission.close()
    if (session.started) setConfirmation('undo')
    else { setSession(previous => undoMove(previous)); setStage(0); setChoices([]) }
  }

  function changeMode(next: Mode) {
    if (next === mode) return
    if (session.attempt.steps.length || session.started || submission.dirty) setConfirmation(next)
    else { submission.reset(); setSession(newSession(graph, next)); setAttempt(value => value + 1); setStage(0); setChoices([]) }
  }

  function confirmAction() {
    if (confirmation === 'path' && pendingPath) {
      setSession(previous => ({ ...previous, ...pendingPath, notice: null }))
      setPendingPath(null)
    } else if (confirmation === 'undo') setSession(previous => undoMove(previous))
    else {
      submission.reset()
      setSession(newSession(graph, confirmation === 'GUIDED' || confirmation === 'CHALLENGE' ? confirmation : mode))
      setAttempt(value => value + 1)
    }
    setStage(0)
    setChoices([])
    setConfirmation(null)
  }

  return <div className="playground-page">
    <SiteHeader
      homeTo="/"
      homeAriaLabel="MaxFlow Racer home"
      trailing={(
        <span className="hidden items-center gap-1.5 rounded-full border bg-muted px-2.5 py-1 text-xs font-medium text-muted-foreground sm:inline-flex">
          <span aria-hidden className="size-1.5 rounded-full bg-primary" />
          Local playground
        </span>
      )}
    />
    <main className="playground-main">
      <div className="page-heading"><div><p className="section-label">Single-player practice</p><h1>Find your next path.</h1></div>
        <div className="mode-switch" role="group" aria-label="Validation mode">
          <button type="button" aria-pressed={mode === 'GUIDED'} onClick={() => changeMode('GUIDED')}>Guided</button>
          <button type="button" aria-pressed={mode === 'CHALLENGE'} onClick={() => changeMode('CHALLENGE')}>Challenge</button>
        </div>
      </div>
      {session.notice && !submission.stage ? <div ref={errorSummary} tabIndex={-1} className={`notice ${session.notice.kind}`} role={session.notice.kind === 'error' ? 'alert' : 'status'}>
        {session.notice.kind === 'success' ? <CheckCircle2 size={18} /> : session.notice.kind === 'error' ? <AlertCircle size={18} /> : <CircleHelp size={18} />}
        <div>{session.notice.kind === 'error' ? <strong>Check your move</strong> : null}<span>{session.notice.text}</span>
          {session.notice.field ? <button type="button" className="error-link" onClick={() => {
            const field = session.notice!.field!
            setExpanded(true)
            setStage(field === 'bottleneck' ? 1 : 2)
            requestAnimationFrame(() => {
              const element = document.getElementById(field === 'bottleneck' ? field : `capacity-${field}`)
              element?.focus({ preventScroll: true })
              element?.scrollIntoView({ block: 'center', behavior: 'instant' })
            })
          }}>Review this field →</button> : null}
        </div>
      </div> : null}
      <div className="workspace">
        <section className="network-panel" aria-labelledby="network-title">
          <div className="network-heading"><div><h2 id="network-title">{canvasMode === 'cut' ? 'Original network' : 'Residual network'}</h2><span>{canvasMode === 'cut' ? 'Original capacities · select minimum-cut edges' : `Source S to sink T · ${graph.nodes.length} nodes · ${graph.edges.length} original edges`}</span></div>
            <button type="button" className="icon-button" aria-label="Reset playground" title="Reset playground" onClick={() => setConfirmation('reset')}><RotateCcw size={18} /></button>
          </div>
          <Suspense fallback={<div className="grid h-[24rem] place-items-center text-sm text-muted-foreground" role="status">Opening your graph…</div>}>
            <FlowCanvas graph={graph} snapshot={snapshot} showZero={showZero} mode={canvasMode} path={session.started ? session.path : null} locked={finished} selectedNodes={submission.nodes} selectedEdges={submission.edges}
              onNode={canvasMode === 'augment' ? selectNode : submission.toggleNode} onEdge={canvasMode === 'augment' ? selectEdge : id => submission.toggleEdge(Number(id))} />
          </Suspense>
          <div className="graph-caption"><span><span className="source-chip">S</span> Source</span><span><span className="sink-chip">T</span> Sink</span><span className="gesture-hint">Drag to pan. Pinch to zoom.</span></div>
          <div className="graph-legend">{canvasMode === 'cut' ? <>
            <span><LegendEdge kind="forward" />Original edge</span><span><LegendEdge kind="selected" />Selected cut edge</span>
          </> : <>
            <span><LegendEdge kind="forward" />Forward edge</span><span title="Backward edge: lets you undo flow you sent earlier."><LegendEdge kind="backward" />Backward edge</span>
            {canvasMode === 'augment' ? <span><LegendEdge kind="available" />Available next</span> : null}
            <label><input type="checkbox" checked={showZero} onChange={event => setShowZero(event.target.checked)} /><LegendEdge kind="empty" />Show edges with capacity 0</label>
          </>}</div>
          {canvasMode === 'augment' ? <div className="path-strip"><span className="path-label">Your path</span>
            <div className="path-chips" aria-label="Selected path">{selected.length ? selected.map((id, index) => <span key={`${id}-${index}`}>
              {index > 0 ? <ArrowRight className="path-arrow" size={14} aria-hidden="true" /> : null}
              <button type="button" onClick={() => selectNode(id)} aria-label={`Remove ${nodeName(graph, id)} and following nodes from path`}>{nodeName(graph, id)}</button>
            </span>) : <span className="path-placeholder">Tap S, then choose your next node.</span>}</div>
          </div> : null}
        </section>
        <div className="editor-column">
        {submission.stage ? <FinalCheck session={session} graph={graph} submission={submission} /> : <>
        <MoveEditor key={`${attempt}-${mode}-${revision}-${session.started}-${session.path.map(edge => edge.key).join(',')}`}
          graph={graph} session={session} snapshot={snapshot} stage={stage} expanded={expanded} choices={choices}
          onExpand={() => setExpanded(value => !value)} onStage={next => { setStage(next); setExpanded(true) }}
          onClear={clearDraft} onEdge={selectEdge} onSave={save} onDirtyChange={markMoveDirty}
          onBackNode={() => { if (selected.length > 1) selectNode(selected[selected.length - 1]) }}
          onInvalid={(text, field) => {
            setSession(previous => ({ ...previous, notice: { kind: 'error', text, field } }))
            setStage(field === 'bottleneck' ? 1 : 2)
            setExpanded(true)
          }} />
        <div className="finish-launch">
          <Button variant="outline" type="button" className="finish-button" disabled={session.started || finished} onClick={() => { setSession(previous => ({ ...previous, notice: null })); submission.open() }}><Flag size={17} />Submit solution</Button>
          {session.started ? <div className="final-draft-warning" role="status"><p>Record your current move or clear its path before checking your final solution.</p><button type="button" className="text-action" onClick={clearDraft}>Clear current path</button></div> : null}
        </div>
        </>}
        </div>
      </div>
      {finished ? <div className="notice success" role="status"><CheckCircle2 size={18} />Practice complete. Reset the playground to try again.</div> : null}
      <section className="history-section" aria-labelledby="history-title">
        <div className="history-heading"><div><GitBranch size={18} /><h2 id="history-title">Your moves</h2><span className="move-count" aria-label="Recorded move count">{history.length}</span></div>
          <Button variant="outline" type="button" disabled={history.length === 0 || finished} onClick={undo}>
            <Undo2 size={15} /> Undo last move
          </Button>
        </div>
        {history.length ? <ol className="move-history">{history.map(({ step, number, move }) => <li key={step}>
          <span className="move-number">{number}</span><div><strong>{movePath(graph, move.path)}</strong><small>{mode === 'GUIDED' ? 'Checked locally' : 'Draft recorded'}</small></div>
          <span className="bottleneck-tag">Bottleneck <strong>{move.bottleneck}</strong></span>
        </li>)}</ol> : <p className="history-empty">Your recorded augmentations will appear here. One thoughtful move at a time.</p>}
      </section>
      <footer className="playground-footer"><span>MaxFlow Racer</span><span>Practice data and validation run locally. Refreshing starts a new attempt.</span></footer>
    </main>
    <Dialog.Root open={confirmation !== null} onOpenChange={open => { if (!open) setConfirmation(null) }}>
      <Dialog.Portal><Dialog.Overlay className="dialog-overlay dialog-scrim-motion" /><Dialog.Content className="confirm-dialog dialog-panel-motion">
        <Dialog.Title>{shownConfirmation === 'path' ? 'Discard your entered move values?' : shownConfirmation === 'undo' ? 'Discard the draft and undo?' : shownConfirmation === 'reset' ? 'Start a fresh attempt?' : 'Switch mode and start fresh?'}</Dialog.Title>
        <Dialog.Description>{shownConfirmation === 'path' ? 'Changing the path clears the bottleneck and residual capacities you typed for this move. Your recorded moves stay available.' : shownConfirmation === 'undo' ? 'Your unsubmitted path and field edits will be discarded. The previous recorded snapshot will be restored.' : 'The current local attempt and unsubmitted edits will be cleared. The original network stays the same.'}</Dialog.Description>
        <div className="dialog-actions"><Dialog.Close asChild><Button variant="outline">Keep working</Button></Dialog.Close><Button onClick={confirmAction}>{shownConfirmation === 'path' ? 'Discard values and change path' : shownConfirmation === 'undo' ? 'Undo last move' : 'Start fresh'}</Button></div>
      </Dialog.Content></Dialog.Portal>
    </Dialog.Root>
  </div>
}
