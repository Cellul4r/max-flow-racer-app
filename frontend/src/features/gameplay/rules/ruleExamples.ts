import type { Graph, MoveRequest, ResidualCapacityResponse, ResidualEdgeRequest } from '@/api/generated/models'
import file from '../../../../../backend/src/test/resources/gameplay/rule-examples.json'

// For tests only: the examples the backend's RuleExamplesTest reads too.

type Mode = 'GUIDED' | 'CHALLENGE'

export type HistoryAction = 'undo' | 'redo' | 'restart' | { submit: string } | { goTo: number | null }

type RuleExamples = {
  graph: Graph
  moves: Record<string, MoveRequest>
  moveExamples: {
    name: string
    mode: Mode
    after: string[]
    move: MoveRequest
    problem: { step: 'PATH' | 'BOTTLENECK' | 'RESIDUALS'; edge?: ResidualEdgeRequest; message: string; malformed?: boolean } | null
  }[]
  finalAnswers: {
    name: string
    moves: string[]
    answer: { flow: number; sourceSide: number[]; cutEdges: number[] }
    failure: 'MOVES' | 'FLOW' | 'CUT' | null
    message: string | null
  }[]
  histories: {
    name: string
    mode: Mode
    actions: HistoryAction[]
    refused: string | null
    head: number | null
    line: number[]
    capacities?: ResidualCapacityResponse[]
  }[]
}

// A JSON import types 'FORWARD' as any string, so the shape is stated here.
export const ruleExamples = file as unknown as RuleExamples
