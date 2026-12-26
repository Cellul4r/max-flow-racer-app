/** The code of a round. */
export const loadPlayerRound = () => import('./PlayerRound')

/** Loads everything a round needs while players wait in the lobby, so the network is there when the countdown ends. */
export function loadRoundEarly() {
  void loadPlayerRound()
  void import('@/features/gameplay/FlowCanvas')
}
