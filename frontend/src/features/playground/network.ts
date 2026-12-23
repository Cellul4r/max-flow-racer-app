import type { Graph } from '@/api/generated/models'

/** The playground's fixed network, until it opens with the start page's (WEB-7f). */
export const network: Graph = {
  source: 1,
  sink: 6,
  nodes: ['S', 'A', 'B', 'C', 'D', 'T'].map((label, index) => ({ id: index + 1, label })),
  edges: [
    { id: 1, from: 1, to: 2, capacity: 8 },
    { id: 2, from: 1, to: 3, capacity: 5 },
    { id: 3, from: 2, to: 3, capacity: 3 },
    { id: 4, from: 2, to: 4, capacity: 5 },
    { id: 5, from: 3, to: 5, capacity: 6 },
    { id: 6, from: 4, to: 5, capacity: 3 },
    { id: 7, from: 4, to: 6, capacity: 4 },
    { id: 8, from: 5, to: 6, capacity: 7 },
  ],
}
