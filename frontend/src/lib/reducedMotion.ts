/** Whether the player's device asks for less motion. For motion that is more than CSS, which has its own query. */
export const prefersLessMotion = () => window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ?? false
