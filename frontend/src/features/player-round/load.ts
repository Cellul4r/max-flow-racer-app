/** The code of a round. */
export const loadPlayerRound = () => import('./PlayerRound')

/** The code of a replay. It is small: a round brings most of it. */
export const loadReplay = () => import('@/features/gameplay/replay/ReplayBoard')

/** Loads everything a round needs while players wait in the lobby, so the network is there when the countdown ends. */
export function loadRoundEarly() {
  void loadPlayerRound()
  void loadReplay()
  void import('@/features/gameplay/board/FlowCanvas')
}
