/**
 * The game editor's code, loaded only when a host opens it. My games calls this on hover or focus of
 * "Create game", so the code is usually there before the click.
 */
export const loadNewGamePage = () => import('./NewGamePage')

/** The Edit game page's code, preloaded the same way from a game's "Edit". */
export const loadEditGamePage = () => import('./EditGamePage')
