/** The three sizes of network the generator makes, as a player or host chooses them. */
export const difficulties = [
  { value: 'EASY', label: 'Easy', hint: '5 nodes, 6 edges' },
  { value: 'MEDIUM', label: 'Medium', hint: '7 nodes, 10 edges' },
  { value: 'HARD', label: 'Hard', hint: '9 nodes, 15 edges' },
] as const
