import { lazy, Suspense, useCallback, useEffect, useRef, useState } from 'react'
import { AlertCircle, ArrowRight, CheckCircle2, Flag, CircleHelp, GitBranch, RotateCcw, Undo2 } from 'lucide-react'
import { SiteHeader } from '@/components/layout/SiteHeader'
import { Dialog } from 'radix-ui'
import { Button } from '@/components/ui/button'
import { useLastValue } from '@/lib/useLastValue'
import { MoveEditor } from './MoveEditor'
import { FinalCheck } from './FinalCheck'
import { LegendEdge } from './LegendEdge'
import { useFinalSubmission } from './useFinalSubmission'
import { activeHistory, availableArcs, currentCapacities, initialSession, network, pathNodes, recordMove, undoMove } from './model'
import type { Arc, Mode, Session, Stage } from './model'
import './playground.css'

const FlowCanvas = lazy(() => import('./FlowCanvas').then(module => ({ default: module.FlowCanvas })))

export function Playground() {
  const [session, setSession] = useState<Session>(() => initialSession())
  const [stage, setStage] = useState<Stage>(0)
  const [expanded, setExpanded] = useState(true)
  const [showZero, setShowZero] = useState(false)
  const [choices, setChoices] = useState<Arc[]>([])
  const [confirmation, setConfirmation] = useState<'reset' | 'undo' | 'path' | Mode | null>(null)
  const shownConfirmation = useLastValue(confirmation)
  const [attempt, setAttempt] = useState(0)
  const [pendingPath, setPendingPath] = useState<{ path: string[]; started: boolean } | null>(null)
  const moveDirty = useRef(false)
  const markMoveDirty = useCallback((dirty: boolean) => { moveDirty.current = dirty }, [])
  const finish = useCallback(() => setSession(previous => ({ ...previous, finished: true, path: [], started: false, notice: null })), [])
  const submission = useFinalSubmission(network, session, finish)
  const canvasMode = submission.stage ?? 'augment'
  const updatePath = useCallback((path: string[], started: boolean) => {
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
  const snapshot = currentCapacities(session, network)
  const history = activeHistory(session)
  const selected = session.started ? pathNodes(session.path, network) : []

  const clearDraft = useCallback(() => updatePath([], false), [updatePath])

  const selectArc = useCallback((id: string) => {
    if (session.finished) return
    const arc = availableArcs(session, network).find(candidate => candidate.id === id)
    if (!arc) {
      setSession(previous => ({ ...previous, notice: { kind: 'error', text: session.started
        ? 'Choose an arc leaving the last node, with positive capacity in your displayed graph.' : 'Tap S to start your path.' } }))
      return
    }
    updatePath([...session.path, id], true)
  }, [session, updatePath])

  const selectNode = useCallback((id: string) => {
    if (session.finished) return
    if (!session.started) {
      if (id === network.source) updatePath([], true)
      else setSession(previous => ({ ...previous, notice: { kind: 'error', text: 'Start your augmenting path at source S.' } }))
      return
    }
    const nodes = pathNodes(session.path, network)
    const earlier = nodes.indexOf(id)
    if (earlier >= 0) {
      updatePath(session.path.slice(0, Math.max(0, earlier - 1)), earlier > 0)
      return
    }
    const candidates = availableArcs(session, network, id)
    if (candidates.length === 1) selectArc(candidates[0].id)
    else if (candidates.length > 1) { setChoices(candidates); setExpanded(true); setStage(0) }
    else setSession(previous => ({ ...previous, notice: { kind: 'error', text: 'That node is not connected by a positive outgoing arc in your displayed graph.' } }))
  }, [session, selectArc, updatePath])

  function save(bottleneck: number, values: Record<string, string>) {
    const next = recordMove(session, network, bottleneck, values)
    setSession(next)
    if (next.notice?.kind === 'error') {
      setExpanded(true)
      if (next.notice.field === 'bottleneck') setStage(1)
    }
    if (next.revision !== session.revision) { setStage(0); setChoices([]) }
  }

  function undo() {
    submission.close()
    if (session.started) setConfirmation('undo')
    else { setSession(previous => undoMove(previous)); setStage(0); setChoices([]) }
  }

  function changeMode(mode: Mode) {
    if (mode === session.mode) return
    if (session.moves.length || session.started || submission.dirty) setConfirmation(mode)
    else { submission.reset(); setSession(initialSession(mode)); setAttempt(value => value + 1); setStage(0); setChoices([]) }
  }

  function confirmAction() {
    if (confirmation === 'path' && pendingPath) {
      setSession(previous => ({ ...previous, ...pendingPath, notice: null }))
      setPendingPath(null)
    } else if (confirmation === 'undo') setSession(previous => undoMove(previous))
    else {
      submission.reset()
      setSession(initialSession(confirmation === 'guided' || confirmation === 'challenge' ? confirmation : session.mode))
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
          <button type="button" aria-pressed={session.mode === 'guided'} onClick={() => changeMode('guided')}>Guided</button>
          <button type="button" aria-pressed={session.mode === 'challenge'} onClick={() => changeMode('challenge')}>Challenge</button>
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
          <div className="network-heading"><div><h2 id="network-title">{canvasMode === 'cut' ? 'Original network' : 'Residual network'}</h2><span>{canvasMode === 'cut' ? 'Original capacities · select minimum-cut edges' : 'Source S to sink T · 6 nodes · 8 original edges'}</span></div>
            <button type="button" className="icon-button" aria-label="Reset playground" title="Reset playground" onClick={() => setConfirmation('reset')}><RotateCcw size={18} /></button>
          </div>
          <Suspense fallback={<div className="graph-canvas graph-loading" role="status">Opening your graph…</div>}>
            <FlowCanvas graph={network} session={session} snapshot={snapshot} showZero={showZero} mode={canvasMode} selectedNodes={submission.nodes} selectedEdges={submission.edges}
              onNode={canvasMode === 'augment' ? selectNode : submission.toggleNode} onArc={canvasMode === 'augment' ? selectArc : submission.toggleEdge} />
          </Suspense>
          <div className="graph-caption"><span><span className="source-chip">S</span> Source</span><span><span className="sink-chip">T</span> Sink</span><span className="gesture-hint">Drag to pan. Pinch to zoom.</span></div>
          <div className="graph-legend">{canvasMode === 'cut' ? <>
            <span><LegendEdge kind="forward" />Original edge</span><span><LegendEdge kind="selected" />Selected cut edge</span>
          </> : <>
            <span><LegendEdge kind="forward" />Forward edge</span><span title="Backward edge: lets you undo flow you sent earlier."><LegendEdge kind="backward" />Backward edge</span>
            {canvasMode === 'augment' ? <span><LegendEdge kind="available" />Available next</span> : null}
            <label><input type="checkbox" checked={showZero} onChange={event => setShowZero(event.target.checked)} /> Show zero arcs</label>
          </>}</div>
          {canvasMode === 'augment' ? <div className="path-strip"><span className="path-label">Your path</span>
            <div className="path-chips" aria-label="Selected path">{selected.length ? selected.map((id, index) => <span key={`${id}-${index}`}>
              {index > 0 ? <ArrowRight className="path-arrow" size={14} aria-hidden="true" /> : null}
              <button type="button" onClick={() => selectNode(id)} aria-label={`Remove ${id} and following nodes from path`}>{id}</button>
            </span>) : <span className="path-placeholder">Tap S, then choose your next node.</span>}</div>
          </div> : null}
        </section>
        <div className="editor-column">
        {submission.stage ? <FinalCheck session={session} graph={network} submission={submission} /> : <>
        <MoveEditor key={`${attempt}-${session.mode}-${session.revision}-${session.started}-${session.path.join(',')}`}
          graph={network} session={session} snapshot={snapshot} stage={stage} expanded={expanded} choices={choices}
          onExpand={() => setExpanded(value => !value)} onStage={next => { setStage(next); setExpanded(true) }}
          onClear={clearDraft} onArc={selectArc} onSave={save} onDirtyChange={markMoveDirty}
          onBackNode={() => { if (selected.length > 1) selectNode(selected[selected.length - 1]) }}
          onInvalid={(text, field) => {
            setSession(previous => ({ ...previous, notice: { kind: 'error', text, field } }))
            setStage(field === 'bottleneck' ? 1 : 2)
            setExpanded(true)
          }} />
        <div className="finish-launch">
          <Button variant="outline" type="button" className="finish-button" disabled={session.started || session.finished} onClick={() => { setSession(previous => ({ ...previous, notice: null })); submission.open() }}><Flag size={17} />Submit solution</Button>
          {session.started ? <div className="final-draft-warning" role="status"><p>Record your current move or clear its path before checking your final solution.</p><button type="button" className="text-action" onClick={clearDraft}>Clear current path</button></div> : null}
        </div>
        </>}
        </div>
      </div>
      {session.finished ? <div className="notice success" role="status"><CheckCircle2 size={18} />Practice complete. Reset the playground to try again.</div> : null}
      <section className="history-section" aria-labelledby="history-title">
        <div className="history-heading"><div><GitBranch size={18} /><h2 id="history-title">Your moves</h2><span className="move-count" aria-label="Recorded move count">{history.length}</span></div>
          <Button variant="outline" type="button" disabled={!session.headId || session.finished} onClick={undo}>
            <Undo2 size={15} /> Undo last move
          </Button>
        </div>
        {history.length ? <ol className="move-history">{history.map((move, index) => <li key={move.id}>
          <span className="move-number">{index + 1}</span><div><strong>{pathNodes(move.path, network).join(' → ')}</strong><small>{session.mode === 'guided' ? 'Checked locally' : 'Draft recorded'}</small></div>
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
